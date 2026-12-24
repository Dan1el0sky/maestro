package dev.bot.core;

import java.util.List;
import java.util.OptionalDouble;

/** What the planner is allowed to know about the surroundings. */
public interface WorldView {
    /** Distance to the closest of these blocks that the game has loaded, if any. */
    OptionalDouble distanceTo(List<String> blocks);

    /** Is a crafting table, furnace and so on already placed close enough to walk to? */
    boolean stationNearby(String item);
}
