package dev.bot.core;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** A chat line that starts with @, split into its parts. */
public record Command(String name, List<String> args) {
    public static final String PREFIX = "@";
    public static final List<String> NAMES = List.of("get", "goto", "help", "settings", "status", "stop", "throwlist");

    public static Command parse(String line) {
        String[] parts = line.substring(PREFIX.length()).trim().toLowerCase(Locale.ROOT).split("\\s+");
        return new Command(parts[0], List.of(Arrays.copyOfRange(parts, 1, parts.length)));
    }
}
