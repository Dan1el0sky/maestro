package dev.bot.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Where tools belong while the bot is working: sword, axe, pickaxe, shovel, hoe, from the first
 * slot, using the best of each. A kind that is not carried leaves no gap. Other tools are kept
 * out of the hotbar.
 */
public final class Hotbar {
    private static final List<String> KINDS = List.of("_sword", "_axe", "_pickaxe", "_shovel", "_hoe");
    /** Worst to best. Gold is quick but breaks fast and mines like wood. */
    private static final List<String> MATERIALS =
            List.of("wooden", "golden", "stone", "copper", "iron", "diamond", "netherite");

    private Hotbar() {
    }

    /**
     * @param carried item names by inventory slot, "" for an empty slot
     * @return the inventory slots whose items belong in hotbar slots 0, 1, 2 and so on
     */
    public static List<Integer> layout(List<String> carried) {
        List<Integer> wanted = new ArrayList<>();
        for (String kind : KINDS) {
            int best = -1;
            for (int slot = 0; slot < carried.size(); slot++) {
                if (carried.get(slot).endsWith(kind) && (best < 0 || rank(carried.get(slot)) > rank(carried.get(best)))) {
                    best = slot;
                }
            }
            if (best >= 0) {
                wanted.add(best);
            }
        }
        return wanted;
    }

    /**
     * @param carried as above, already arranged
     * @return the hotbar slots holding a tool that is not the best of its kind, to be put away
     */
    public static List<Integer> spares(List<String> carried) {
        List<Integer> best = layout(carried);
        List<Integer> spares = new ArrayList<>();
        for (int slot = 0; slot < 9 && slot < carried.size(); slot++) {
            String item = carried.get(slot);
            if (!best.contains(slot) && KINDS.stream().anyMatch(item::endsWith)) {
                spares.add(slot);
            }
        }
        return spares;
    }

    private static int rank(String item) {
        return MATERIALS.indexOf(item.substring(0, item.indexOf('_')));
    }
}
