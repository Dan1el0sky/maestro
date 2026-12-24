package dev.bot.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Works out what the dropdown should offer for a half-typed @ line. */
public final class Completion {
    private Completion() {
    }

    /** start is where in the line the chosen option goes. */
    public record Result(int start, List<String> options) {
    }

    public static Result complete(String beforeCursor, Collection<String> items) {
        return complete(beforeCursor, items, List.of());
    }

    /** @param thrown what is on the @throwlist, which is what can be removed from it */
    public static Result complete(String beforeCursor, Collection<String> items, Collection<String> thrown) {
        int lastSpace = beforeCursor.lastIndexOf(' ');
        if (lastSpace < 0) {
            String typed = beforeCursor.substring(Command.PREFIX.length()).toLowerCase();
            // commands only match from the start, as the game's own do
            return new Result(Command.PREFIX.length(),
                    Command.NAMES.stream().filter(name -> name.startsWith(typed)).toList());
        }
        Command command = Command.parse(beforeCursor.substring(0, lastSpace));
        String typed = beforeCursor.substring(lastSpace + 1).toLowerCase();
        boolean firstArgument = command.args().isEmpty();
        if (command.name().equals("get") && firstArgument) {
            return new Result(lastSpace + 1,
                    match(items.stream().filter(item -> !Unobtainable.is(item)).toList(), typed));
        }
        if (command.name().equals("throwlist")) {
            List<String> options;
            if (firstArgument) {
                options = match(List.of("add", "clear", "remove", "set"), typed);
            } else if (command.args().get(0).equals("set")) {
                options = command.args().size() == 1 ? match(Settings.OPTIONS.get("throw"), typed) : List.of();
            } else if (command.args().get(0).equals("add")) {
                options = match(items.stream().filter(item -> !Unobtainable.is(item)).toList(), typed);
            } else {
                options = command.args().get(0).equals("remove") ? match(thrown, typed) : List.of();
            }
            return new Result(lastSpace + 1, options);
        }
        if (command.name().equals("settings") && firstArgument) {
            return new Result(lastSpace + 1, match(Settings.OPTIONS.keySet(), typed));
        }
        if (command.name().equals("settings") && command.args().size() == 1) {
            List<String> values = Settings.OPTIONS.getOrDefault(command.args().get(0), List.of());
            return new Result(lastSpace + 1, match(values, typed));
        }
        return new Result(lastSpace + 1, List.of());
    }

    /** Names that start with the typed text come first, then names that only contain it. */
    private static List<String> match(Collection<String> all, String typed) {
        List<String> starts = new ArrayList<>();
        List<String> contains = new ArrayList<>();
        for (String name : all) {
            if (name.startsWith(typed)) {
                starts.add(name);
            } else if (name.contains(typed)) {
                contains.add(name);
            }
        }
        starts.sort(null);
        contains.sort(null);
        starts.addAll(contains);
        return starts;
    }
}
