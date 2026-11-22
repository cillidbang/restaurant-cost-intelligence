package de.rci.recipes.internal;

import static org.assertj.core.api.Assertions.assertThat;

import de.rci.ingredients.BaseUnit;
import de.rci.ingredients.IngredientView;
import de.rci.prices.CalculationPrice;
import de.rci.recipes.ComponentUnit;
import de.rci.recipes.RecipeInput.Component;
import de.rci.recipes.YieldUnit;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CalculatorTests {

    final Map<Long, IngredientView> ingredients = new HashMap<>();
    final Map<Long, CalculationPrice> prices = new HashMap<>();
    final Map<Long, Calculator.RecipeData> recipes = new HashMap<>();
    final Calculator calc = new Calculator(new Calculator.Lookup() {
        public Optional<IngredientView> ingredient(long id) {
            return Optional.ofNullable(ingredients.get(id));
        }

        public Optional<CalculationPrice> price(long id) {
            return Optional.ofNullable(prices.get(id));
        }

        public Optional<Calculator.RecipeData> recipe(long id) {
            return Optional.ofNullable(recipes.get(id));
        }
    });

    static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    void ingredient(long id, String name, BaseUnit unit, String price, boolean stale, String density, String pieceWeight) {
        ingredients.put(id, new IngredientView(id, name, unit, density == null ? null : d(density),
                pieceWeight == null ? null : d(pieceWeight), false));
        if (price != null) {
            prices.put(id, new CalculationPrice(id, d(price), stale, LocalDate.now(), d(price), null, null, 90));
        }
    }

    static Component ing(long id, String qty, ComponentUnit unit, String usable) {
        return new Component(id, null, d(qty), unit, usable == null ? null : d(usable));
    }

    @Test
    void usabilityIncreasesPurchasedQuantity() {
        ingredient(1, "Zwiebel", BaseUnit.KG, "1.00", false, null, null);
        var r = calc.calculate(new Calculator.RecipeData(10, "Test", d("1"), YieldUnit.PORTION,
                List.of(ing(1, "100", ComponentUnit.G, "90"))));
        // 100 g bei 90 % Verwertbarkeit → 111 g eingekauft
        assertThat(r.total()).isEqualByComparingTo("0.1111111111111111");
        assertThat(r.cost().total()).isEqualByComparingTo("0.1111");
        assertThat(r.complete()).isTrue();
    }

    @Test
    void nestedBaseRecipeCostsPerYieldUnit() {
        ingredient(1, "Paprika", BaseUnit.KG, "2.00", false, null, null);
        ingredient(2, "Öl", BaseUnit.L, "4.00", false, null, null);
        // Ajvar-Grundsoße: 2 kg Ausbeute aus 3 kg Paprika (80 % verwertbar) und 0,2 l Öl
        recipes.put(20L, new Calculator.RecipeData(20, "Ajvar-Grundsoße", d("2"), YieldUnit.KG,
                List.of(ing(1, "3", ComponentUnit.KG, "80"), ing(2, "200", ComponentUnit.ML, null))));
        // Soße kostet 3/0,8×2 + 0,2×4 = 7,50 + 0,80 = 8,30 € → 4,15 €/kg; 50 g davon = 0,2075 €
        var dish = calc.calculate(new Calculator.RecipeData(30, "Ćevapčići", d("1"), YieldUnit.PORTION,
                List.of(new Component(null, 20L, d("50"), ComponentUnit.G, null))));
        assertThat(dish.total()).isEqualByComparingTo("0.2075");
        assertThat(dish.purchasePerIngredient().get(1L)).isEqualByComparingTo("0.09375");
    }

    @Test
    void missingPriceMakesCalculationIncompleteWithPartialSum() {
        ingredient(1, "Zwiebel", BaseUnit.KG, "1.00", false, null, null);
        ingredient(2, "Kajmak", BaseUnit.KG, null, false, null, null);
        var r = calc.calculate(new Calculator.RecipeData(10, "Test", d("1"), YieldUnit.PORTION,
                List.of(ing(1, "1", ComponentUnit.KG, null), ing(2, "50", ComponentUnit.G, null))));
        assertThat(r.complete()).isFalse();
        assertThat(r.total()).isEqualByComparingTo("1");
        assertThat(r.missing()).containsExactly("Kajmak: kein Preis");
    }

    @Test
    void stalePriceIsMarkedButComplete() {
        ingredient(1, "Zwiebel", BaseUnit.KG, "1.00", true, null, null);
        var r = calc.calculate(new Calculator.RecipeData(10, "Test", d("1"), YieldUnit.PORTION,
                List.of(ing(1, "1", ComponentUnit.KG, null))));
        assertThat(r.complete()).isTrue();
        assertThat(r.stale()).containsExactly("Zwiebel");
    }

    @Test
    void conversionRuleIsNeededAcrossDimensions() {
        ingredient(1, "Ei", BaseUnit.PIECE, "0.25", false, null, null);
        var r = calc.calculate(new Calculator.RecipeData(10, "Test", d("1"), YieldUnit.PORTION,
                List.of(ing(1, "120", ComponentUnit.G, null))));
        assertThat(r.complete()).isFalse();
        ingredient(1, "Ei", BaseUnit.PIECE, "0.25", false, null, "0.06");
        assertThat(calc.calculate(new Calculator.RecipeData(10, "Test", d("1"), YieldUnit.PORTION,
                List.of(ing(1, "120", ComponentUnit.G, null)))).total()).isEqualByComparingTo("0.5");
    }

    @Test
    void draftBeerWithTapLoss() {
        ingredient(1, "Bier Hell (Fass)", BaseUnit.L, "2.85", false, null, null);
        var r = calc.calculate(new Calculator.RecipeData(10, "Helles vom Fass 0,5 l", d("1"), YieldUnit.PORTION,
                List.of(ing(1, "0.5", ComponentUnit.L, "95"))));
        assertThat(r.cost().total()).isEqualByComparingTo("1.5000");
    }

    @Test
    void unitMismatchWithBaseRecipeYieldIsReported() {
        recipes.put(20L, new Calculator.RecipeData(20, "Soße", d("2"), YieldUnit.KG, List.of()));
        var r = calc.calculate(new Calculator.RecipeData(30, "X", d("1"), YieldUnit.PORTION,
                List.of(new Component(null, 20L, d("1"), ComponentUnit.L, null))));
        assertThat(r.complete()).isFalse();
        assertThat(r.missing().getFirst()).contains("passt nicht zur Ausbeute");
    }
}
