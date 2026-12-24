package dev.bot.core;

import java.util.List;

/**
 * One furnace recipe: any one of the inputs turns into one output.
 * faster is "blast_furnace" or "smoker" if one of those can also make it, otherwise "".
 */
public record SmeltRecipe(String output, List<String> inputs, String faster) {
}
