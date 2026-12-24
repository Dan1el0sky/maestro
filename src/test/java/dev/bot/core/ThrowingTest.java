package dev.bot.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ThrowingTest {
    private static Map<String, Integer> throwing(String mode, Set<String> list, Map<String, Integer> carried,
            Map<String, Integer> yours, Set<String> needed) {
        return Throwing.excess(mode, list, carried, yours, needed,
                item -> item.endsWith("_pickaxe"), item -> !item.endsWith("_ingot") && !item.equals("stick"));
    }

    @Test
    void smartDropsJunkAndKeepsAStackOfBuildingBlocks() {
        var carried = Map.of("dirt", 100, "cobblestone", 40, "oak_leaves", 5, "oak_sapling", 2,
                "iron_ingot", 3, "oak_planks", 9);
        assertEquals(Map.of("dirt", 76, "oak_leaves", 5, "oak_sapling", 2),
                throwing("smart", Set.of(), carried, Map.of(), Set.of()));
    }

    @Test
    void smartDropsWhatLeavesLeaveBehindButNotFoodOrSticksThePlanWants() {
        var carried = Map.of("stick", 4);
        assertEquals(Map.of("stick", 4), throwing("smart", Set.of(), carried, Map.of(), Set.of()));
        assertEquals(Map.of(), throwing("smart", Set.of(), carried, Map.of(), Set.of("stick")));
    }

    @Test
    void smartDropsCaveAndSwampOddsAndEndsButNotUsefulThings() {
        var carried = Map.of("amethyst_shard", 4, "lily_pad", 2, "calcite", 9, "poppy", 1, "flint", 3,
                "clay_ball", 4);
        assertEquals(Map.of("amethyst_shard", 4, "lily_pad", 2, "poppy", 1),
                throwing("smart", Set.of(), carried, Map.of(), Set.of()));
    }

    @Test
    void neverDropsWhatYouHadOrWhatIsNeeded() {
        var yours = Map.of("dirt", 200, "oak_sapling", 4);
        var carried = Map.of("dirt", 210, "oak_sapling", 6, "gravel", 8);
        assertEquals(Map.of("dirt", 10, "oak_sapling", 2),
                throwing("smart", Set.of(), carried, yours, Set.of("gravel")));
    }

    @Test
    void allDropsEveryOtherBlockButNoItems() {
        var carried = Map.of("andesite", 100, "oak_planks", 9, "iron_ingot", 3, "stick", 4, "stone_pickaxe", 1);
        assertEquals(Map.of("andesite", 36, "oak_planks", 9),
                throwing("all", Set.of(), carried, Map.of(), Set.of()));
    }

    @Test
    void customDropsOnlyTheListAndAllOfIt() {
        var carried = Map.of("dirt", 30, "oak_sapling", 2, "cobblestone", 300, "oak_leaves", 5);
        assertEquals(Map.of("dirt", 30, "oak_sapling", 2),
                throwing("custom", Set.of("dirt", "oak_sapling"), carried, Map.of(), Set.of()));
    }

    @Test
    void theListCountsInSmartToo() {
        assertEquals(Map.of("flint", 2),
                throwing("smart", Set.of("flint"), Map.of("flint", 2), Map.of(), Set.of()));
        assertEquals(Map.of(), throwing("off", Set.of("flint"), Map.of("flint", 2), Map.of(), Set.of()));
    }

    @Test
    void keepsWhatThePlanWillUse() {
        var recipe = new Recipe("stick", 4, 1, 2, List.of(List.of("oak_planks"), List.of("oak_planks")));
        var steps = List.<Step>of(new Step.Craft(recipe, List.of("oak_planks", "oak_planks")),
                new Step.Smelt("furnace", "iron_ingot", "raw_iron", 3, "coal", 1));
        assertEquals(Set.of("iron_pickaxe", "oak_planks", "raw_iron", "coal", "furnace"),
                Throwing.needed(steps, "iron_pickaxe"));
    }

    @Test
    void theDropdownKnowsTheCommand() {
        var items = List.of("dirt", "bedrock", "oak_sapling");
        assertEquals(List.of("add", "clear", "remove", "set"), Completion.complete("@throwlist ", items).options());
        assertEquals(List.of("all", "custom"), Completion.complete("@throwlist set ", items).options().subList(0, 2));
        assertEquals(List.of("dirt", "oak_sapling"), Completion.complete("@throwlist add ", items).options());
        assertEquals(List.of("dirt", "oak_sapling"),
                Completion.complete("@throwlist add dirt ", items).options());
        assertEquals(List.of("gravel"),
                Completion.complete("@throwlist remove ", items, List.of("gravel")).options());
    }

    @Test
    void theItemFileUsesOnlyTheFourActions() {
        assertTrue(Throwing.ACTIONS.size() > 1500);
        assertTrue(Set.of("keep", "stack", "throw", "unobtainable").containsAll(Throwing.ACTIONS.values()));
    }
}
