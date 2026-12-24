package dev.bot.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class HotbarTest {
    static List<String> arranged(String... carried) {
        return Hotbar.layout(List.of(carried)).stream().map(slot -> carried[slot]).toList();
    }

    @Test
    void swordAxePickaxeShovelHoe() {
        assertEquals(List.of("stone_sword", "iron_axe", "stone_pickaxe", "wooden_shovel", "wooden_hoe"),
                arranged("wooden_hoe", "", "stone_pickaxe", "dirt", "iron_axe", "wooden_shovel", "stone_sword"));
    }

    @Test
    void missingKindsLeaveNoGap() {
        assertEquals(List.of("stone_axe", "wooden_pickaxe"), arranged("wooden_pickaxe", "stick", "stone_axe"));
        assertEquals(List.of(), arranged("dirt", ""));
    }

    @Test
    void spareToolsAreOnesThatAreNotTheBest() {
        List<String> carried = List.of("iron_pickaxe", "cobblestone", "wooden_pickaxe", "stone_axe", "dirt",
                "stick", "oak_planks", "stone_pickaxe", "bread", "wooden_hoe");
        // slot 9 is outside the hotbar, so it is not reported
        assertEquals(List.of(2, 7), Hotbar.spares(carried));
    }

    @Test
    void takesTheBestOfEachKind() {
        assertEquals(List.of("diamond_pickaxe"),
                arranged("golden_pickaxe", "stone_pickaxe", "diamond_pickaxe", "wooden_pickaxe"));
        assertEquals(List.of("stone_axe"), arranged("golden_axe", "stone_axe"));
    }
}
