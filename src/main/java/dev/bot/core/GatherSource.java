package dev.bot.core;

import java.util.List;

/** An item you get by breaking blocks. pickaxeTier 0 means no pickaxe is needed. */
public record GatherSource(String item, List<String> blocks, int pickaxeTier) {
}
