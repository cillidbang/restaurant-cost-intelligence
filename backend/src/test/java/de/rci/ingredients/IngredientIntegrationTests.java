package de.rci.ingredients;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.rci.TestcontainersConfiguration;
import de.rci.audit.AuditLog;
import de.rci.shared.BusinessRuleException;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import({ TestcontainersConfiguration.class, IngredientIntegrationTests.FakeUsage.class })
@Transactional
class IngredientIntegrationTests {

    @TestConfiguration
    static class FakeUsage implements IngredientUsage {
        final Set<Long> used = new HashSet<>();

        @Override
        public Optional<String> usage(long ingredientId) {
            return used.contains(ingredientId) ? Optional.of("in 1 Rezept verwendet") : Optional.empty();
        }

        @Override
        public boolean locksBaseUnit(long ingredientId) {
            return used.contains(ingredientId);
        }
    }

    @Autowired
    Ingredients ingredients;

    @Autowired
    FakeUsage usage;

    @Autowired
    AuditLog auditLog;

    @Test
    void namesAreUniqueIgnoringCase() {
        ingredients.create(new IngredientInput("Tomate", BaseUnit.KG, null, null));
        assertThatThrownBy(() -> ingredients.create(new IngredientInput(" tomate ", BaseUnit.KG, null, null)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Tomate");
    }

    @Test
    void listsWithAndWithoutFilter() {
        ingredients.create(new IngredientInput("Zwiebel rot", BaseUnit.KG, null, null));
        assertThat(ingredients.list(null)).extracting(IngredientView::name).contains("Zwiebel rot");
        assertThat(ingredients.list("ZWIEB")).extracting(IngredientView::name).containsExactly("Zwiebel rot");
    }

    @Test
    void conversionRuleIsUsedForBaseQuantity() {
        var oil = ingredients.create(new IngredientInput("Sonnenblumenöl", BaseUnit.KG, new BigDecimal("0.92"), null));
        assertThat(ingredients.toBaseQuantity(oil.id(), BigDecimal.TEN, MeasureUnit.L))
                .hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("9.2"));
        assertThat(ingredients.toBaseQuantity(oil.id(), BigDecimal.TEN, MeasureUnit.PIECE)).isEmpty();
    }

    @Test
    void usedIngredientCannotBeDeletedAndBaseUnitIsLocked() {
        var feta = ingredients.create(new IngredientInput("Feta", BaseUnit.KG, null, null));
        usage.used.add(feta.id());

        assertThat(ingredients.get(feta.id()).baseUnitLocked()).isTrue();
        assertThatThrownBy(() -> ingredients.delete(feta.id())).hasMessageContaining("in 1 Rezept verwendet");
        assertThatThrownBy(() -> ingredients.update(feta.id(), new IngredientInput("Feta", BaseUnit.PIECE, null, null)))
                .hasMessageContaining("Basiseinheit");
        // Name und Umrechnungsregel bleiben änderbar
        assertThat(ingredients.update(feta.id(), new IngredientInput("Feta (Salzlake)", BaseUnit.KG, null, new BigDecimal("0.9")))
                .name()).isEqualTo("Feta (Salzlake)");
    }

    @Test
    void unusedIngredientIsDeletedAndLogged() {
        var x = ingredients.create(new IngredientInput("Testzutat", BaseUnit.PIECE, null, null));
        ingredients.delete(x.id());
        assertThat(ingredients.findByName("Testzutat")).isEmpty();
        assertThat(auditLog.find("Ingredient", String.valueOf(x.id()), null, 5))
                .extracting(e -> e.action()).containsExactly("INGREDIENT_DELETED", "INGREDIENT_CREATED");
    }
}
