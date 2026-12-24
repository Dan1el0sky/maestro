package dev.bot.core;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** When an item is made of a wood that is not around, finds the same item in one that is. */
public final class Woods {
    private Woods() {
    }

    /**
     * @param item    what was asked for, such as acacia_door
     * @param missing the trunk the plan needs, such as acacia_log
     * @param usable  whether an item exists and can be got
     * @return the same item in the nearest wood in sight; empty if the item is not named after the
     *         missing wood, that wood is in sight after all, or no other one will do
     */
    public static Optional<String> instead(String item, String missing, WorldView world, Predicate<String> usable) {
        String stripped = item.startsWith("stripped_") ? "stripped_" : "";
        String start = stripped + wood(missing) + "_";
        if (!item.startsWith(start) || world.distanceTo(List.of(missing)).isPresent()) {
            return Optional.empty();
        }
        String kind = item.substring(start.length());
        return Gathering.TRUNKS.stream()
                .filter(trunk -> world.distanceTo(List.of(trunk)).isPresent())
                .sorted(Comparator.comparingDouble(trunk -> world.distanceTo(List.of(trunk)).getAsDouble()))
                .map(trunk -> stripped + wood(trunk) + "_" + kind(kind, trunk))
                .filter(usable)
                .findFirst();
    }

    private static String wood(String trunk) {
        return trunk.substring(0, trunk.lastIndexOf('_'));
    }

    /** The Nether's woods have stems and hyphae where the others have logs and wood. */
    private static String kind(String kind, String trunk) {
        boolean nether = trunk.endsWith("_stem");
        return switch (kind) {
            case "log", "stem" -> nether ? "stem" : "log";
            case "wood", "hyphae" -> nether ? "hyphae" : "wood";
            default -> kind;
        };
    }
}
