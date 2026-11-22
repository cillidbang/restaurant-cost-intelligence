package de.rci.suppliers.internal;

import de.rci.audit.Actor;
import de.rci.audit.AuditLog;
import de.rci.suppliers.Identification;
import de.rci.suppliers.Identification.MatchedBy;
import de.rci.suppliers.SupplierInput;
import de.rci.suppliers.SupplierNames;
import de.rci.suppliers.SupplierView;
import de.rci.suppliers.Suppliers;
import de.rci.suppliers.SuppliersMerged;
import de.rci.shared.BusinessRuleException;
import de.rci.shared.NotFoundException;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class SupplierService implements Suppliers {

    private final SupplierRepository repository;
    private final AuditLog auditLog;
    private final ApplicationEventPublisher events;

    SupplierService(SupplierRepository repository, AuditLog auditLog, ApplicationEventPublisher events) {
        this.repository = repository;
        this.auditLog = auditLog;
        this.events = events;
    }

    @Override
    public SupplierView create(SupplierInput input) {
        var s = new Supplier();
        apply(s, input);
        ensureUniqueVatId(s.vatId, null);
        repository.save(s);
        auditLog.record("SUPPLIER_CREATED", "Supplier", s.id, null, s.view(), Actor.USER);
        return s.view();
    }

    @Override
    public SupplierView update(long id, SupplierInput input) {
        Supplier s = load(id);
        SupplierView before = s.view();
        apply(s, input);
        ensureUniqueVatId(s.vatId, id);
        repository.flush();
        auditLog.record("SUPPLIER_UPDATED", "Supplier", id, before, s.view(), Actor.USER);
        return s.view();
    }

    @Override
    @Transactional(readOnly = true)
    public SupplierView get(long id) {
        return load(id).view();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SupplierView> find(long id) {
        return repository.findById(id).map(Supplier::view);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SupplierView> list(String text) {
        return repository.search(text == null ? "" : text.strip()).stream().map(Supplier::view)
                .toList();
    }

    @Override
    public SupplierView merge(long sourceId, long targetId) {
        if (sourceId == targetId) {
            throw new BusinessRuleException("Ein Supplier kann nicht mit sich selbst zusammengeführt werden.");
        }
        Supplier source = load(sourceId);
        Supplier target = load(targetId);
        SupplierView before = target.view();
        var ibans = new LinkedHashSet<>(target.ibans);
        ibans.addAll(source.ibans);
        target.ibans.clear();
        target.ibans.addAll(ibans);
        if (target.vatId == null) {
            target.vatId = source.vatId;
        }
        if (target.taxNumber == null) {
            target.taxNumber = source.taxNumber;
        }
        if (target.address == null) {
            target.address = source.address;
        }
        // Verweise in anderen Modulen werden synchron in dieser Transaktion umgehängt.
        events.publishEvent(new SuppliersMerged(sourceId, targetId));
        SupplierView sourceView = source.view();
        repository.delete(source);
        repository.flush();
        auditLog.record("SUPPLIER_MERGED", "Supplier", targetId, Map.of("target", before, "source", sourceView),
                target.view(), Actor.USER);
        return target.view();
    }

    @Override
    @Transactional(readOnly = true)
    public Identification identify(String vatId, String iban, String name) {
        String vat = SupplierNames.compact(vatId);
        String ib = SupplierNames.compact(iban);
        Optional<Supplier> byVat = vat == null ? Optional.empty() : repository.findFirstByVatId(vat);
        if (byVat.isPresent()) {
            return result(byVat.get(), MatchedBy.VAT_ID, ib);
        }
        if (ib != null) {
            List<Supplier> byIban = repository.findByIban(ib);
            if (!byIban.isEmpty()) {
                return result(byIban.getFirst(), MatchedBy.IBAN, ib);
            }
        }
        String normalized = SupplierNames.normalize(name);
        if (!normalized.isEmpty()) {
            return repository.findAll().stream()
                    .map(s -> Map.entry(s, SupplierNames.similarity(normalized, s.normalizedName)))
                    .filter(e -> e.getValue() >= NAME_THRESHOLD)
                    .max(Comparator.comparingDouble(Map.Entry::getValue))
                    .map(e -> result(e.getKey(), MatchedBy.NAME, ib))
                    .orElse(Identification.none());
        }
        return Identification.none();
    }

    @Override
    public void addIban(long id, String iban) {
        Supplier s = load(id);
        String ib = SupplierNames.compact(iban);
        if (ib != null && !s.ibans.contains(ib)) {
            SupplierView before = s.view();
            s.ibans.add(ib);
            repository.flush();
            auditLog.record("SUPPLIER_UPDATED", "Supplier", id, before, s.view(), Actor.USER, "IBAN bestätigt");
        }
    }

    private Identification result(Supplier s, MatchedBy by, String iban) {
        boolean changed = iban != null && !s.ibans.isEmpty() && !s.ibans.contains(iban);
        return new Identification(s.id, by, changed);
    }

    private void apply(Supplier s, SupplierInput input) {
        s.name = input.name().strip();
        s.normalizedName = SupplierNames.normalize(s.name);
        s.vatId = SupplierNames.compact(input.vatId());
        s.taxNumber = input.taxNumber() == null || input.taxNumber().isBlank() ? null : input.taxNumber().strip();
        s.address = input.address() == null || input.address().isBlank() ? null : input.address().strip();
        s.ibans.clear();
        if (input.ibans() != null) {
            input.ibans().stream().map(SupplierNames::compact).filter(Objects::nonNull).distinct()
                    .forEach(s.ibans::add);
        }
    }

    private void ensureUniqueVatId(String vatId, Long ownId) {
        if (vatId == null) {
            return;
        }
        repository.findFirstByVatId(vatId).filter(o -> !o.id.equals(ownId)).ifPresent(o -> {
            throw new BusinessRuleException("Die USt-IdNr. " + vatId + " gehört bereits zu „" + o.name + "“.");
        });
    }

    private Supplier load(long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Supplier " + id + " nicht gefunden"));
    }
}
