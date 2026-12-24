package dev.bot.test;

import dev.bot.client.BotClient;
import dev.bot.client.Items;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Asked for something in a wood that is not there, it offers another. Only spruce grows here. */
final class OfferTest {
    private static final Logger LOG = LoggerFactory.getLogger("bot-test");

    private OfferTest() {
    }

    static void run(ClientGameTestContext context) {
        offers(context);
        otherWoodComesIntoView(context);
        searchesOnTheSurface(context);
    }

    /** With no trees at all it walks about, and takes whichever wood turns up. */
    private static void otherWoodComesIntoView(ClientGameTestContext context) {
        try (TestSingleplayerContext game = context.worldBuilder().create()) {
            game.getClientWorld().waitForChunksRender();
            var server = game.getServer();
            server.runCommand("difficulty peaceful");
            server.runCommand("gamemode survival @p");
            server.runCommand("clear @p");
            context.waitTicks(20);
            InGameTest.type(context, "@get wooden_pickaxe");
            context.waitTicks(20 * 10);
            server.runCommand("execute at @p run fill ~20 ~ ~ ~20 ~4 ~ birch_log");
            server.runCommand("execute at @p run fill ~20 ~ ~2 ~20 ~4 ~2 birch_log");
            InGameTest.waitUntilIdle(context, 20 * 90);
            check(context.computeOnClient(client -> Items.count(client.player, "wooden_pickaxe")) == 1,
                    "it should have used the birch that turned up");
            LOG.info("offer ok: takes the wood that turns up while searching");
        }
    }

    /** Looking for a tree that is not there must not mean digging down to diamond height. */
    private static void searchesOnTheSurface(ClientGameTestContext context) {
        try (TestSingleplayerContext game = context.worldBuilder()
                .setUseConsistentSettings(false)
                .adjustSettings(settings -> settings.setSeed("maestro"))
                .create()) {
            game.getClientWorld().waitForChunksRender();
            var server = game.getServer();
            server.runCommand("difficulty peaceful");
            server.runCommand("gamemode survival @p");
            server.runCommand("clear @p");
            context.waitTicks(60);
            var start = context.computeOnClient(client -> client.player.position());
            InGameTest.type(context, "@get acacia_log");
            context.waitTicks(40);
            if (context.computeOnClient(client -> BotClient.ENGINE.asking())) {
                InGameTest.type(context, "no");
            }
            int deepest = 0;
            for (int second = 0; second < 60; second++) {
                context.waitTicks(20);
                deepest = Math.max(deepest, context.computeOnClient(client -> {
                    var pos = client.player.blockPosition();
                    return client.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ())
                            - pos.getY();
                }));
            }
            double away = context.computeOnClient(client -> client.player.position()).distanceTo(start);
            LOG.info("offer: after a minute of searching {} blocks away, at most {} below ground",
                    Math.round(away), deepest);
            check(deepest <= 6, "it dug " + deepest + " below the surface looking for a tree");
            check(away > 20, "it should have walked off to look");
            InGameTest.type(context, "@stop");
            context.waitTicks(20);
            LOG.info("offer ok: searches for trees on the surface");
        }
    }

    private static void offers(ClientGameTestContext context) {
        try (TestSingleplayerContext game = context.worldBuilder().create()) {
            game.getClientWorld().waitForChunksRender();
            var server = game.getServer();
            server.runCommand("difficulty peaceful");
            server.runCommand("gamemode survival @p");
            server.runCommand("clear @p");
            server.runCommand("execute at @p run fill ~5 ~ ~ ~5 ~4 ~ spruce_log");
            server.runCommand("execute at @p run fill ~5 ~ ~2 ~5 ~4 ~2 spruce_log");
            context.waitTicks(20);

            InGameTest.type(context, "@get acacia_boat");
            waitForQuestion(context);
            InGameTest.type(context, "no");
            context.waitTicks(40);
            check(context.computeOnClient(client -> BotClient.ENGINE.busy() && !BotClient.ENGINE.asking()),
                    "after no, it should carry on looking and not ask again");
            InGameTest.type(context, "@stop");
            context.waitTicks(20);
            LOG.info("offer ok: no carries on searching");

            server.runCommand("clear @p");
            context.waitTicks(10);
            // no reply at all: it holds still 15 seconds, then searches, and a late yes still counts
            InGameTest.type(context, "@get acacia_door");
            waitForQuestion(context);
            var start = context.computeOnClient(client -> client.player.position());
            context.waitTicks(20 * 13);
            check(context.computeOnClient(client -> client.player.position()).distanceTo(start) < 0.5,
                    "it should hold still while it waits for a reply");
            context.waitTicks(20 * 2);
            // the wood for a table is right there, so it may not need a step: look for wood in hand
            boolean carriedOn = false;
            for (int second = 0; second < 20 && !carriedOn; second++) {
                context.waitTicks(20);
                String now = context.computeOnClient(client -> BotClient.ENGINE.status() + " at "
                        + client.player.blockPosition().toShortString() + " " + Items.inventory(client.player));
                LOG.info("offer: {}", now);
                carriedOn = now.contains("spruce_log=") || now.contains("spruce_planks=") || now.contains("crafting_table=");
            }
            check(carriedOn, "with no reply it should have carried on");
            check(context.computeOnClient(client -> BotClient.ENGINE.asking()), "a late reply should still count");
            LOG.info("offer ok: waits 15 seconds, then searches");
            InGameTest.type(context, "yes");
            InGameTest.waitUntilIdle(context, 20 * 180);
            int doors = context.computeOnClient(client -> Items.count(client.player, "spruce_door"));
            check(doors > 0, "after yes, it should have got a spruce door");
            LOG.info("offer ok: yes gets the spruce one instead");

            // after a minute the question has lapsed
            server.runCommand("clear @p");
            context.waitTicks(10);
            InGameTest.type(context, "@get acacia_boat");
            waitForQuestion(context);
            context.waitTicks(20 * 62);
            check(context.computeOnClient(client -> BotClient.ENGINE.busy() && !BotClient.ENGINE.asking()),
                    "after a minute a yes should no longer count");
            InGameTest.type(context, "@stop");
            context.waitTicks(20);
            LOG.info("offer ok: the question lapses after a minute");
        }
    }

    private static void waitForQuestion(ClientGameTestContext context) {
        context.waitFor(client -> BotClient.ENGINE.asking(), 200);
    }

    private static void check(boolean ok, String otherwise) {
        if (!ok) {
            throw new AssertionError(otherwise);
        }
    }
}
