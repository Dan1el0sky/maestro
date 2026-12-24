package dev.bot.test;

import static dev.bot.test.InGameTest.type;
import static dev.bot.test.InGameTest.waitUntilIdle;

import dev.bot.client.Items;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Something to watch: a real world, nothing in the inventory, and an order that means going out and
 * finding things. Run it with ./gradlew runProductionGameTest -Ponly=show
 */
final class ShowTest {
    private static final Logger LOG = LoggerFactory.getLogger("bot-test");

    static void run(ClientGameTestContext context) {
        try (TestSingleplayerContext game = context.worldBuilder()
                .setUseConsistentSettings(false)
                .adjustSettings(settings -> settings.setSeed("maestro"))
                .create()) {
            game.getClientWorld().waitForChunksRender();
            game.getServer().runCommand("difficulty peaceful");
            game.getServer().runCommand("gamemode survival @p");
            game.getServer().runCommand("clear @p");
            context.waitTicks(100);
            type(context, "@get iron_ingot 3");
            waitUntilIdle(context, 20 * 600);
            int ingots = context.computeOnClient(client -> Items.count(client.player, "iron_ingot"));
            if (ingots < 3) {
                throw new AssertionError("only got " + ingots + " iron ingots");
            }
            LOG.info("show ok: found, mined and smelted the iron");
            context.waitTicks(60);
        }
    }
}
