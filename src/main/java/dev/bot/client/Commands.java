package dev.bot.client;

import dev.bot.core.Unobtainable;
import dev.bot.core.Command;
import dev.bot.core.Settings;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** What each @ command does. */
public final class Commands {
    private Commands() {
    }

    public static void run(Command command) {
        Engine engine = BotClient.ENGINE;
        switch (command.name()) {
            case "help" -> {
                Chat.say("@get <item> [amount] - get an item");
                Chat.say("@goto <x> <y> <z> - walk somewhere");
                Chat.say("@status - show the current order");
                Chat.say("@settings - see or change options");
                Chat.say("@throwlist - choose what gets thrown away");
                Chat.say("@stop - drop the current order");
            }
            case "status" -> Chat.say(engine.status());
            case "stop" -> {
                Chat.say(engine.busy() ? "Stopped." : "Nothing to stop.");
                engine.stop();
            }
            case "settings" -> settings(command);
            case "throwlist" -> throwList(command);
            case "yes", "no" -> {
                if (engine.asking()) {
                    engine.answer(command.name().equals("yes"));
                } else {
                    Chat.say("Nothing was asked.");
                }
            }
            case "get" -> get(command, engine);
            case "goto" -> walk(command, engine);
            default -> Chat.say("Unknown command @" + command.name() + ". Try @help.");
        }
    }

    private static void settings(Command command) {
        var settings = BotClient.SETTINGS;
        List<String> args = command.args();
        if (args.isEmpty()) {
            Settings.OPTIONS.forEach((name, values) -> Chat.say(
                    name + " = " + settings.get(name) + "  (" + String.join(", ", values) + ")"));
            return;
        }
        String name = args.get(0);
        if (!Settings.OPTIONS.containsKey(name)) {
            Chat.say("There is no setting called " + name + ". Try @settings.");
            return;
        }
        if (args.size() == 1) {
            Chat.say(name + " = " + settings.get(name));
            return;
        }
        try {
            if (args.size() == 2 && settings.set(name, args.get(1))) {
                Chat.say(name + " is now " + args.get(1) + ".");
                return;
            }
        } catch (IOException e) {
            Chat.say("Changed, but it could not be saved: " + e.getMessage());
            return;
        }
        Chat.say(name + " can be: " + String.join(", ", Settings.OPTIONS.get(name)));
    }

    private static void throwList(Command command) {
        var settings = BotClient.SETTINGS;
        List<String> args = command.args();
        if (args.isEmpty()) {
            Set<String> list = settings.throwList();
            Chat.say("Throwing: " + settings.get("throw") + "  (smart, all, custom, off)");
            Chat.say("Your list: " + (list.isEmpty() ? "empty" : String.join(", ", list)));
            return;
        }
        String action = args.get(0);
        try {
            if (action.equals("set") && args.size() == 2 && settings.set("throw", args.get(1))) {
                Chat.say("Throwing is now " + args.get(1) + ".");
                return;
            }
            if (action.equals("clear") && args.size() == 1) {
                settings.setThrowList(Set.of());
                Chat.say("Your list is now empty.");
                return;
            }
            if ((action.equals("add") || action.equals("remove")) && args.size() > 1) {
                Set<String> list = settings.throwList();
                for (String typed : args.subList(1, args.size())) {
                    String item = typed.replaceFirst("^minecraft:", "");
                    if (action.equals("add") && !Items.exists(item)) {
                        Chat.say("There is no item called " + item + ".");
                    } else if (action.equals("add")) {
                        list.add(item);
                    } else if (!list.remove(item)) {
                        Chat.say(item + " is not on your list.");
                    }
                }
                settings.setThrowList(list);
                Chat.say("Your list: " + (list.isEmpty() ? "empty" : String.join(", ", list)));
                if (settings.get("throw").equals("off")) {
                    Chat.say("Nothing is thrown while this is off.");
                }
                return;
            }
        } catch (IOException e) {
            Chat.say("Changed, but it could not be saved: " + e.getMessage());
            return;
        }
        Chat.say("Like this: @throwlist set smart  or  @throwlist add dirt oak_sapling");
    }

    private static boolean refuseIfBusy(Engine engine) {
        if (engine.busy()) {
            Chat.say("Busy with " + engine.status().split(":")[0] + ". Run @stop first.");
            return true;
        }
        return false;
    }

    private static void get(Command command, Engine engine) {
        if (refuseIfBusy(engine)) {
            return;
        }
        if (command.args().isEmpty() || command.args().size() > 2) {
            Chat.say("Like this: @get wooden_pickaxe  or  @get oak_log 5");
            return;
        }
        String item = command.args().get(0).replaceFirst("^minecraft:", "");
        if (!Items.exists(item)) {
            Chat.say("There is no item called " + item + ".");
            return;
        }
        int amount = 1;
        if (command.args().size() == 2) {
            try {
                amount = Integer.parseInt(command.args().get(1));
            } catch (NumberFormatException e) {
                amount = 0;
            }
        }
        if (amount < 1 || amount > 2304) {
            Chat.say("The amount has to be a number from 1 to 2304.");
            return;
        }
        if (Unobtainable.is(item)) {
            Chat.say("That can't be obtained in survival.");
            return;
        }
        var client = Minecraft.getInstance();
        if (client.getSingleplayerServer() == null) {
            Chat.say("@get only works in your own single-player worlds for now.");
            return;
        }
        int have = Items.count(client.player, item);
        if (have >= amount) {
            Chat.say("You already have " + have + " " + item + ".");
            return;
        }
        engine.get(item, amount, GameRecipes.load(client.getSingleplayerServer()));
    }

    private static void walk(Command command, Engine engine) {
        if (refuseIfBusy(engine)) {
            return;
        }
        try {
            if (command.args().size() == 3) {
                engine.walk(new BlockPos(
                        Integer.parseInt(command.args().get(0)),
                        Integer.parseInt(command.args().get(1)),
                        Integer.parseInt(command.args().get(2))));
                return;
            }
        } catch (NumberFormatException e) {
            // falls through to the hint
        }
        Chat.say("Like this: @goto 100 64 -200");
    }
}
