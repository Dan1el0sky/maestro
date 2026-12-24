package dev.bot.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** What the bot knows about getting things out of the world. */
public final class Gathering {
    private Gathering() {
    }

    /** Pickaxe mining levels. Gold mines like wood, copper mines like stone. */
    public static final Map<String, Integer> PICKAXES = Map.of(
            "wooden_pickaxe", 1,
            "golden_pickaxe", 1,
            "stone_pickaxe", 2,
            "copper_pickaxe", 2,
            "iron_pickaxe", 3,
            "diamond_pickaxe", 4,
            "netherite_pickaxe", 5);

    static final List<String> TRUNKS = List.of(
            "oak_log", "spruce_log", "birch_log", "jungle_log", "acacia_log", "dark_oak_log",
            "mangrove_log", "cherry_log", "pale_oak_log", "crimson_stem", "warped_stem");

    public static boolean isTrunk(String item) {
        return TRUNKS.contains(item);
    }

    public static List<GatherSource> defaults() {
        List<GatherSource> sources = new ArrayList<>();
        for (String wood : TRUNKS) {
            sources.add(new GatherSource(wood, List.of(wood), 0));
        }
        sources.add(new GatherSource("dirt", List.of("dirt", "grass_block"), 0));
        sources.add(new GatherSource("sand", List.of("sand"), 0));
        sources.add(new GatherSource("red_sand", List.of("red_sand"), 0));
        sources.add(new GatherSource("gravel", List.of("gravel"), 0));

        sources.add(new GatherSource("cobblestone", List.of("stone", "cobblestone"), 1));
        sources.add(new GatherSource("cobbled_deepslate", List.of("deepslate", "cobbled_deepslate"), 1));
        sources.add(new GatherSource("netherrack", List.of("netherrack"), 1));
        sources.add(new GatherSource("coal", List.of("coal_ore", "deepslate_coal_ore"), 1));

        sources.add(new GatherSource("raw_iron", List.of("iron_ore", "deepslate_iron_ore"), 2));
        sources.add(new GatherSource("raw_copper", List.of("copper_ore", "deepslate_copper_ore"), 2));
        sources.add(new GatherSource("lapis_lazuli", List.of("lapis_ore", "deepslate_lapis_ore"), 2));

        sources.add(new GatherSource("raw_gold", List.of("gold_ore", "deepslate_gold_ore"), 3));
        sources.add(new GatherSource("diamond", List.of("diamond_ore", "deepslate_diamond_ore"), 3));
        sources.add(new GatherSource("redstone", List.of("redstone_ore", "deepslate_redstone_ore"), 3));
        sources.add(new GatherSource("emerald", List.of("emerald_ore", "deepslate_emerald_ore"), 3));

        sources.add(new GatherSource("obsidian", List.of("obsidian"), 4));
        return sources;
    }
}
