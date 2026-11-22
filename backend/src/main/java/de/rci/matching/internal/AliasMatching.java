package de.rci.matching.internal;

import de.rci.ingredients.Aliases;
import de.rci.matching.LineToMatch;
import de.rci.matching.Match;
import de.rci.matching.Matching;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/** Stufe B: zuerst Alias über Artikelnummer, dann über normalisierte Bezeichnung. Der LLM-Vorschlag folgt in Schnitt 8. */
@Service
class AliasMatching implements Matching {

    private final Aliases aliases;

    AliasMatching(Aliases aliases) {
        this.aliases = aliases;
    }

    @Override
    public List<Match> match(long supplierId, List<LineToMatch> lines) {
        List<Match> result = new ArrayList<>();
        for (LineToMatch line : lines) {
            aliases.find(supplierId, line.articleNumber(), line.description()).ifPresent(a -> result.add(
                    new Match(line.position(), a.ingredientId(), "ALIAS", a.packageDefinition(), null, null)));
        }
        return result;
    }
}
