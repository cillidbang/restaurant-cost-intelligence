package de.rci.matching;

import static org.assertj.core.api.Assertions.assertThat;

import de.rci.TestcontainersConfiguration;
import de.rci.extraction.LlmClient;
import de.rci.ingredients.Aliases;
import de.rci.ingredients.BaseUnit;
import de.rci.ingredients.IngredientInput;
import de.rci.ingredients.Ingredients;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Stufe B: Alias vor Modell, ein Aufruf für alle offenen Positionen, Vorschläge prüfen. */
@SpringBootTest
@Import({ TestcontainersConfiguration.class, MatchingIntegrationTests.FakeModel.class })
@Transactional
class MatchingIntegrationTests {

    @TestConfiguration
    static class FakeModel implements LlmClient {
        final List<Request> requests = new ArrayList<>();
        Function<Request, String> answer = r -> "{\"matches\":[]}";

        @Bean
        @Primary
        LlmClient fakeLlm() {
            return this;
        }

        @Override
        public boolean available() {
            return true;
        }

        @Override
        public <T> Response<T> complete(Request request, Class<T> type) {
            requests.add(request);
            String json = answer.apply(request);
            return new Response<>(JsonMapper.builder().build().readValue(json, type), json, "fake");
        }
    }

    @Autowired
    Matching matching;

    @Autowired
    Ingredients ingredients;

    @Autowired
    Aliases aliases;

    @Autowired
    FakeModel model;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void aliasFirstThenOneModelCallForTheRest() {
        long supplier = jdbc.queryForObject("insert into supplier (name, normalized_name) values ('S', 's') returning id", Long.class);
        long tomato = ingredients.create(new IngredientInput("Tomate Matchtest", BaseUnit.KG, null, null)).id();
        long onion = ingredients.create(new IngredientInput("Zwiebel Matchtest", BaseUnit.KG, null, null)).id();
        aliases.save(supplier, "T31", "Tomaten Roma 6kg Kiste", tomato, null);
        model.requests.clear();
        model.answer = r -> """
                {"matches":[
                  {"position":2,"ingredientId":%d,"newIngredientName":"","newIngredientBaseUnit":""},
                  {"position":3,"ingredientId":0,"newIngredientName":"Paprika rot Bio","newIngredientBaseUnit":"KG"},
                  {"position":4,"ingredientId":999999,"newIngredientName":"","newIngredientBaseUnit":""},
                  {"position":77,"ingredientId":%d,"newIngredientName":"","newIngredientBaseUnit":""}
                ]}""".formatted(onion, onion);

        List<Match> result = matching.match(supplier, List.of(
                new LineToMatch(1, "T31", "Tomaten Roma 6kg Kiste", "Kiste"),
                new LineToMatch(2, null, "ZWIEBEL GELB 10KG", "SCK"),
                new LineToMatch(3, null, "Paprika rot BIO 5kg", "KI"),
                new LineToMatch(4, null, "Unbekanntes", "Stk")));

        assertThat(model.requests).hasSize(1);
        String prompt = ((LlmClient.Text) model.requests.getFirst().parts().getFirst()).text();
        assertThat(prompt).contains("Zwiebel Matchtest").doesNotContain("Tomaten Roma");
        assertThat(result).contains(new Match(1, tomato, "ALIAS", null, null, null),
                new Match(2, onion, "LLM_PROPOSAL", null, null, null),
                new Match(3, null, "LLM_PROPOSAL", null, "Paprika rot Bio", "KG"));
        assertThat(result).extracting(Match::position).doesNotContain(4, 77);
    }

    @Test
    void modelFailureLeavesLinesWithoutProposal() {
        model.answer = r -> {
            throw new IllegalStateException("kaputt");
        };
        assertThat(matching.match(null, List.of(new LineToMatch(1, null, "Gurken", "Stk")))).isEmpty();
    }
}
