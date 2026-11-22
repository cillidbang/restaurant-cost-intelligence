package de.rci.recipes.internal;

import de.rci.audit.Actor;
import de.rci.audit.AuditLog;
import de.rci.ingredients.IngredientUsage;
import de.rci.ingredients.IngredientView;
import de.rci.ingredients.Ingredients;
import de.rci.prices.CalculationPrice;
import de.rci.prices.Prices;
import de.rci.recipes.Cost;
import de.rci.recipes.DishInput;
import de.rci.recipes.DishView;
import de.rci.recipes.RecipeInput;
import de.rci.recipes.RecipeVersionView;
import de.rci.recipes.RecipeView;
import de.rci.recipes.Recipes;
import de.rci.recipes.YieldUnit;
import de.rci.shared.BusinessRuleException;
import de.rci.shared.NotFoundException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Rezepte, Gerichte und Kalkulation bei jeder Abfrage (FR-RCP-7): nichts wird gespeichert. */
@Service
@Transactional
class RecipeService implements Recipes, IngredientUsage {

    private static final MathContext MC = MathContext.DECIMAL64;
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final RecipeRepository recipes;
    private final DishRepository dishes;
    private final Ingredients ingredients;
    private final Prices prices;
    private final AuditLog auditLog;
    private final Clock clock;
    private final BigDecimal defaultTarget;

    RecipeService(RecipeRepository recipes, DishRepository dishes, Ingredients ingredients, Prices prices,
            AuditLog auditLog, Clock clock, @Value("${rci.recipes.target-cost-ratio:0.30}") BigDecimal defaultTarget) {
        this.recipes = recipes;
        this.dishes = dishes;
        this.ingredients = ingredients;
        this.prices = prices;
        this.auditLog = auditLog;
        this.clock = clock;
        this.defaultTarget = defaultTarget;
    }

    // ------------------------------------------------------------------ Rezepte

    @Override
    @Transactional(readOnly = true)
    public List<RecipeView> listRecipes() {
        CachingCalculator calc = calculator();
        return recipes.findAllSorted().stream().map(r -> view(r, calc)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public RecipeView recipe(long id) {
        return view(load(id), calculator());
    }

    @Override
    public RecipeView createRecipe(RecipeInput input) {
        Recipe r = newRecipe(input.name());
        addVersion(r, input.yieldQuantity(), input.yieldUnit(), input.components());
        RecipeView view = view(r, calculator());
        auditLog.record("RECIPE_CREATED", "Recipe", r.id, null, input, Actor.USER);
        return view;
    }

    @Override
    public RecipeView updateRecipe(long id, RecipeInput input) {
        Recipe r = load(id);
        String name = input.name().strip();
        if (!r.name.equalsIgnoreCase(name)) {
            ensureUniqueRecipeName(name, id);
        }
        String before = r.name;
        r.name = name;
        dishes.findByRecipeId(id).ifPresent(d -> {
            if (input.yieldUnit() != YieldUnit.PORTION || input.yieldQuantity().compareTo(BigDecimal.ONE) != 0) {
                throw new BusinessRuleException("Das Rezept eines Gerichts ergibt genau 1 Portion.");
            }
        });
        boolean changed = changed(r.current(), input.yieldQuantity(), input.yieldUnit(), input.components());
        if (changed) {
            addVersion(r, input.yieldQuantity(), input.yieldUnit(), input.components());
            auditLog.record("RECIPE_VERSION_CREATED", "Recipe", id, Map.of("version", r.versions.size() - 1),
                    Map.of("version", r.versions.size(), "recipe", input), Actor.USER);
        } else if (!before.equals(name)) {
            auditLog.record("RECIPE_RENAMED", "Recipe", id, before, name, Actor.USER);
        }
        recipes.flush();
        return view(r, calculator());
    }

    @Override
    public void deleteRecipe(long id) {
        Recipe r = load(id);
        if (dishes.findByRecipeId(id).isPresent()) {
            throw new BusinessRuleException("Das Rezept gehört zu einem Gericht; bitte das Gericht löschen.");
        }
        List<String> users = recipes.namesUsing(id);
        if (!users.isEmpty()) {
            throw new BusinessRuleException("„" + r.name + "“ wird als Grundrezept verwendet in: " + String.join(", ", users) + ".");
        }
        recipes.delete(r);
        auditLog.record("RECIPE_DELETED", "Recipe", id, r.name, null, Actor.USER);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecipeVersionView> versions(long id) {
        return load(id).versions.stream().map(v -> new RecipeVersionView(v.number, v.validFrom, v.yieldQuantity,
                v.yieldUnit, v.components.stream().map(ComponentEntry::toInput).toList())).toList().reversed();
    }

    // ------------------------------------------------------------------ Gerichte

    @Override
    @Transactional(readOnly = true)
    public List<DishView> listDishes() {
        CachingCalculator calc = calculator();
        return dishes.findAllSorted().stream().map(d -> dishView(d, calc)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public DishView dish(long id) {
        return dishView(loadDish(id), calculator());
    }

    @Override
    public DishView createDish(DishInput input) {
        String name = input.name().strip();
        dishes.findByNameIgnoreCase(name).ifPresent(d -> {
            throw new BusinessRuleException("Ein Gericht „" + d.name + "“ gibt es bereits.");
        });
        Recipe r = newRecipe(name);
        addVersion(r, BigDecimal.ONE, YieldUnit.PORTION, input.components());
        var d = new Dish();
        d.name = name;
        d.recipeId = r.id;
        applyDish(d, input);
        dishes.saveAndFlush(d);
        auditLog.record("DISH_CREATED", "Dish", d.id, null, input, Actor.USER);
        return dishView(d, calculator());
    }

    @Override
    public DishView updateDish(long id, DishInput input) {
        Dish d = loadDish(id);
        Recipe r = load(d.recipeId);
        String name = input.name().strip();
        if (!d.name.equalsIgnoreCase(name)) {
            dishes.findByNameIgnoreCase(name).ifPresent(o -> {
                throw new BusinessRuleException("Ein Gericht „" + o.name + "“ gibt es bereits.");
            });
            ensureUniqueRecipeName(name, r.id);
        }
        Map<String, Object> before = dishFields(d);
        d.name = name;
        r.name = name;
        applyDish(d, input);
        if (changed(r.current(), BigDecimal.ONE, YieldUnit.PORTION, input.components())) {
            addVersion(r, BigDecimal.ONE, YieldUnit.PORTION, input.components());
            auditLog.record("RECIPE_VERSION_CREATED", "Recipe", r.id, null, Map.of("version", r.versions.size()),
                    Actor.USER);
        }
        dishes.flush();
        Map<String, Object> after = dishFields(d);
        if (!before.equals(after)) {
            auditLog.record("DISH_UPDATED", "Dish", id, before, after, Actor.USER);
        }
        return dishView(d, calculator());
    }

    @Override
    public void deleteDish(long id) {
        Dish d = loadDish(id);
        Recipe r = load(d.recipeId);
        List<String> users = recipes.namesUsing(r.id);
        if (!users.isEmpty()) {
            throw new BusinessRuleException("Das Rezept dieses Gerichts wird verwendet in: " + String.join(", ", users) + ".");
        }
        dishes.delete(d);
        dishes.flush();
        recipes.delete(r);
        auditLog.record("DISH_DELETED", "Dish", id, d.name, null, Actor.USER);
    }

    private void applyDish(Dish d, DishInput input) {
        d.category = input.category();
        d.grossPrice = input.grossPrice();
        d.vatRate = input.vatRate() != null ? input.vatRate()
                : input.category() == DishInput.Category.DRINK ? new BigDecimal("19") : new BigDecimal("7");
        d.targetCostRatio = input.targetCostRatio();
    }

    private static Map<String, Object> dishFields(Dish d) {
        Map<String, Object> m = new HashMap<>();
        m.put("name", d.name);
        m.put("category", d.category);
        m.put("grossPrice", d.grossPrice);
        m.put("vatRate", d.vatRate);
        m.put("targetCostRatio", d.targetCostRatio);
        return m;
    }

    // ------------------------------------------------------------------ Ansichten

    private RecipeView view(Recipe r, CachingCalculator calc) {
        RecipeVersion v = r.current();
        Calculator.Result res = calc.calculate(data(r));
        BigDecimal perUnit = res.total().divide(v.yieldQuantity, MC).setScale(6, RoundingMode.HALF_UP);
        return new RecipeView(r.id, r.name, v.number, v.validFrom, v.yieldQuantity, v.yieldUnit,
                v.components.stream().map(ComponentEntry::toInput).toList(), res.cost(), perUnit,
                dishes.findByRecipeId(r.id).map(d -> d.id).orElse(null), recipes.namesUsing(r.id));
    }

    private DishView dishView(Dish d, CachingCalculator calc) {
        Recipe r = load(d.recipeId);
        Calculator.Result res = calc.calculate(data(r));
        Cost cost = res.cost();
        BigDecimal net = d.grossPrice.divide(BigDecimal.ONE.add(d.vatRate.divide(HUNDRED, MC)), MC);
        BigDecimal ratio = net.signum() == 0 ? null : res.total().divide(net, MC).setScale(4, RoundingMode.HALF_UP);
        BigDecimal target = d.targetCostRatio != null ? d.targetCostRatio : defaultTarget;
        BigDecimal margin = net.subtract(res.total()).setScale(4, RoundingMode.HALF_UP);
        BigDecimal budget = target.multiply(net, MC).subtract(res.total());
        List<DishView.Threshold> thresholds = new ArrayList<>();
        res.purchasePerIngredient().forEach((ingredientId, q) -> {
            if (q.signum() <= 0) {
                return;
            }
            Optional<CalculationPrice> p = calc.price(ingredientId);
            Optional<IngredientView> ing = calc.ingredient(ingredientId);
            if (p.isPresent() && ing.isPresent()) {
                BigDecimal max = p.get().price().add(budget.divide(q, MC)).setScale(4, RoundingMode.HALF_UP);
                thresholds.add(new DishView.Threshold(ingredientId, ing.get().name(), p.get().price(), max,
                        q.setScale(6, RoundingMode.HALF_UP), Calculator.label(ing.get().baseUnit())));
            }
        });
        thresholds.sort((a, b) -> a.ingredientName().compareToIgnoreCase(b.ingredientName()));
        return new DishView(d.id, d.name, d.category, d.grossPrice, d.vatRate, net.setScale(4, RoundingMode.HALF_UP),
                r.id, r.current().number, r.current().components.stream().map(ComponentEntry::toInput).toList(), cost,
                ratio, margin, target, d.targetCostRatio != null, ratio != null && ratio.compareTo(target) > 0,
                thresholds);
    }

    // ------------------------------------------------------------------ Kalkulation

    /** Calculator mit Zwischenspeicher je Anfrage; Stichtag heute. */
    private CachingCalculator calculator() {
        return new CachingCalculator(LocalDate.now(clock));
    }

    private final class CachingCalculator extends Calculator {
        private final Map<Long, Optional<IngredientView>> ingredientCache;
        private final Map<Long, Optional<CalculationPrice>> priceCache;

        CachingCalculator(LocalDate date) {
            this(date, new HashMap<>(), new HashMap<>());
        }

        private CachingCalculator(LocalDate date, Map<Long, Optional<IngredientView>> ic,
                Map<Long, Optional<CalculationPrice>> pc) {
            super(new Lookup() {
                public Optional<IngredientView> ingredient(long id) {
                    return ic.computeIfAbsent(id, k -> {
                        try {
                            return Optional.of(ingredients.get(k));
                        } catch (NotFoundException e) {
                            return Optional.empty();
                        }
                    });
                }

                public Optional<CalculationPrice> price(long id) {
                    return pc.computeIfAbsent(id, k -> prices.calculationPrice(k, date));
                }

                public Optional<RecipeData> recipe(long id) {
                    return recipes.findById(id).map(RecipeService::data);
                }
            });
            this.ingredientCache = ic;
            this.priceCache = pc;
        }

        Optional<CalculationPrice> price(long id) {
            return priceCache.getOrDefault(id, Optional.empty());
        }

        Optional<IngredientView> ingredient(long id) {
            return ingredientCache.getOrDefault(id, Optional.empty());
        }
    }

    static Calculator.RecipeData data(Recipe r) {
        RecipeVersion v = r.current();
        return new Calculator.RecipeData(r.id, r.name, v.yieldQuantity, v.yieldUnit,
                v.components.stream().map(ComponentEntry::toInput).toList());
    }

    // ------------------------------------------------------------------ Hilfen

    private Recipe newRecipe(String rawName) {
        String name = rawName.strip();
        ensureUniqueRecipeName(name, null);
        var r = new Recipe();
        r.name = name;
        r.createdAt = clock.instant();
        recipes.save(r);
        return r;
    }

    private void addVersion(Recipe r, BigDecimal yieldQuantity, YieldUnit yieldUnit, List<RecipeInput.Component> comps) {
        validate(r, comps);
        var v = new RecipeVersion();
        v.recipe = r;
        v.number = r.versions.size() + 1;
        v.validFrom = clock.instant();
        v.yieldQuantity = yieldQuantity;
        v.yieldUnit = yieldUnit;
        comps.forEach(c -> v.components.add(new ComponentEntry(c)));
        r.versions.add(v);
        recipes.saveAndFlush(r);
    }

    private void validate(Recipe r, List<RecipeInput.Component> comps) {
        if (comps.isEmpty()) {
            throw new BusinessRuleException("Ein Rezept braucht mindestens einen Bestandteil.");
        }
        for (RecipeInput.Component c : comps) {
            if ((c.ingredientId() == null) == (c.baseRecipeId() == null)) {
                throw new BusinessRuleException("Jeder Bestandteil ist genau eine Zutat oder ein Grundrezept.");
            }
            if (c.ingredientId() != null) {
                ingredients.get(c.ingredientId());
                if (c.unit() == de.rci.recipes.ComponentUnit.PORTION) {
                    throw new BusinessRuleException("Portion ist nur für Grundrezepte möglich.");
                }
            } else {
                if (r.id != null && c.baseRecipeId().equals(r.id)) {
                    throw new BusinessRuleException("Ein Rezept kann sich nicht selbst enthalten.");
                }
                load(c.baseRecipeId());
            }
        }
        if (r.id != null && reaches(comps, r.id)) {
            throw new BusinessRuleException("Ringbezug: Ein Grundrezept enthält (indirekt) dieses Rezept.");
        }
    }

    /** true, wenn von den Grundrezepten der Bestandteile aus {@code target} erreichbar ist (Zyklusprüfung, FR-RCP-1). */
    private boolean reaches(List<RecipeInput.Component> comps, long target) {
        Deque<Long> todo = new ArrayDeque<>();
        comps.stream().map(RecipeInput.Component::baseRecipeId).filter(Objects::nonNull).forEach(todo::add);
        Set<Long> seen = new HashSet<>();
        while (!todo.isEmpty()) {
            long id = todo.pop();
            if (id == target) {
                return true;
            }
            if (seen.add(id)) {
                recipes.findById(id).ifPresent(x -> x.current().components.stream().map(e -> e.baseRecipeId)
                        .filter(Objects::nonNull).forEach(todo::add));
            }
        }
        return false;
    }

    private static boolean changed(RecipeVersion v, BigDecimal yq, YieldUnit yu, List<RecipeInput.Component> comps) {
        if (v.yieldQuantity.compareTo(yq) != 0 || v.yieldUnit != yu || v.components.size() != comps.size()) {
            return true;
        }
        for (int i = 0; i < comps.size(); i++) {
            RecipeInput.Component a = v.components.get(i).toInput();
            RecipeInput.Component b = new ComponentEntry(comps.get(i)).toInput();
            if (!Objects.equals(a.ingredientId(), b.ingredientId()) || !Objects.equals(a.baseRecipeId(), b.baseRecipeId())
                    || a.quantity().compareTo(b.quantity()) != 0 || a.unit() != b.unit()
                    || !Objects.equals(a.usablePercent() == null ? null : a.usablePercent().stripTrailingZeros(),
                            b.usablePercent() == null ? null : b.usablePercent().stripTrailingZeros())) {
                return true;
            }
        }
        return false;
    }

    private void ensureUniqueRecipeName(String name, Long ownId) {
        recipes.findByNameIgnoreCase(name).filter(o -> !o.id.equals(ownId)).ifPresent(o -> {
            throw new BusinessRuleException("Ein Rezept „" + o.name + "“ gibt es bereits.");
        });
    }

    private Recipe load(long id) {
        return recipes.findById(id).orElseThrow(() -> new NotFoundException("Rezept " + id + " nicht gefunden"));
    }

    private Dish loadDish(long id) {
        return dishes.findById(id).orElseThrow(() -> new NotFoundException("Gericht " + id + " nicht gefunden"));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> usage(long ingredientId) {
        long n = recipes.countRecipesWithIngredient(ingredientId);
        return n == 0 ? Optional.empty() : Optional.of("in " + n + " Rezepten verwendet");
    }
}
