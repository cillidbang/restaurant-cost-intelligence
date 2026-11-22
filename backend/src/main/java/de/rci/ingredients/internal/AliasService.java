package de.rci.ingredients.internal;

import de.rci.audit.Actor;
import de.rci.audit.AuditLog;
import de.rci.ingredients.AliasView;
import de.rci.ingredients.Aliases;
import de.rci.ingredients.PackageDefinition;
import de.rci.shared.NotFoundException;
import de.rci.suppliers.SuppliersMerged;
import java.util.List;
import java.util.Optional;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class AliasService implements Aliases {

    private final IngredientAliasRepository repository;
    private final IngredientRepository ingredients;
    private final AuditLog auditLog;

    AliasService(IngredientAliasRepository repository, IngredientRepository ingredients, AuditLog auditLog) {
        this.repository = repository;
        this.ingredients = ingredients;
        this.auditLog = auditLog;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AliasView> find(long supplierId, String articleNumber, String description) {
        if (articleNumber != null && !articleNumber.isBlank()) {
            Optional<IngredientAlias> byNumber = repository.findBySupplierIdAndArticleNumber(supplierId, articleNumber.strip());
            if (byNumber.isPresent()) {
                return byNumber.map(IngredientAlias::view);
            }
        }
        return repository.findFirstBySupplierIdAndNormalizedDescription(supplierId, Aliases.normalizeDescription(description))
                .map(IngredientAlias::view);
    }

    @Override
    public AliasView save(long supplierId, String articleNumber, String description, long ingredientId,
            PackageDefinition pkg) {
        if (!ingredients.existsById(ingredientId)) {
            throw new NotFoundException("Zutat " + ingredientId + " nicht gefunden");
        }
        String number = articleNumber == null || articleNumber.isBlank() ? null : articleNumber.strip();
        String normalized = Aliases.normalizeDescription(description);
        IngredientAlias alias = (number != null
                ? repository.findBySupplierIdAndArticleNumber(supplierId, number)
                : repository.findFirstBySupplierIdAndArticleNumberIsNullAndNormalizedDescription(supplierId, normalized))
                .orElseGet(IngredientAlias::new);
        AliasView before = alias.id == null ? null : alias.view();
        alias.supplierId = supplierId;
        alias.articleNumber = number;
        alias.description = description == null ? "" : description.strip();
        alias.normalizedDescription = normalized;
        alias.ingredientId = ingredientId;
        alias.packageCount = pkg == null ? null : pkg.count();
        alias.packageContent = pkg == null ? null : pkg.content();
        alias.packageUnit = pkg == null ? null : pkg.unit();
        repository.saveAndFlush(alias);
        AliasView after = alias.view();
        if (before == null || !before.equals(after)) {
            auditLog.record(before == null ? "ALIAS_CREATED" : "ALIAS_UPDATED", "IngredientAlias", alias.id, before,
                    after, Actor.USER);
        }
        return after;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AliasView> forIngredient(long ingredientId) {
        return repository.findByIngredientIdOrderByDescription(ingredientId).stream().map(IngredientAlias::view).toList();
    }

    @Override
    public void delete(long aliasId) {
        IngredientAlias a = repository.findById(aliasId)
                .orElseThrow(() -> new NotFoundException("Alias " + aliasId + " nicht gefunden"));
        AliasView before = a.view();
        repository.delete(a);
        auditLog.record("ALIAS_DELETED", "IngredientAlias", aliasId, before, null, Actor.USER);
    }

    /** Aliase wandern beim Zusammenführen mit; bei Schlüsselkonflikt gewinnt der Alias des Ziels. */
    @EventListener
    void on(SuppliersMerged event) {
        for (IngredientAlias a : repository.findBySupplierId(event.sourceId())) {
            boolean conflict = a.articleNumber != null
                    ? repository.findBySupplierIdAndArticleNumber(event.targetId(), a.articleNumber).isPresent()
                    : repository.findFirstBySupplierIdAndArticleNumberIsNullAndNormalizedDescription(event.targetId(),
                            a.normalizedDescription).isPresent();
            if (conflict) {
                repository.delete(a);
            } else {
                a.supplierId = event.targetId();
            }
        }
        repository.flush();
    }

    /** Aliase einer gelöschten Zutat entfallen mit ihr. */
    void deleteForIngredient(long ingredientId) {
        repository.deleteByIngredientId(ingredientId);
    }
}
