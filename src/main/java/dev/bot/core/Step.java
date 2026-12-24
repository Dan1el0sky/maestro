package dev.bot.core;

import java.util.List;

/** One small thing to do. A plan is a list of these, in order. */
public sealed interface Step {
    String describe();

    /** Break blocks until {@code amount} more of the item has been collected. */
    record Gather(GatherSource source, int amount) implements Step {
        @Override
        public String describe() {
            return "gather " + amount + " " + source.item();
        }
    }

    /** Craft a recipe once. ingredients has one entry per recipe square, "" for empty. */
    record Craft(Recipe recipe, List<String> ingredients) implements Step {
        @Override
        public String describe() {
            return "craft " + recipe.output();
        }
    }

    /** Smelt {@code count} of the input in one furnace load. */
    record Smelt(String furnace, String output, String input, int count, String fuel, int fuelCount) implements Step {
        @Override
        public String describe() {
            return "smelt " + count + " " + input + (furnace.equals("furnace") ? "" : " in " + furnace);
        }
    }
}
