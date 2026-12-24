package dev.bot.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

class PlannerTest {
    static final List<String> NONE = List.of();
    static final List<String> PLANKS = List.of("oak_planks", "birch_planks");
    static final List<String> STONES = List.of("cobblestone", "cobbled_deepslate");
    static final List<String> STICK = List.of("stick");
    static final List<String> IRON = List.of("iron_ingot");
    static final List<String> DIAMOND = List.of("diamond");

    static List<Recipe> recipes() {
        return List.of(
                new Recipe("oak_planks", 4, 1, 1, List.of(List.of("oak_log"))),
                new Recipe("birch_planks", 4, 1, 1, List.of(List.of("birch_log"))),
                new Recipe("stick", 4, 1, 2, List.of(PLANKS, PLANKS)),
                new Recipe("crafting_table", 1, 2, 2, List.of(PLANKS, PLANKS, PLANKS, PLANKS)),
                new Recipe("wooden_pickaxe", 1, 3, 3, List.of(PLANKS, PLANKS, PLANKS, NONE, STICK, NONE, NONE, STICK, NONE)),
                new Recipe("stone_pickaxe", 1, 3, 3, List.of(STONES, STONES, STONES, NONE, STICK, NONE, NONE, STICK, NONE)),
                // a loop that must not trap the planner
                new Recipe("iron_ingot", 9, 1, 1, List.of(List.of("iron_block"))),
                new Recipe("iron_block", 1, 3, 3, java.util.Collections.nCopies(9, List.of("iron_ingot"))),
                new Recipe("furnace", 1, 3, 3, List.of(STONES, STONES, STONES, STONES, NONE, STONES, STONES, STONES, STONES)),
                new Recipe("iron_pickaxe", 1, 3, 3, List.of(IRON, IRON, IRON, NONE, STICK, NONE, NONE, STICK, NONE)),
                new Recipe("diamond_pickaxe", 1, 3, 3, List.of(DIAMOND, DIAMOND, DIAMOND, NONE, STICK, NONE, NONE, STICK, NONE)));
    }

    static List<SmeltRecipe> smelts() {
        return List.of(new SmeltRecipe("iron_ingot", List.of("raw_iron"), "blast_furnace"),
                new SmeltRecipe("cooked_cod", List.of("cod"), "smoker"));
    }

    static WorldView world(String nearbyWood, boolean table, String... alsoNearby) {
        return new WorldView() {

            @Override
            public OptionalDouble distanceTo(List<String> blocks) {
                boolean there = blocks.contains(nearbyWood) || blocks.contains("stone")
                        || List.of(alsoNearby).stream().anyMatch(blocks::contains);
                return there ? OptionalDouble.of(5) : OptionalDouble.empty();
            }

            @Override
            public boolean stationNearby(String item) {
                return table && item.equals("crafting_table") || List.of(alsoNearby).contains(item);
            }
        };
    }

    final Planner planner = new Planner(recipes(), smelts(), Gathering.defaults());

    static List<String> describe(List<Step> steps) {
        return steps.stream().map(Step::describe).toList();
    }

    /** Plays a plan back and checks that no step uses something it does not have. */
    static Map<String, Integer> run(List<Step> steps, Map<String, Integer> start) {
        Map<String, Integer> inventory = new HashMap<>(start);
        for (Step step : steps) {
            if (step instanceof Step.Gather gather) {
                inventory.merge(gather.source().item(), gather.amount(), Integer::sum);
            } else if (step instanceof Step.Smelt smelt) {
                assertTrue(inventory.merge(smelt.input(), -smelt.count(), Integer::sum) >= 0, describe(steps).toString());
                assertTrue(inventory.merge(smelt.fuel(), -smelt.fuelCount(), Integer::sum) >= 0, describe(steps).toString());
                inventory.merge(smelt.output(), smelt.count(), Integer::sum);
            } else if (step instanceof Step.Craft craft) {
                for (String ingredient : craft.ingredients()) {
                    if (!ingredient.isEmpty()) {
                        int left = inventory.merge(ingredient, -1, Integer::sum);
                        assertTrue(left >= 0, "ran out of " + ingredient + " in " + describe(steps));
                    }
                }
                inventory.merge(craft.recipe().output(), craft.recipe().outputCount(), Integer::sum);
            }
        }
        return inventory;
    }

    @Test
    void woodenPickaxeFromNothing() {
        List<Step> steps = planner.plan("wooden_pickaxe", 1, Map.of(), world("oak_log", false));
        assertEquals("gather 1 oak_log", steps.get(0).describe());
        assertTrue(describe(steps).contains("craft crafting_table"));
        assertEquals(1, run(steps, Map.of()).get("wooden_pickaxe"));
    }

    @Test
    void aFewSpareIngotsDoNotMakeAnIronPickaxeLookCheap() {
        Map<String, Integer> start = Map.of("iron_ingot", 1, "oak_planks", 16, "stick", 8);
        List<Step> steps = planner.plan("stone_pickaxe", 1, start, world("oak_log", false));
        assertTrue(describe(steps).contains("craft wooden_pickaxe"), describe(steps).toString());
        assertEquals(1, run(steps, start).get("stone_pickaxe"));
    }

    @Test
    void usesTheWoodThatIsActuallyThere() {
        List<Step> steps = planner.plan("crafting_table", 1, Map.of(), world("birch_log", false));
        assertEquals(List.of("gather 1 birch_log", "craft birch_planks", "craft crafting_table"), describe(steps));
    }

    @Test
    void stonePickaxeNeedsAWoodenOneFirst() {
        List<String> steps = describe(planner.plan("stone_pickaxe", 1, Map.of(), world("oak_log", false)));
        assertTrue(steps.indexOf("craft wooden_pickaxe") < steps.indexOf("gather 3 cobblestone"), steps.toString());
        assertEquals("craft stone_pickaxe", steps.get(steps.size() - 1));
    }

    @Test
    void skipsWhatItAlreadyHas() {
        Map<String, Integer> inventory = Map.of("stick", 2, "cobblestone", 3, "crafting_table", 1);
        List<Step> steps = planner.plan("stone_pickaxe", 1, inventory, world("oak_log", false));
        assertEquals(List.of("craft stone_pickaxe"), describe(steps));
    }

    @Test
    void usesATableThatIsAlreadyPlaced() {
        List<Step> steps = planner.plan("wooden_pickaxe", 1, Map.of(), world("oak_log", true));
        assertTrue(!describe(steps).contains("craft crafting_table"));
        run(steps, Map.of());
    }

    @Test
    void mixesPlankTypes() {
        Map<String, Integer> inventory = Map.of("oak_planks", 2, "birch_planks", 2);
        List<Step> steps = planner.plan("crafting_table", 1, inventory, world("oak_log", false));
        assertEquals(List.of("craft crafting_table"), describe(steps));
        run(steps, inventory);
    }

    @Test
    void manyAtOnceNeverRunsShort() {
        for (int count = 1; count <= 70; count++) {
            Map<String, Integer> end = run(planner.plan("stick", count, Map.of(), world("oak_log", false)), Map.of());
            assertTrue(end.get("stick") >= count);
        }
    }

    @Test
    void nothingToDoWhenAlreadyOwned() {
        assertTrue(planner.plan("stick", 4, Map.of("stick", 4), world("oak_log", false)).isEmpty());
    }

    @Test
    void saysSoWhenItCannot() {
        assertThrows(PlanException.class, () -> planner.plan("elytra", 1, Map.of(), world("oak_log", false)));
    }

    @Test
    void diamondPickaxeFromNothing() {
        List<Step> steps = planner.plan("diamond_pickaxe", 1, Map.of(), world("oak_log", false));
        List<String> said = describe(steps);
        assertEquals(1, run(steps, Map.of()).get("diamond_pickaxe"));
        assertTrue(said.indexOf("craft furnace") < said.indexOf("smelt 3 raw_iron"), said.toString());
        assertTrue(said.indexOf("craft iron_pickaxe") < said.indexOf("gather 3 diamond"), said.toString());
    }

    @Test
    void burnsCoalItAlreadyHas() {
        Map<String, Integer> inventory = Map.of("raw_iron", 8, "coal", 1, "furnace", 1);
        List<Step> steps = planner.plan("iron_ingot", 8, inventory, world("oak_log", false));
        assertEquals(List.of("smelt 8 raw_iron"), describe(steps));
        assertEquals("coal", ((Step.Smelt) steps.get(0)).fuel());
        run(steps, inventory);
    }

    @Test
    void bigSmeltsAreSplitIntoLoads() {
        for (int count : new int[] {1, 2, 9, 64, 65, 130}) {
            Map<String, Integer> end = run(planner.plan("iron_ingot", count, Map.of(), world("oak_log", false)), Map.of());
            assertTrue(end.get("iron_ingot") >= count);
        }
    }

    @Test
    void minesCoalWhenItIsCloseByRatherThanBurningWood() {
        Map<String, Integer> inventory = Map.of("raw_iron", 3, "furnace", 1, "oak_planks", 8, "wooden_pickaxe", 1);
        List<Step> steps = planner.plan("iron_ingot", 3, inventory, world("oak_log", false, "coal_ore"));
        assertEquals(List.of("gather 1 coal", "smelt 3 raw_iron"), describe(steps));
        assertEquals(List.of("smelt 3 raw_iron"),
                describe(planner.plan("iron_ingot", 3, inventory, world("oak_log", false))));
    }

    @Test
    void usesABlastFurnaceOrSmokerOnlyForWhatTheyCanMake() {
        Map<String, Integer> inventory = Map.of("raw_iron", 1, "cod", 1, "coal", 2, "blast_furnace", 1, "furnace", 1);
        assertEquals(List.of("smelt 1 raw_iron in blast_furnace"),
                describe(planner.plan("iron_ingot", 1, inventory, world("oak_log", false))));
        assertEquals(List.of("smelt 1 cod"),
                describe(planner.plan("cooked_cod", 1, inventory, world("oak_log", false))));
        assertEquals(List.of("smelt 1 cod in smoker"),
                describe(planner.plan("cooked_cod", 1, inventory, world("oak_log", false, "smoker"))));
    }

    @Test
    void completion() {
        List<String> items = new ArrayList<>(List.of("diamond", "diamond_pickaxe", "stick", "black_diamond_thing"));
        assertEquals(List.of("get", "goto"), Completion.complete("@g", items).options());
        assertEquals(List.of("diamond", "diamond_pickaxe", "black_diamond_thing"),
                Completion.complete("@get dia", items).options());
        assertEquals(5, Completion.complete("@get dia", items).start());
        assertTrue(Completion.complete("@get diamond ", items).options().isEmpty());
    }

    @Test
    void dropdownLeavesOutWhatSurvivalCannotGive() {
        var items = List.of("ender_chest", "ender_pearl", "enderman_spawn_egg", "bedrock", "infested_stone");
        assertEquals(List.of("ender_chest", "ender_pearl"), Completion.complete("@get ", items).options());
    }
}
