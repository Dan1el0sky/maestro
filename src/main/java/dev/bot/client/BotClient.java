package dev.bot.client;

import java.util.Locale;
import baritone.api.BaritoneAPI;
import dev.bot.core.Brand;
import dev.bot.core.Command;
import dev.bot.core.Settings;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Where the mod starts. */
public class BotClient implements ClientModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("bot");
    public static final Settings SETTINGS = new Settings(
            FabricLoader.getInstance().getConfigDir().resolve(Brand.ID).resolve("settings.properties"));
    public static final Engine ENGINE = new Engine();

    @Override
    public void onInitializeClient() {
        // returning false keeps the line out of the game chat
        ClientSendMessageEvents.ALLOW_CHAT.register(line -> {
            String reply = line.trim().toLowerCase(Locale.ROOT);
            boolean answer = ENGINE.asking() && (reply.equals("yes") || reply.equals("no"));
            if (!answer && !line.startsWith(Command.PREFIX)) {
                return true;
            }
            try {
                if (answer) {
                    ENGINE.answer(reply.equals("yes"));
                } else {
                    Commands.run(Command.parse(line));
                }
            } catch (RuntimeException e) {
                // never take the game down with us
                LOG.error("{} broke", line, e);
                Chat.say("Something broke (details in the log).");
            }
            return false;
        });
        ClientTickEvents.END_CLIENT_TICK.register(ENGINE::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(ENGINE::forget));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            // lets Baritone pull tools and building blocks out of the inventory
            BaritoneAPI.getSettings().allowInventory.value = true;
            // Baritone never turns the camera; @settings camera decides whether the mod does
            BaritoneAPI.getSettings().freeLook.value = true;
            BaritoneAPI.getSettings().smoothLook.value = false;
        });
        quietBaritone();
    }

    /** While an order is running, Baritone's messages go to the log instead of the chat. */
    private static void quietBaritone() {
        var logger = BaritoneAPI.getSettings().logger;
        var toChat = logger.value;
        logger.value = message -> {
            if (ENGINE.busy()) {
                LOG.info("Baritone: {}", message.getString());
            } else {
                toChat.accept(message);
            }
        };
    }
}
