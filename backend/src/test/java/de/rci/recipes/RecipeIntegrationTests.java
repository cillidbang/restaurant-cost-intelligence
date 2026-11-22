package de.rci.recipes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.rci.TestcontainersConfiguration;
import de.rci.ingredients.BaseUnit;
import de.rci.ingredients.IngredientInput;
import de.rci.ingredients.Ingredients;
import de.rci.recipes.RecipeInput.Component;
import de.rci.shared.BusinessRuleException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class RecipeIntegrationTests {

    @Autowired
    Recipes recipes;

    @Autowired
    Ingredients ingredients;

    @Autowired
    JdbcTemplate jdbc;

    long paprika;
    long oil;
    long meat;
    long kajmak;
    String suffix = String.valueOf(System.nanoTime());

    static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    @BeforeEach
    void setUp() {
        paprika = ingredients.create(new IngredientInput("Paprika " + suffix, BaseUnit.KG, null, null)).id();
        oil = ingredients.create(new IngredientInput("Öl " + suffix, BaseUnit.L, null, null)).id();
        meat = ingredients.create(new IngredientInput("Hackfleisch " + suffix, BaseUnit.KG, null, null)).id();
        kajmak = ingredients.create(new IngredientInput("Kajmak " + suffix, BaseUnit.KG, null, null)).id();
        long supplier = jdbc.queryForObject("insert into supplier (name, normalized_name) values ('S', 's') returning id", Long.class);
        jdbc.update("insert into stored_file values (?, 'x.pdf', 'application/pdf', 1, now())", "r" + suffix);
        long doc = jdbc.queryForObject("insert into purchase_document (file_sha256, status, uploaded_at) values (?, 'APPROVED', now()) returning id", Long.class, "r" + suffix);
        long rev = jdbc.queryForObject("insert into document_revision (document_id, number, state) values (?, 1, 'APPROVED') returning id", Long.class, doc);
        price(supplier, doc, rev, paprika, "10", "20.00");
        price(supplier, doc, rev, oil, "5", "20.00");
        price(supplier, doc, rev, meat, "10", "90.00");
    }

    void price(long supplier, long doc, long rev, long ingredient, String qty, String amount) {
        jdbc.update("""
                insert into purchase_price (ingredient_id, supplier_id, line_item_id, revision_id, document_id, price_date,
                  base_quantity, effective_amount, normalized_price)
                values (?, ?, 0, ?, ?, ?, ?::numeric, ?::numeric, ?::numeric / ?::numeric)""",
                ingredient, supplier, rev, doc, LocalDate.now(), qty, amount, amount, qty);
    }

    RecipeView ajvar() {
        return recipes.createRecipe(new RecipeInput("Ajvar-Grundsoße " + suffix, d("2"), YieldUnit.KG, List.of(
                new Component(paprika, null, d("3"), ComponentUnit.KG, d("80")),
                new Component(oil, null, d("200"), ComponentUnit.ML, null))));
    }

    @Test
    void dishWithBaseRecipeIsCalculatedWithRatioMarginAndThresholds() {
        RecipeView sauce = ajvar();
        // 3/0,8 kg × 2 €/kg + 0,2 l × 4 €/l = 8,30 € für 2 kg
        assertThat(sauce.cost().total()).isEqualByComparingTo("8.30");
        assertThat(sauce.costPerYieldUnit()).isEqualByComparingTo("4.15");

        DishView dish = recipes.createDish(new DishInput("Ćevapčići " + suffix, DishInput.Category.FOOD, d("16.05"),
                null, null, List.of(new Component(meat, null, d("250"), ComponentUnit.G, null),
                        new Component(null, sauce.id(), d("100"), ComponentUnit.G, null))));

        // 0,25 kg × 9 €/kg = 2,25 € + 0,1 kg × 4,15 €/kg = 0,415 € → 2,665 €; netto 16,05 / 1,07 = 15,00 €
        assertThat(dish.vatRate()).isEqualByComparingTo("7");
        assertThat(dish.netPrice()).isEqualByComparingTo("15.00");
        assertThat(dish.cost().total()).isEqualByComparingTo("2.665");
        assertThat(dish.costRatio()).isEqualByComparingTo("0.1777");
        assertThat(dish.contributionMargin()).isEqualByComparingTo("12.335");
        assertThat(dish.overTarget()).isFalse();
        // Ziel 30 % × 15 € = 4,50 €; Spielraum 1,835 € / 0,25 kg → Fleisch darf bis 16,34 €/kg kosten
        assertThat(dish.thresholds()).filteredOn(t -> t.ingredientId() == meat).singleElement()
                .satisfies(t -> assertThat(t.maxPrice()).isEqualByComparingTo("16.34"));
    }

    @Test
    void missingPriceMakesDishIncomplete() {
        DishView dish = recipes.createDish(new DishInput("Kajmakteller " + suffix, DishInput.Category.FOOD, d("5.35"),
                null, null, List.of(new Component(kajmak, null, d("80"), ComponentUnit.G, null))));
        assertThat(dish.cost().complete()).isFalse();
        assertThat(dish.cost().missing()).singleElement().asString().contains("kein Preis");
    }

    @Test
    void drinksDefaultTo19PercentAndTargetCanBeOverridden() {
        DishView drink = recipes.createDish(new DishInput("Öl-Shot " + suffix, DishInput.Category.DRINK, d("2.38"), null,
                d("0.25"), List.of(new Component(oil, null, d("20"), ComponentUnit.ML, null))));
        assertThat(drink.vatRate()).isEqualByComparingTo("19");
        assertThat(drink.netPrice()).isEqualByComparingTo("2.00");
        assertThat(drink.targetCostRatio()).isEqualByComparingTo("0.25");
        assertThat(drink.targetOverridden()).isTrue();
    }

    @Test
    void everyChangeCreatesANewImmutableVersion() {
        RecipeView sauce = ajvar();
        recipes.updateRecipe(sauce.id(), new RecipeInput(sauce.name(), d("2"), YieldUnit.KG,
                List.of(new Component(paprika, null, d("3.5"), ComponentUnit.KG, d("80")))));
        assertThat(recipes.versions(sauce.id())).extracting(RecipeVersionView::number).containsExactly(2, 1);
        assertThat(recipes.versions(sauce.id()).getLast().components()).hasSize(2);
        // unveränderte Eingabe erzeugt keine neue Version
        recipes.updateRecipe(sauce.id(), new RecipeInput(sauce.name(), d("2"), YieldUnit.KG,
                List.of(new Component(paprika, null, d("3.5"), ComponentUnit.KG, d("80")))));
        assertThat(recipes.versions(sauce.id())).hasSize(2);
    }

    @Test
    void cyclesAreRejected() {
        RecipeView a = ajvar();
        RecipeView b = recipes.createRecipe(new RecipeInput("Dip " + suffix, d("1"), YieldUnit.KG,
                List.of(new Component(null, a.id(), d("500"), ComponentUnit.G, null))));
        assertThatThrownBy(() -> recipes.updateRecipe(a.id(), new RecipeInput(a.name(), d("2"), YieldUnit.KG,
                List.of(new Component(null, b.id(), d("1"), ComponentUnit.KG, null)))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Ringbezug");
    }

    @Test
    void usedIngredientAndBaseRecipeCannotBeDeleted() {
        RecipeView a = ajvar();
        recipes.createDish(new DishInput("Teller " + suffix, DishInput.Category.FOOD, d("10"), null, null,
                List.of(new Component(null, a.id(), d("100"), ComponentUnit.G, null))));
        ingredients.delete(kajmak);
        assertThatThrownBy(() -> ingredients.delete(paprika)).hasMessageContaining("verwendet");
        assertThatThrownBy(() -> recipes.deleteRecipe(a.id())).hasMessageContaining("Grundrezept");
    }
}
