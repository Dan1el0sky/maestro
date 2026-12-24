package dev.bot.core;

import java.util.List;

/**
 * One crafting recipe, using real item names without the "minecraft:" part.
 * slots are read left to right, top to bottom; an empty list is an empty square.
 * Each non-empty square lists every item that is allowed there.
 */
public record Recipe(String output, int outputCount, int width, int height, List<List<String>> slots) {
    public boolean needsTable() {
        return width > 2 || height > 2;
    }
}
