package dev.bot.test;

import static dev.bot.test.InGameTest.type;
import static dev.bot.test.InGameTest.waitUntilIdle;

import baritone.api.BaritoneAPI;
import baritone.api.pathing.goals.GoalComposite;
import dev.bot.client.BotClient;
import dev.bot.client.Items;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** A pickaxe must not wear out on dirt. Part of ./gradlew runProductionGameTest -Ponly=quick */
final class ToolTest {
    private static final Logger LOG = LoggerFactory.getLogger("bot-test");

    static void run(ClientGameTestContext context) {
        try (TestSingleplayerContext game = context.worldBuilder().create()) {
            game.getClientWorld().waitForChunksRender();
            var server = game.getServer();
            server.runCommand("difficulty peaceful");
            server.runCommand("gamemode survival @p");
            server.runCommand("clear @p");
            server.runCommand("give @p stone_pickaxe");
            server.runCommand("give @p crafting_table");
            context.waitTicks(20);

            // no shovel: by hand
            // more than the 12 it keeps in mind at once
            type(context, "@get dirt 20");
            // every target Baritone keeps is drawn as a box and weighed on each route
            int targets = 0;
            // nothing changes what would be the right thing to hold, so it should not keep swapping
            int swaps = 0;
            int held = context.computeOnClient(client -> client.player.getInventory().getSelectedSlot());
            for (int i = 0; i < 20 * 60 && context.computeOnClient(client -> BotClient.ENGINE.busy()); i++) {
                int now = context.computeOnClient(client -> client.player.getInventory().getSelectedSlot());
                swaps += now == held ? 0 : 1;
                held = now;
                targets = Math.max(targets, context.computeOnClient(client ->
                        BaritoneAPI.getProvider().getPrimaryBaritone().getPathingBehavior().getGoal()
                                instanceof GoalComposite goal ? goal.goals().length : 0));
                context.waitTick();
            }
            waitUntilIdle(context, 20 * 90);
            if (targets > 24) {
                throw new AssertionError("Baritone is juggling " + targets + " targets for dirt");
            }
            LOG.info("tool ok: {} targets at most while digging dirt", targets);
            if (swaps > 2) {
                throw new AssertionError("changed what it was holding " + swaps + " times while digging dirt");
            }
            LOG.info("tool ok: held the same thing while digging ({} changes)", swaps);
            if (context.computeOnClient(client -> Items.count(client.player, "dirt")) < 20) {
                throw new AssertionError("stopped before getting all 20 dirt");
            }
            expectWear(context, "stone_pickaxe", false);
            LOG.info("tool ok: dirt by hand, the pickaxe is not used");

            server.runCommand("give @p stone_shovel");
            context.waitTicks(10);
            type(context, "@get dirt 25");
            waitUntilIdle(context, 20 * 90);
            expectWear(context, "stone_pickaxe", false);
            expectWear(context, "stone_shovel", true);
            LOG.info("tool ok: dirt with the shovel once there is one");

            server.runCommand("execute at @p run fill ~3 ~ ~3 ~5 ~ ~3 stone");
            context.waitTicks(10);
            type(context, "@get cobblestone 3");
            waitUntilIdle(context, 20 * 90);
            expectWear(context, "stone_pickaxe", true);
            LOG.info("tool ok: stone with the pickaxe");
        }
    }

    private static void expectWear(ClientGameTestContext context, String tool, boolean worn) {
        int wear = context.computeOnClient(client -> {
            var inventory = client.player.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                if (Items.name(inventory.getItem(slot)).equals(tool)) {
                    return inventory.getItem(slot).getDamageValue();
                }
            }
            throw new AssertionError("no " + tool);
        });
        if (wear > 0 != worn) {
            throw new AssertionError(tool + " has wear " + wear + " but should " + (worn ? "" : "not ") + "have been used");
        }
    }
}
