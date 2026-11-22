package de.rci.matching.internal;

import de.rci.extraction.LlmClient;
import de.rci.files.FileStore;
import de.rci.ingredients.Aliases;
import de.rci.ingredients.IngredientView;
import de.rci.ingredients.Ingredients;
import de.rci.matching.LineToMatch;
import de.rci.matching.Match;
import de.rci.matching.Matching;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

/**
 * Stufe B (FR-MAT-2): zuerst Alias (Artikelnummer, dann normalisierte Bezeichnung), danach ein LLM-Aufruf für alle
 * offenen Positionen mit der Zutatenliste. Ein Fehler des Modells verhindert die Verarbeitung nicht – die Positionen
 * bleiben dann ohne Vorschlag (NO_INGREDIENT).
 */
@Service
class DefaultMatching implements Matching {

    static final String PROMPT_VERSION = "matching-v1";
    private static final Logger log = LoggerFactory.getLogger(DefaultMatching.class);
    private static final Set<String> BASE_UNITS = Set.of("KG", "L", "PIECE");

    private final Aliases aliases;
    private final Ingredients ingredients;
    private final LlmClient llm;
    private final String prompt;

    DefaultMatching(Aliases aliases, Ingredients ingredients, LlmClient llm) {
        this.aliases = aliases;
        this.ingredients = ingredients;
        this.llm = llm;
        try {
            this.prompt = new String(new ClassPathResource("prompts/" + PROMPT_VERSION + ".txt").getInputStream()
                    .readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public List<Match> match(Long supplierId, List<LineToMatch> lines) {
        List<Match> result = new ArrayList<>();
        List<LineToMatch> open = new ArrayList<>();
        for (LineToMatch line : lines) {
            var alias = supplierId == null ? java.util.Optional.<de.rci.ingredients.AliasView>empty()
                    : aliases.find(supplierId, line.articleNumber(), line.description());
            if (alias.isPresent()) {
                result.add(new Match(line.position(), alias.get().ingredientId(), "ALIAS",
                        alias.get().packageDefinition(), null, null));
            } else {
                open.add(line);
            }
        }
        if (!open.isEmpty() && llm.available()) {
            try {
                result.addAll(propose(open));
            } catch (RuntimeException e) {
                log.warn("Zuordnungsvorschläge nicht möglich: {}", e.getMessage());
            }
        }
        return result;
    }

    @Override
    public List<Match> aliasesOnly(long supplierId, List<LineToMatch> lines) {
        List<Match> result = new ArrayList<>();
        for (LineToMatch line : lines) {
            aliases.find(supplierId, line.articleNumber(), line.description()).ifPresent(a -> result.add(
                    new Match(line.position(), a.ingredientId(), "ALIAS", a.packageDefinition(), null, null)));
        }
        return result;
    }

    private List<Match> propose(List<LineToMatch> open) {
        List<IngredientView> catalog = ingredients.list(null);
        StringBuilder user = new StringBuilder("Zutaten (id | Name | Basiseinheit):\n");
        catalog.forEach(i -> user.append(i.id()).append(" | ").append(i.name()).append(" | ").append(i.baseUnit())
                .append('\n'));
        if (catalog.isEmpty()) {
            user.append("(noch keine)\n");
        }
        user.append("\n<positionen>\n");
        open.forEach(l -> user.append(l.position()).append(" | ").append(l.description())
                .append(l.unit() == null ? "" : " | Einheit " + l.unit()).append('\n'));
        user.append("</positionen>\n");
        String key = FileStore.sha256((PROMPT_VERSION + "\n" + user).getBytes(StandardCharsets.UTF_8));
        var response = llm.complete(new LlmClient.Request(key, PROMPT_VERSION, prompt,
                List.of(new LlmClient.Text(user.toString())), 8000), LlmMatches.class);
        Map<Long, IngredientView> byId = catalog.stream()
                .collect(Collectors.toMap(IngredientView::id, Function.identity()));
        Set<Integer> asked = open.stream().map(LineToMatch::position).collect(Collectors.toSet());
        List<Match> out = new ArrayList<>();
        for (LlmMatches.Item m : response.value().matches() == null ? List.<LlmMatches.Item>of() : response.value().matches()) {
            if (!asked.remove(m.position())) {
                continue;
            }
            if (m.ingredientId() > 0 && byId.containsKey(m.ingredientId())) {
                out.add(new Match(m.position(), m.ingredientId(), "LLM_PROPOSAL", null, null, null));
            } else if (m.newIngredientName() != null && !m.newIngredientName().isBlank()) {
                String unit = m.newIngredientBaseUnit() == null ? "KG" : m.newIngredientBaseUnit().strip().toUpperCase();
                String name = m.newIngredientName().strip();
                var existing = ingredients.findByName(name);
                out.add(existing.isPresent()
                        ? new Match(m.position(), existing.get().id(), "LLM_PROPOSAL", null, null, null)
                        : new Match(m.position(), null, "LLM_PROPOSAL", null, name, BASE_UNITS.contains(unit) ? unit : "KG"));
            }
        }
        return out;
    }
}
