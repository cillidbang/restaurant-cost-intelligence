package de.rci.documents.internal;

import de.rci.ingredients.IngredientUsage;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Meldet Zutaten, die Belegpositionen zugeordnet sind (dürfen nicht gelöscht werden). */
@Component
class DocumentIngredientUsage implements IngredientUsage {

    private final DocumentRevisionRepository revisions;

    DocumentIngredientUsage(DocumentRevisionRepository revisions) {
        this.revisions = revisions;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> usage(long ingredientId) {
        long n = revisions.countLinesWithIngredient(ingredientId);
        return n == 0 ? Optional.empty() : Optional.of("in " + n + " Belegpositionen zugeordnet");
    }
}
