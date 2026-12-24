package dev.bot.test;

import dev.bot.client.BotClient;
import dev.bot.client.Items;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Something to watch: every slot holds dirt and it is asked for wood, with a tree right there.
 * It only reports. ./gradlew runProductionGameTest -Ponly=full
 */
final class FullTest {
    private static final Logger LOG = LoggerFactory.getLogger("bot-test");

    private FullTest() {
    }

    static void run(ClientGameTestContext context) {
        try (TestSingleplayerContext game = context.worldBuilder().create()) {
            game.getClientWorld().waitForChunksRender();
            var server = game.getServer();
            server.runCommand("difficulty peaceful");
            server.runCommand("gamemode survival @p");
            server.runCommand("clear @p");
            context.waitTicks(20);
            server.runCommand("execute at @p run fill ~5 ~ ~ ~5 ~3 ~ oak_log");
            // all 36 slots, then the other hand
            server.runCommand("give @p dirt 2304");
            server.runCommand("item replace entity @p weapon.offhand with dirt 64");
            // time to see where it starts
            context.waitTicks(100);
            var start = context.computeOnClient(client -> client.player.position());

            InGameTest.type(context, "@get oak_log 3");
            int ticks = 0;
            while (ticks++ < 20 * 60 && context.computeOnClient(client -> BotClient.ENGINE.busy())) {
                context.waitTick();
            }
            // time to read what it said
            context.waitTicks(100);

            LOG.info("full test: finished {} after {} seconds, moved {} blocks, carrying {} dirt and {} oak_log",
                    !context.computeOnClient(client -> BotClient.ENGINE.busy()), ticks / 20,
                    Math.round(context.computeOnClient(client -> client.player.position()).distanceTo(start)),
                    context.computeOnClient(client -> Items.count(client.player, "dirt")),
                    context.computeOnClient(client -> Items.count(client.player, "oak_log")));
            context.takeScreenshot("full-inventory");
            context.waitTicks(100);
        }
    }
}
