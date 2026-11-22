package de.rci.recipes.internal;

import de.rci.ingredients.IngredientView;
import de.rci.ingredients.MeasureUnit;
import de.rci.prices.CalculationPrice;
import de.rci.recipes.ComponentUnit;
import de.rci.recipes.Cost;
import de.rci.recipes.RecipeInput;
import de.rci.recipes.YieldUnit;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Rezeptkalkulation als reine Funktion (FR-RCP-3/6): Kosten je Bestandteil mit Verwertbarkeit, verschachtelte
 * Grundrezepte über Kosten je Ausbeute-Einheit, Vollständigkeit. Ungerundet gerechnet, gerundet erst im Ergebnis
 * (ADR 0007).
 */
class Calculator {

    static final MathContext MC = MathContext.DECIMAL64;
    static final BigDecimal HUNDRED = new BigDecimal("100");

    record RecipeData(long id, String name, BigDecimal yieldQuantity, YieldUnit yieldUnit,
            List<RecipeInput.Component> components) {
    }

    interface Lookup {
        Optional<IngredientView> ingredient(long id);

        Optional<CalculationPrice> price(long ingredientId);

        Optional<RecipeData> recipe(long id);
    }

    /** Ergebnis mit eingekaufter Grundmenge je Zutat für die ganze Ausbeute (für Preisschwellen, FR-RCP-9). */
    record Result(BigDecimal total, boolean complete, List<String> missing, List<String> stale, List<Cost.Line> lines,
            Map<Long, BigDecimal> purchasePerIngredient) {

        Cost cost() {
            return new Cost(money(total), complete, missing, stale, lines);
        }
    }

    private final Lookup lookup;

    Calculator(Lookup lookup) {
        this.lookup = lookup;
    }

    Result calculate(RecipeData recipe) {
        return calculate(recipe, new HashSet<>());
    }

    private Result calculate(RecipeData recipe, Set<Long> path) {
        path.add(recipe.id());
        BigDecimal total = BigDecimal.ZERO;
        boolean complete = true;
        List<String> missing = new ArrayList<>();
        List<String> stale = new ArrayList<>();
        List<Cost.Line> lines = new ArrayList<>();
        Map<Long, BigDecimal> per = new HashMap<>();
        for (RecipeInput.Component c : recipe.components()) {
            BigDecimal usable = c.usablePercent() == null ? HUNDRED : c.usablePercent();
            BigDecimal usableFactor = usable.divide(HUNDRED, MC);
            if (c.ingredientId() != null) {
                Optional<IngredientView> ing = lookup.ingredient(c.ingredientId());
                if (ing.isEmpty()) {
                    complete = false;
                    missing.add("Zutat " + c.ingredientId() + " fehlt");
                    lines.add(problem(c, "Zutat " + c.ingredientId(), usable, "Zutat existiert nicht mehr"));
                    continue;
                }
                IngredientView i = ing.get();
                Optional<BigDecimal> base = c.unit().measureUnit().flatMap(u -> i.conversion().toBase(c.quantity(), u));
                if (base.isEmpty()) {
                    complete = false;
                    missing.add(i.name() + ": Umrechnung " + label(c.unit()) + " → " + label(i.baseUnit().asMeasureUnit()) + " fehlt");
                    lines.add(problem(c, i.name(), usable, "Umrechnungsregel fehlt"));
                    continue;
                }
                BigDecimal purchase = base.get().divide(usableFactor, MC);
                per.merge(i.id(), purchase, BigDecimal::add);
                Optional<CalculationPrice> price = lookup.price(i.id());
                if (price.isEmpty()) {
                    complete = false;
                    missing.add(i.name() + ": kein Preis");
                    lines.add(new Cost.Line(i.id(), null, i.name(), c.quantity(), c.unit(), usable, qty(purchase),
                            label(i.baseUnit().asMeasureUnit()), null, null, false, "kein Preis"));
                    continue;
                }
                BigDecimal cost = purchase.multiply(price.get().price(), MC);
                total = total.add(cost);
                if (price.get().stale()) {
                    stale.add(i.name());
                }
                lines.add(new Cost.Line(i.id(), null, i.name(), c.quantity(), c.unit(), usable, qty(purchase),
                        label(i.baseUnit().asMeasureUnit()), unitPrice(price.get().price()), money(cost),
                        price.get().stale(), null));
            } else if (c.baseRecipeId() != null) {
                Optional<RecipeData> sub = lookup.recipe(c.baseRecipeId());
                if (sub.isEmpty() || path.contains(c.baseRecipeId())) {
                    complete = false;
                    String reason = sub.isEmpty() ? "Grundrezept existiert nicht mehr" : "Zyklus";
                    missing.add(reason);
                    lines.add(problem(c, sub.map(RecipeData::name).orElse("Rezept " + c.baseRecipeId()), usable, reason));
                    continue;
                }
                RecipeData s = sub.get();
                Optional<BigDecimal> inYield = inYieldUnit(c.quantity(), c.unit(), s.yieldUnit());
                if (inYield.isEmpty()) {
                    complete = false;
                    missing.add(s.name() + ": Einheit " + label(c.unit()) + " passt nicht zur Ausbeute in " + label(s.yieldUnit()));
                    lines.add(problem(c, s.name(), usable, "Einheit passt nicht zur Ausbeute"));
                    continue;
                }
                Result sr = calculate(s, new HashSet<>(path));
                BigDecimal share = inYield.get().divide(s.yieldQuantity(), MC).divide(usableFactor, MC);
                BigDecimal cost = sr.total().multiply(share, MC);
                total = total.add(cost);
                complete &= sr.complete();
                sr.missing().forEach(m -> missing.add(s.name() + " › " + m));
                stale.addAll(sr.stale());
                sr.purchasePerIngredient().forEach((k, v) -> per.merge(k, v.multiply(share, MC), BigDecimal::add));
                BigDecimal perYieldUnit = sr.total().divide(s.yieldQuantity(), MC);
                lines.add(new Cost.Line(null, s.id(), s.name(), c.quantity(), c.unit(), usable,
                        qty(inYield.get().divide(usableFactor, MC)), label(s.yieldUnit()), unitPrice(perYieldUnit),
                        money(cost), !sr.stale().isEmpty(), sr.complete() ? null : "Grundrezept unvollständig"));
            }
        }
        return new Result(total, complete, missing, stale.stream().distinct().toList(), lines, per);
    }

    /** Menge in der Ausbeute-Einheit des Grundrezepts; Portionen nur zu Portionen. */
    static Optional<BigDecimal> inYieldUnit(BigDecimal quantity, ComponentUnit unit, YieldUnit yield) {
        if (unit == ComponentUnit.PORTION || yield == YieldUnit.PORTION) {
            return unit == ComponentUnit.PORTION && yield == YieldUnit.PORTION ? Optional.of(quantity) : Optional.empty();
        }
        MeasureUnit from = unit.measureUnit().orElseThrow();
        MeasureUnit to = yield.measureUnit().orElseThrow();
        if (from.dimension() != to.dimension()) {
            return Optional.empty();
        }
        return Optional.of(quantity.multiply(from.factorToMain(), MC).divide(to.factorToMain(), MC));
    }

    private static Cost.Line problem(RecipeInput.Component c, String name, BigDecimal usable, String problem) {
        return new Cost.Line(c.ingredientId(), c.baseRecipeId(), name, c.quantity(), c.unit(), usable, null, null, null,
                null, false, problem);
    }

    static BigDecimal money(BigDecimal v) {
        return v == null ? null : v.setScale(4, RoundingMode.HALF_UP);
    }

    static BigDecimal unitPrice(BigDecimal v) {
        return v == null ? null : v.setScale(6, RoundingMode.HALF_UP);
    }

    static BigDecimal qty(BigDecimal v) {
        return v == null ? null : v.setScale(6, RoundingMode.HALF_UP);
    }

    static String label(Object unit) {
        return switch (String.valueOf(unit)) {
            case "G" -> "g";
            case "KG" -> "kg";
            case "ML" -> "ml";
            case "L" -> "l";
            case "PIECE" -> "Stück";
            case "PORTION" -> "Portion";
            default -> String.valueOf(unit);
        };
    }
}
