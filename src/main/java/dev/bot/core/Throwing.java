package dev.bot.core;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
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

    /**
     * What smart mode does with each item is in items.json: "keep", "stack" (a plain building
     * block), "throw" or "unobtainable". To change an item, edit its line there.
     */
    public static final Map<String, String> ACTIONS = load();

    /** The building blocks worth holding on to first. One stack of them, all together, is kept. */
    private static final List<String> BEST = List.of("cobblestone", "cobbled_deepslate", "netherrack",
            "stone", "dirt", "andesite", "diorite", "granite", "tuff", "deepslate", "blackstone", "basalt",
            "end_stone");
    private static final List<String> BUILDING = building();
    static final int KEEP_BUILDING = 64;

    private static Map<String, String> load() {
        try (var in = Throwing.class.getResourceAsStream("/dev/bot/items.json")) {
            Map<String, String> actions = new LinkedHashMap<>();
            var json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            json.getAsJsonObject().entrySet().forEach(entry ->
                    actions.put(entry.getKey(), entry.getValue().getAsJsonObject().get("action").getAsString()));
            return Collections.unmodifiableMap(actions);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<String> building() {
        List<String> building = new ArrayList<>(BEST);
        building.removeIf(item -> !"stack".equals(ACTIONS.get(item)));
        ACTIONS.forEach((item, action) -> {
            if (action.equals("stack") && !building.contains(item)) {
                building.add(item);
            }
        });
        return List.copyOf(building);
    }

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
        return "throw".equals(ACTIONS.get(item));
    }
}
