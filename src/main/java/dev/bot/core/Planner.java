package dev.bot.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns "I want N of this item" into an ordered list of steps.
 *
 * <p>First every item gets a rough price (how much work one of it takes). Then the plan is built
 * backwards from the goal: use what is in the inventory, and get the rest the cheapest way.
 * The bot only does the first step and then plans again, so deaths or lost items fix themselves.
 */
public final class Planner {
    private static final double NOT_IN_SIGHT = 200;
    /** Coal this close is worth mining rather than burning wood. */
    private static final double COAL_WORTH_FETCHING = 48;
    private static final int MAX_STEPS = 2000;
    /** Using something already in the inventory is nearly free. */
    private static final double OWNED = 0.1;

    /** How many items one piece of fuel smelts. Nether wood does not burn, so it is not listed. */
    private static final Map<String, Double> FUELS = fuels();

    private final Map<String, List<Recipe>> recipes = new HashMap<>();
    private final List<SmeltRecipe> smelts;
    private final Map<String, GatherSource> gathers = new LinkedHashMap<>();

    private static Map<String, Double> fuels() {
        Map<String, Double> fuels = new LinkedHashMap<>();
        fuels.put("coal", 8.0);
        fuels.put("charcoal", 8.0);
        for (String wood : List.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove",
                "cherry", "pale_oak")) {
            fuels.put(wood + "_planks", 1.5);
            fuels.put(wood + "_log", 1.5);
        }
        return fuels;
    }

    public Planner(List<Recipe> allRecipes, List<SmeltRecipe> allSmelts, List<GatherSource> allGathers) {
        smelts = allSmelts.stream()
                .sorted(Comparator.comparing((SmeltRecipe r) -> r.output() + r.inputs()))
                .toList();
        for (Recipe recipe : allRecipes) {
            recipes.computeIfAbsent(recipe.output(), k -> new ArrayList<>()).add(recipe);
        }
        // a fixed order, so planning twice gives the same answer
        for (List<Recipe> list : recipes.values()) {
            list.sort(Comparator.comparing((Recipe r) -> r.slots().toString()));
        }
        for (GatherSource source : allGathers) {
            gathers.put(source.item(), source);
        }
    }

    public List<Step> plan(String item, int count, Map<String, Integer> inventory, WorldView world) {
        if (inventory.getOrDefault(item, 0) >= count) {
            return List.of();
        }
        Run run = new Run(inventory, world);
        run.require(item, count);
        return run.steps;
    }

    /** The cheapest known way to make one of an item. With neither recipe, it is gathered. */
    private record Way(double price, Recipe recipe, SmeltRecipe smelt) {
    }

    private final class Run {
        final Map<String, Integer> have;
        final List<Step> steps = new ArrayList<>();
        final Map<String, Way> ways = new HashMap<>();
        final Set<String> busy = new HashSet<>();
        final WorldView world;
        /** Stations that are standing somewhere usable by the time a step needs them. */
        final Set<String> placed = new HashSet<>();

        Run(Map<String, Integer> inventory, WorldView world) {
            have = new HashMap<>(inventory);
            this.world = world;
            if (world.stationNearby("crafting_table")) {
                placed.add("crafting_table");
            }
            price(world);
        }

        private void price(WorldView world) {
            for (GatherSource source : gathers.values()) {
                double distance = world.distanceTo(source.blocks()).orElse(NOT_IN_SIGHT);
                double toolExtra = source.pickaxeTier() * 10;
                ways.put(source.item(), new Way(10 + distance / 4 + toolExtra, null, null));
            }
            // keep improving until nothing gets cheaper
            boolean changed = true;
            for (int round = 0; changed && round < 40; round++) {
                changed = false;
                for (List<Recipe> list : recipes.values()) {
                    for (Recipe recipe : list) {
                        double price = priceOf(recipe);
                        Way old = ways.get(recipe.output());
                        if (price < Double.MAX_VALUE && (old == null || price < old.price() - 1e-9)) {
                            ways.put(recipe.output(), new Way(price, recipe, null));
                            changed = true;
                        }
                    }
                }
                for (SmeltRecipe smelt : smelts) {
                    // smelting costs a little fuel and time on top of the input
                    double price = priceOfAny(smelt.inputs());
                    Way old = ways.get(smelt.output());
                    if (price < Double.MAX_VALUE && (old == null || price + 4 < old.price() - 1e-9)) {
                        ways.put(smelt.output(), new Way(price + 4, null, smelt));
                        changed = true;
                    }
                }
            }
        }

        private double priceOf(Recipe recipe) {
            // squares that accept the same items are priced together, to count what is really carried
            Map<List<String>, Integer> groups = new LinkedHashMap<>();
            for (List<String> options : recipe.slots()) {
                if (!options.isEmpty()) {
                    groups.merge(options, 1, Integer::sum);
                }
            }
            double total = 0;
            for (Map.Entry<List<String>, Integer> group : groups.entrySet()) {
                int owned = Math.min(group.getValue(),
                        group.getKey().stream().mapToInt(o -> have.getOrDefault(o, 0)).sum());
                int missing = group.getValue() - owned;
                total += owned * OWNED;
                if (missing > 0) {
                    double best = bestPrice(group.getKey());
                    if (best == Double.MAX_VALUE) {
                        return Double.MAX_VALUE;
                    }
                    total += missing * best;
                }
            }
            return total / recipe.outputCount() + 1;
        }

        /** The price of getting one more of whichever of these is easiest to get. */
        private double bestPrice(List<String> options) {
            double best = Double.MAX_VALUE;
            for (String option : options) {
                Way way = ways.get(option);
                if (way != null) {
                    best = Math.min(best, way.price());
                }
            }
            return best;
        }

        /** The price of one of these, which is next to nothing if one is already carried. */
        private double priceOfAny(List<String> options) {
            return options.stream().anyMatch(o -> have.getOrDefault(o, 0) > 0) ? OWNED : bestPrice(options);
        }

        /** Adds steps until at least count of the item would be in the inventory. */
        void require(String item, int count) {
            int missing = count - have.getOrDefault(item, 0);
            if (missing <= 0) {
                return;
            }
            Way way = ways.get(item);
            if (way == null) {
                throw new PlanException("There is no known way to get " + item + " yet.");
            }
            if (!busy.add(item) || steps.size() > MAX_STEPS) {
                throw new PlanException("Working out " + item + " went round in circles.");
            }
            if (way.smelt() != null) {
                while (have.getOrDefault(item, 0) < count) {
                    smeltOnce(way.smelt(), Math.min(64, count - have.getOrDefault(item, 0)));
                }
            } else if (way.recipe() == null) {
                GatherSource source = gathers.get(item);
                requirePickaxe(source.pickaxeTier());
                steps.add(new Step.Gather(source, missing));
                have.merge(item, missing, Integer::sum);
            } else {
                while (have.getOrDefault(item, 0) < count) {
                    craftOnce(way.recipe());
                }
            }
            busy.remove(item);
        }

        private void requirePickaxe(int tier) {
            if (tier == 0) {
                return;
            }
            boolean owned = Gathering.PICKAXES.entrySet().stream()
                    .anyMatch(e -> e.getValue() >= tier && have.getOrDefault(e.getKey(), 0) > 0);
            if (owned) {
                return;
            }
            String cheapest = Gathering.PICKAXES.entrySet().stream()
                    .filter(e -> e.getValue() >= tier && ways.containsKey(e.getKey()))
                    .map(Map.Entry::getKey)
                    .min(Comparator.<String>comparingDouble(k -> ways.get(k).price()).thenComparing(k -> k))
                    .orElseThrow(() -> new PlanException("A better pickaxe is needed, with no known way to make one yet."));
            require(cheapest, 1);
        }

        /** One furnace load of up to {@code wanted} items. */
        private void smeltOnce(SmeltRecipe recipe, int wanted) {
            if (steps.size() > MAX_STEPS) {
                throw new PlanException("That is too many to plan at once. Ask for fewer.");
            }
            // a blast furnace or smoker is twice as fast, but only used if there already is one
            String faster = recipe.faster();
            boolean useFaster = !faster.isEmpty()
                    && (world.stationNearby(faster) || have.getOrDefault(faster, 0) > 0);
            String furnace = useFaster ? faster : "furnace";
            if (world.stationNearby(furnace)) {
                placed.add(furnace);
            }
            placeIfNeeded(furnace);
            int count = wanted;
            String input = recipe.inputs().stream()
                    .filter(o -> have.getOrDefault(o, 0) > 0)
                    .findFirst()
                    .orElse(null);
            if (input != null) {
                count = Math.min(wanted, have.get(input));
            } else {
                input = recipe.inputs().stream()
                        .filter(o -> ways.containsKey(o) && !busy.contains(o))
                        .min(Comparator.comparingDouble(o -> ways.get(o).price()))
                        .orElseThrow(() -> new PlanException(
                                "There is no known way to get " + recipe.inputs().get(0) + " yet."));
                require(input, count);
            }
            // set the input aside first, so that it cannot also be burned as fuel
            have.merge(input, -count, Integer::sum);

            String fuel = chooseFuel(count);
            int fuelCount = fuelNeeded(fuel, count);
            require(fuel, fuelCount);
            have.merge(fuel, -fuelCount, Integer::sum);

            steps.add(new Step.Smelt(furnace, recipe.output(), input, count, fuel, fuelCount));
            have.merge(recipe.output(), count, Integer::sum);
        }

        private void placeIfNeeded(String station) {
            if (!placed.contains(station)) {
                require(station, 1);
                have.merge(station, -1, Integer::sum);
                placed.add(station);
            }
        }

        private int fuelNeeded(String fuel, int items) {
            return (int) Math.ceil(items / FUELS.get(fuel));
        }

        /** Carried coal, then coal that is close by, then wood: whichever is there first. */
        private String chooseFuel(int items) {
            for (String fuel : List.of("coal", "charcoal")) {
                if (have.getOrDefault(fuel, 0) >= fuelNeeded(fuel, items)) {
                    return fuel;
                }
            }
            GatherSource coal = gathers.get("coal");
            if (coal != null && world.distanceTo(coal.blocks()).orElse(NOT_IN_SIGHT) <= COAL_WORTH_FETCHING) {
                return "coal";
            }
            for (String fuel : FUELS.keySet()) {
                if (have.getOrDefault(fuel, 0) >= fuelNeeded(fuel, items)) {
                    return fuel;
                }
            }
            return FUELS.keySet().stream()
                    // charcoal needs a furnace and fuel of its own, so never go and make it for this
                    .filter(f -> !f.equals("charcoal") && ways.containsKey(f) && !busy.contains(f))
                    .min(Comparator.comparingDouble(f -> fuelNeeded(f, items) * ways.get(f).price()))
                    .orElseThrow(() -> new PlanException("There is no known way to get fuel."));
        }

        private void craftOnce(Recipe recipe) {
            if (steps.size() > MAX_STEPS) {
                throw new PlanException("That is too many to plan at once. Ask for fewer.");
            }
            if (recipe.needsTable()) {
                placeIfNeeded("crafting_table");
            }
            // squares that accept the same items are filled together
            Map<List<String>, List<Integer>> groups = new LinkedHashMap<>();
            for (int i = 0; i < recipe.slots().size(); i++) {
                if (!recipe.slots().get(i).isEmpty()) {
                    groups.computeIfAbsent(recipe.slots().get(i), k -> new ArrayList<>()).add(i);
                }
            }
            String[] chosen = new String[recipe.slots().size()];
            java.util.Arrays.fill(chosen, "");
            for (Map.Entry<List<String>, List<Integer>> group : groups.entrySet()) {
                fill(group.getKey(), group.getValue(), chosen);
            }
            steps.add(new Step.Craft(recipe, List.of(chosen)));
            have.merge(recipe.output(), recipe.outputCount(), Integer::sum);
        }

        /** Picks an item for each square and takes it out of the pretend inventory. */
        private void fill(List<String> options, List<Integer> squares, String[] chosen) {
            int next = 0;
            for (String option : options) {
                while (next < squares.size() && have.getOrDefault(option, 0) > 0) {
                    chosen[squares.get(next++)] = option;
                    have.merge(option, -1, Integer::sum);
                }
            }
            if (next == squares.size()) {
                return;
            }
            String cheapest = options.stream()
                    .filter(o -> ways.containsKey(o) && !busy.contains(o))
                    .min(Comparator.comparingDouble(o -> ways.get(o).price()))
                    .orElseThrow(() -> new PlanException("There is no known way to get " + options.get(0) + " yet."));
            require(cheapest, squares.size() - next);
            while (next < squares.size()) {
                chosen[squares.get(next++)] = cheapest;
                have.merge(cheapest, -1, Integer::sum);
            }
        }
    }
}
