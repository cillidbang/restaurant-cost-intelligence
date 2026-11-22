package de.rci.suppliers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.rci.TestcontainersConfiguration;
import de.rci.audit.AuditLog;
import de.rci.shared.BusinessRuleException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import({ TestcontainersConfiguration.class, SupplierIntegrationTests.MergeRecorder.class })
@Transactional
class SupplierIntegrationTests {

    @TestConfiguration
    static class MergeRecorder {
        final List<SuppliersMerged> events = new ArrayList<>();

        @EventListener
        void on(SuppliersMerged e) {
            events.add(e);
        }
    }

    @Autowired
    Suppliers suppliers;

    @Autowired
    AuditLog auditLog;

    @Autowired
    MergeRecorder recorder;

    SupplierView frischdienst() {
        return suppliers.create(new SupplierInput("Frischdienst Alpenland GmbH", "DE 264513879", null,
                List.of("DE77 7015 0000 0055 1200 88"), null));
    }

    @Test
    void identifiesByVatIdThenIbanThenName() {
        long id = frischdienst().id();

        assertThat(suppliers.identify("DE264513879", null, "irgendwas"))
                .isEqualTo(new Identification(id, Identification.MatchedBy.VAT_ID, false));
        assertThat(suppliers.identify(null, "DE77701500000055120088", null).matchedBy())
                .isEqualTo(Identification.MatchedBy.IBAN);
        assertThat(suppliers.identify(null, null, "Frischdienst Alpenland").supplierId()).isEqualTo(id);
        assertThat(suppliers.identify(null, null, "Gemüse Huber e.K.").supplierId()).isNull();
    }

    @Test
    void listsWithAndWithoutFilter() {
        frischdienst();
        assertThat(suppliers.list(null)).extracting(SupplierView::name).contains("Frischdienst Alpenland GmbH");
        assertThat(suppliers.list("alpen")).hasSize(1);
    }

    @Test
    void unknownIbanOfKnownSupplierIsFlagged() {
        frischdienst();
        assertThat(suppliers.identify("DE264513879", "DE02120300000000202051", null).ibanChanged()).isTrue();
    }

    @Test
    void vatIdMustBeUnique() {
        frischdienst();
        assertThatThrownBy(() -> suppliers.create(new SupplierInput("Kopie", "DE264513879", null, List.of(), null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void mergeMovesIbansPublishesEventAndDeletesSource() {
        SupplierView target = frischdienst();
        SupplierView source = suppliers.create(
                new SupplierInput("Frischdienst Alpenland (alt)", null, "143/123/45678", List.of("DE02120300000000202051"), "Hauptstr. 1"));

        SupplierView merged = suppliers.merge(source.id(), target.id());

        assertThat(merged.ibans()).containsExactly("DE77701500000055120088", "DE02120300000000202051");
        assertThat(merged.taxNumber()).isEqualTo("143/123/45678");
        assertThat(suppliers.find(source.id())).isEmpty();
        assertThat(recorder.events).contains(new SuppliersMerged(source.id(), target.id()));
        assertThat(auditLog.find("Supplier", String.valueOf(target.id()), "SUPPLIER_MERGED", 5)).hasSize(1);
    }
}
