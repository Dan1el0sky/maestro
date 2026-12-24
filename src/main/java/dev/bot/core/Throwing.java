package dev.bot.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

/** Decides what to throw away. Only ever things picked up during the order, never what you had. */
public final class Throwing {
    private Throwing() {
    }

    /** Good for pillaring and bridging, the most useful first. A stack of them is held on to. */
    private static final List<String> BUILDING = List.of("cobblestone", "cobbled_deepslate", "netherrack",
            "stone", "dirt", "andesite", "diorite", "granite", "tuff", "deepslate", "blackstone", "basalt",
            "end_stone", "sandstone", "red_sandstone", "terracotta", "calcite", "dripstone_block",
            "smooth_basalt", "mud");
    static final int KEEP_BUILDING = 64;

    /** Odds and ends from caves, swamps and meadows that smart mode has no use for. */
    public static final Set<String> JUNK = Set.of(
            // geodes and dripstone caves
            "amethyst_shard", "amethyst_block", "small_amethyst_bud", "medium_amethyst_bud",
            "large_amethyst_bud", "amethyst_cluster", "pointed_dripstone",
            // water, swamps and lush caves
            "lily_pad", "seagrass", "kelp", "vine", "glow_lichen", "moss_block", "moss_carpet",
            "pale_moss_block", "pale_moss_carpet", "hanging_roots", "rooted_dirt", "azalea",
            "flowering_azalea", "big_dripleaf", "small_dripleaf", "mangrove_roots", "muddy_mangrove_roots",
            // the Nether's undergrowth
            "crimson_roots", "warped_roots", "nether_sprouts", "twisting_vines", "weeping_vines",
            // turf and snow
            "grass_block", "podzol", "mycelium", "snow", "snow_block",
            // plants and flowers
            "short_grass", "tall_grass", "fern", "large_fern", "dead_bush", "bush", "firefly_bush", "leaf_litter", "short_dry_grass",
            "tall_dry_grass", "dandelion", "poppy", "blue_orchid", "allium", "azure_bluet", "red_tulip",
            "orange_tulip", "white_tulip", "pink_tulip", "oxeye_daisy", "cornflower", "lily_of_the_valley",
            "wildflowers", "pink_petals", "sunflower", "lilac", "rose_bush", "peony", "cactus_flower",
            // and these
            "snowball", "stick", "gravel", "coarse_dirt", "mangrove_propagule");

    /** What an order is going to use, along with what was asked for. */
    public static Set<String> needed(List<Step> steps, String ordered) {
        Set<String> needed = new HashSet<>();
        needed.add(ordered);
        for (Step step : steps) {
            if (step instanceof Step.Craft craft) {
                needed.addAll(craft.ingredients());
            } else if (step instanceof Step.Smelt smelt) {
                needed.add(smelt.input());
                needed.add(smelt.fuel());
                needed.add(smelt.furnace());
            } else if (step instanceof Step.Gather gather) {
                needed.add(gather.source().item());
            }
        }
        return needed;
    }

    /**
     * @param mode    off, smart, all or custom
     * @param list    items you named; thrown in every mode but off
     * @param yours   what was carried when the order was given
     * @param precious never thrown, whatever the mode says
     * @param isBlock whether an item places a block, which is what "all" throws
     * @return how many of each item to throw away
     */
    public static Map<String, Integer> excess(String mode, Set<String> list, Map<String, Integer> carried,
            Map<String, Integer> yours, Set<String> needed, Predicate<String> precious, Predicate<String> isBlock) {
        Map<String, Integer> excess = new LinkedHashMap<>();
        if (mode.equals("off")) {
            return excess;
        }
        // what is staying anyway counts toward the stack of building blocks
        int reserve = KEEP_BUILDING;
        for (String block : BUILDING) {
            int have = carried.getOrDefault(block, 0);
            reserve -= needed.contains(block) ? have : Math.min(have, yours.getOrDefault(block, 0));
        }
        reserve = Math.max(0, reserve);

        List<String> order = new ArrayList<>(BUILDING);
        order.retainAll(carried.keySet());
        new TreeSet<>(carried.keySet()).stream().filter(item -> !BUILDING.contains(item)).forEach(order::add);

        for (String item : order) {
            int extra = carried.get(item) - yours.getOrDefault(item, 0);
            if (extra <= 0 || needed.contains(item) || precious.test(item)) {
                continue;
            }
            boolean building = BUILDING.contains(item);
            boolean named = list.contains(item);
            boolean goes = named || switch (mode) {
                case "smart" -> building || junk(item);
                case "all" -> building || isBlock.test(item);
                default -> false;
            };
            if (!goes) {
                continue;
            }
            // something you named goes entirely
            if (building && !named) {
                int keep = Math.min(extra, reserve);
                reserve -= keep;
                extra -= keep;
            }
            if (extra > 0) {
                excess.put(item, extra);
            }
        }
        return excess;
    }

    private static boolean junk(String item) {
        return JUNK.contains(item) || item.endsWith("_leaves") || item.endsWith("_sapling")
                || item.endsWith("_seeds");
    }
}
