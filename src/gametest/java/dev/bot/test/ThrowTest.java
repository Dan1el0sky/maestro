package dev.bot.test;

import dev.bot.client.BotClient;
import dev.bot.client.Items;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** @throwlist: things handed over during an order stand in for things picked up on the way. */
final class ThrowTest {
    private static final Logger LOG = LoggerFactory.getLogger("bot-test");

    private final ClientGameTestContext context;
    private final TestSingleplayerContext game;

    private ThrowTest(ClientGameTestContext context, TestSingleplayerContext game) {
        this.context = context;
        this.game = game;
    }

    static void run(ClientGameTestContext context) {
        try (TestSingleplayerContext game = context.worldBuilder().create()) {
            game.getClientWorld().waitForChunksRender();
            new ThrowTest(context, game).cases();
        }
    }

    private void cases() {
        command("difficulty peaceful");
        command("gamemode survival @p");
        command("clear @p");
        context.waitTicks(20);

        command("give @p dirt 10");
        context.waitTicks(10);
        type("@throwlist set custom");
        type("@throwlist add dirt oak_sapling");
        order(() -> {
            // gone within half a second, long before the order is over
            carried("dirt", 10);
            carried("oak_sapling", 0);
        }, "dirt 20", "oak_sapling 5", "diamond 3");
        carried("dirt", 10);
        carried("oak_sapling", 0);
        carried("diamond", 3);
        // and what was thrown stays thrown
        context.waitTicks(100);
        carried("dirt", 10);
        passed("custom throws what is listed, keeping what you had");

        command("clear @p");
        type("@throwlist clear");
        type("@throwlist set smart");
        order("dirt 100", "oak_leaves 5", "cobblestone 40", "iron_ingot 3");
        carried("cobblestone", 40);
        carried("dirt", 24);
        carried("oak_leaves", 0);
        carried("iron_ingot", 3);
        passed("smart keeps a stack of building blocks and drops the junk");

        command("clear @p");
        type("@throwlist set all");
        order("andesite 100", "oak_planks 12", "iron_ingot 3");
        carried("andesite", 64);
        carried("oak_planks", 0);
        carried("iron_ingot", 3);
        passed("all drops blocks and keeps items");

        command("clear @p");
        type("@throwlist set off");
        order("dirt 100", "oak_leaves 5");
        // it may have built with a block or two on the way, but it throws none
        int dirt = context.computeOnClient(client -> Items.count(client.player, "dirt"));
        if (dirt < 90) {
            throw new AssertionError("it was off, yet only " + dirt + " of 100 dirt are left");
        }
        carried("oak_leaves", 5);
        passed("off throws nothing");

        // on the way somewhere too, and still not what you had
        command("clear @p");
        type("@throwlist set smart");
        command("give @p stick 2");
        context.waitTicks(10);
        var there = context.computeOnClient(client -> client.player.blockPosition()).offset(0, 0, 30);
        type("@goto " + there.getX() + " " + there.getY() + " " + there.getZ());
        context.waitTicks(20);
        command("give @p stick 4");
        command("give @p oak_sapling 2");
        context.waitTicks(10);
        carried("stick", 2);
        carried("oak_sapling", 0);
        InGameTest.waitUntilIdle(context, 20 * 90);
        // nothing is thrown once it has stopped
        command("give @p oak_sapling 3");
        context.waitTicks(20);
        carried("oak_sapling", 3);
        passed("goto throws too, and nothing is thrown when idle");
    }

    private void order(String... handed) {
        order(() -> {
        }, handed);
    }

    /** Fetches five logs from a good way off, and is handed these things on the way. */
    private void order(Runnable straightAfter, String... handed) {
        context.waitTicks(10);
        // low enough to reach from the ground, so that no dirt is spent climbing to it
        command("execute at @p run fill ~25 ~ ~ ~25 ~1 ~4 oak_log");
        context.waitTicks(20);
        type("@get oak_log 5");
        context.waitTicks(30);
        if (!context.computeOnClient(client -> BotClient.ENGINE.busy())) {
            throw new AssertionError("the order was over before anything could be handed over");
        }
        for (String what : handed) {
            command("give @p " + what);
        }
        context.waitTicks(10);
        straightAfter.run();
        InGameTest.waitUntilIdle(context, 20 * 90);
        context.waitTicks(20);
        carried("oak_log", 5);
    }

    private void type(String line) {
        InGameTest.type(context, line);
        context.waitTicks(5);
    }

    private void command(String command) {
        game.getServer().runCommand(command);
    }

    private void carried(String item, int count) {
        int have = context.computeOnClient(client -> Items.count(client.player, item));
        if (have != count) {
            context.takeScreenshot("throw-failed");
            throw new AssertionError("expected to carry " + count + " " + item + " but carrying " + have);
        }
    }

    private void passed(String what) {
        LOG.info("throw ok: {}", what);
    }
}
