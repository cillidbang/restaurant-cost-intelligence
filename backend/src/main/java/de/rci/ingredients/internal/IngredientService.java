package de.rci.ingredients.internal;

import de.rci.audit.Actor;
import de.rci.audit.AuditLog;
import de.rci.ingredients.IngredientInput;
import de.rci.ingredients.IngredientUsage;
import de.rci.ingredients.IngredientView;
import de.rci.ingredients.Ingredients;
import de.rci.ingredients.MeasureUnit;
import de.rci.shared.BusinessRuleException;
import de.rci.shared.NotFoundException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class IngredientService implements Ingredients {

    private final IngredientRepository repository;
    private final ObjectProvider<IngredientUsage> usages;
    private final AuditLog auditLog;
    private final AliasService aliases;

    IngredientService(IngredientRepository repository, ObjectProvider<IngredientUsage> usages, AuditLog auditLog,
            AliasService aliases) {
        this.repository = repository;
        this.usages = usages;
        this.auditLog = auditLog;
        this.aliases = aliases;
    }

    @Override
    public IngredientView create(IngredientInput input) {
        String name = input.name().strip();
        ensureUniqueName(name, null);
        var i = new Ingredient();
        apply(i, input, name);
        repository.save(i);
        IngredientView view = view(i);
        auditLog.record("INGREDIENT_CREATED", "Ingredient", i.id, null, view, Actor.USER);
        return view;
    }

    @Override
    public IngredientView update(long id, IngredientInput input) {
        Ingredient i = load(id);
        IngredientView before = view(i);
        String name = input.name().strip();
        ensureUniqueName(name, id);
        if (input.baseUnit() != i.baseUnit && before.baseUnitLocked()) {
            throw new BusinessRuleException(
                    "Die Basiseinheit von „" + i.name + "“ ist fest, weil es bereits Preise gibt.");
        }
        apply(i, input, name);
        repository.flush();
        IngredientView after = view(i);
        auditLog.record("INGREDIENT_UPDATED", "Ingredient", id, before, after, Actor.USER);
        return after;
    }

    @Override
    public void delete(long id) {
        Ingredient i = load(id);
        List<String> reasons = usages.orderedStream().map(u -> u.usage(id)).flatMap(Optional::stream).toList();
        if (!reasons.isEmpty()) {
            throw new BusinessRuleException("„" + i.name + "“ kann nicht gelöscht werden: " + String.join("; ", reasons) + ".");
        }
        IngredientView before = view(i);
        aliases.deleteForIngredient(id);
        repository.delete(i);
        auditLog.record("INGREDIENT_DELETED", "Ingredient", id, before, null, Actor.USER);
    }

    @Override
    @Transactional(readOnly = true)
    public IngredientView get(long id) {
        return view(load(id));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<IngredientView> findByName(String name) {
        return repository.findByNameIgnoreCase(name.strip()).map(this::view);
    }

    @Override
    @Transactional(readOnly = true)
    public List<IngredientView> list(String text) {
        return repository.search(text == null ? "" : text.strip()).stream().map(this::view)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<BigDecimal> toBaseQuantity(long ingredientId, BigDecimal amount, MeasureUnit unit) {
        return view(load(ingredientId)).conversion().toBase(amount, unit);
    }

    private void apply(Ingredient i, IngredientInput input, String name) {
        i.name = name;
        i.baseUnit = input.baseUnit();
        i.densityKgPerL = input.densityKgPerL();
        i.pieceWeightKg = input.pieceWeightKg();
    }

    private void ensureUniqueName(String name, Long ownId) {
        repository.findByNameIgnoreCase(name).filter(other -> !other.id.equals(ownId)).ifPresent(other -> {
            throw new BusinessRuleException("Eine Zutat „" + other.name + "“ gibt es bereits.");
        });
    }

    private Ingredient load(long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Zutat " + id + " nicht gefunden"));
    }

    private IngredientView view(Ingredient i) {
        boolean locked = i.id != null && usages.orderedStream().anyMatch(u -> u.locksBaseUnit(i.id));
        return i.view(locked);
    }
}
