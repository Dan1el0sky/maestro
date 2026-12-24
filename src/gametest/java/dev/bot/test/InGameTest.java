package dev.bot.test;

import dev.bot.client.BotClient;
import dev.bot.client.GameRecipes;
import dev.bot.client.Items;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Plays the real game: types commands into chat and checks what happens. */
public class InGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("bot-test");

    @Override
    public void runTest(ClientGameTestContext context) {
        // open where it is out of the way on the screen it is watched on
        context.runOnClient(client -> GLFW.glfwSetWindowPos(client.getWindow().handle(), 41, 508));
        // keep the test quiet: it runs while the computer is being used for other things
        context.runOnClient(client -> client.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0));
        // -Ponly=drop: a one-off to watch, getting down from a height with a water bucket
        if ("drop".equals(System.getProperty("bot.test"))) {
            DropTest.run(context);
            return;
        }
        // -Ponly=full: a one-off to watch, asking for wood with no room for anything
        if ("full".equals(System.getProperty("bot.test"))) {
            FullTest.run(context);
            return;
        }
        // -Ponly=show is a real route to watch
        if ("show".equals(System.getProperty("bot.test"))) {
            ShowTest.run(context);
            return;
        }
        // -Ponly=quick runs the short checks
        if ("quick".equals(System.getProperty("bot.test"))) {
            StationRulesTest.run(context);
            SearchTest.run(context);
            ToolTest.run(context);
            ThrowTest.run(context);
            return;
        }
        // -Ponly=throw runs just @throwlist
        if ("throw".equals(System.getProperty("bot.test"))) {
            ThrowTest.run(context);
            return;
        }
        // -Ponly=offer runs just the question about another wood
        if ("offer".equals(System.getProperty("bot.test"))) {
            OfferTest.run(context);
            return;
        }
        // -Ponly=camera runs just the camera setting
        if ("camera".equals(System.getProperty("bot.test"))) {
            CameraTest.run(context);
            return;
        }
        // -Ponly=tools runs just the digging checks
        if ("tools".equals(System.getProperty("bot.test"))) {
            ToolTest.run(context);
            return;
        }
        // -Ponly=stations runs just the table and furnace rules
        if ("stations".equals(System.getProperty("bot.test"))) {
            StationRulesTest.run(context);
            return;
        }
        // -Ponly=play skips them and runs the two play-throughs
        if (!"play".equals(System.getProperty("bot.test"))) {
            CameraTest.run(context);
            StationRulesTest.run(context);
            SearchTest.run(context);
            ToolTest.run(context);
            ThrowTest.run(context);
            OfferTest.run(context);
        }
        flatWorld(context);
        naturalWorld(context);
    }

    /** Ordinary terrain, where trees have leaves and the ground is uneven. */
    private void naturalWorld(ClientGameTestContext context) {
        try (TestSingleplayerContext game = context.worldBuilder()
                .setUseConsistentSettings(false)
                .adjustSettings(settings -> settings.setSeed("maestro"))
                .create()) {
            game.getClientWorld().waitForChunksRender();
            game.getServer().runCommand("difficulty peaceful");
            game.getServer().runCommand("gamemode survival @p");
            game.getServer().runCommand("clear @p");
            context.waitTicks(60);

            type(context, "@get stone_pickaxe");
            context.waitTicks(60);
            type(context, "@stop");
            context.waitTicks(20);
            var stopped = context.computeOnClient(client -> client.player.position());
            context.waitTicks(40);
            var later = context.computeOnClient(client -> client.player.position());
            if (context.computeOnClient(client -> BotClient.ENGINE.busy()) || stopped.distanceTo(later) > 0.5) {
                throw new AssertionError("@stop did not stop: " + stopped + " then " + later);
            }

            type(context, "@get diamond_pickaxe");
            waitUntilIdle(context, 20 * 900);
            context.takeScreenshot("natural-world");
            expect(context, "diamond_pickaxe", 1);
            expectKept(context, "crafting_table");
            expectKept(context, "furnace");
        }
    }

    private void flatWorld(ClientGameTestContext context) {
        try (TestSingleplayerContext game = context.worldBuilder().create()) {
            game.getClientWorld().waitForChunksRender();
            var server = game.getServer();
            server.runCommand("difficulty peaceful");
            server.runCommand("gamemode survival @p");
            server.runCommand("clear @p");
            // a flat test world: put a few trees and some stone near the player
            server.runCommand("execute at @p run fill ~6 ~ ~2 ~6 ~3 ~2 oak_log");
            server.runCommand("execute at @p run fill ~7 ~ ~-3 ~7 ~3 ~-3 oak_log");
            server.runCommand("execute at @p run fill ~-9 ~ ~-2 ~-6 ~1 ~2 stone");
            server.runCommand("execute at @p run fill ~10 ~ ~6 ~10 ~4 ~6 oak_log");
            server.runCommand("execute at @p run fill ~11 ~ ~-6 ~11 ~4 ~-6 oak_log");
            // two ordinary ores and one deepslate ore of each: three are needed, so both kinds must count
            server.runCommand("execute at @p run fill ~3 ~ ~9 ~4 ~ ~9 iron_ore");
            server.runCommand("execute at @p run setblock ~5 ~ ~9 deepslate_iron_ore");
            server.runCommand("execute at @p run fill ~3 ~ ~-9 ~4 ~ ~-9 diamond_ore");
            server.runCommand("execute at @p run setblock ~5 ~ ~-9 deepslate_diamond_ore");
            server.runCommand("execute at @p run fill ~-3 ~ ~9 ~-2 ~ ~9 coal_ore");
            context.waitTicks(20);

            // no recipe may melt down gear for nuggets
            boolean melts = context.computeOnClient(client -> GameRecipes.load(client.getSingleplayerServer())
                    .smelting().stream().anyMatch(recipe -> recipe.output().endsWith("_nugget")));
            if (melts) {
                throw new AssertionError("a smelting recipe would melt down gear");
            }

            screenshotOfDropdown(context, "@", "dropdown-commands");
            screenshotOfDropdown(context, "@get wooden_", "dropdown-items");

            type(context, "@get stone_pickaxe");
            context.waitTicks(5);
            type(context, "@get dirt");
            context.takeScreenshot("busy");
            waitUntilIdle(context, 20 * 240);
            context.takeScreenshot("after-get");
            expect(context, "stone_pickaxe", 1);

            // by default it takes its table along when it is done
            expect(context, "crafting_table", 1);

            // carrying a blast furnace, it should use that for the iron and not make a furnace
            server.runCommand("give @p blast_furnace");
            context.waitTicks(10);
            type(context, "@get diamond_pickaxe");
            waitUntilIdle(context, 20 * 300);
            context.takeScreenshot("flat-diamonds");
            expect(context, "diamond_pickaxe", 1);
            expectKept(context, "crafting_table");
            expectKept(context, "blast_furnace");

            // ingots should arrive one by one, not all at the end
            server.runCommand("give @p raw_iron 3");
            context.waitTicks(10);
            type(context, "@get iron_ingot 3");
            context.waitFor(client -> Items.count(client.player, "iron_ingot") == 1 && BotClient.ENGINE.busy(), 20 * 60);
            waitUntilIdle(context, 20 * 60);
            expect(context, "iron_ingot", 3);

            // tools get sorted to the front: sword, axe, pickaxe, shovel, hoe
            for (String tool : new String[] {"wooden_hoe", "stone_shovel", "wooden_axe", "stone_sword"}) {
                server.runCommand("give @p " + tool);
            }
            context.waitTicks(10);
            type(context, "@get stick 8");
            waitUntilIdle(context, 20 * 120);
            expect(context, "stick", 8);
            expectHotbar(context, "stone_sword", "wooden_axe", "diamond_pickaxe", "stone_shovel", "wooden_hoe");
            expectNoSpares(context);

            var start = context.computeOnClient(client -> client.player.blockPosition());
            type(context, "@goto " + (start.getX() + 12) + " " + start.getY() + " " + (start.getZ() + 9));
            waitUntilIdle(context, 20 * 60);
            var end = context.computeOnClient(client -> client.player.blockPosition());
            if (!end.equals(start.offset(12, 0, 9))) {
                throw new AssertionError("@goto ended at " + end + " starting from " + start);
            }
        }
    }

    static void type(ClientGameTestContext context, String line) {
        context.setScreen(() -> new ChatScreen("", false));
        context.getInput().typeChars(line);
        context.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
        context.waitTick();
    }

    private static void screenshotOfDropdown(ClientGameTestContext context, String typed, String name) {
        context.setScreen(() -> new ChatScreen("", false));
        context.getInput().typeChars(typed);
        context.waitTicks(3);
        context.takeScreenshot(name);
        context.setScreen(() -> null);
        context.waitTick();
    }

    static void waitUntilIdle(ClientGameTestContext context, int timeout) {
        for (int tick = 0; tick < timeout; tick += 5) {
            if (!context.computeOnClient(client -> BotClient.ENGINE.busy())) {
                return;
            }
            if (tick % 100 == 0) {
                LOG.info("tick {}: {}", tick, context.computeOnClient(client -> BotClient.ENGINE.status()
                        + " at " + client.player.blockPosition().toShortString() + " " + Items.inventory(client.player)));
            }
            context.waitTicks(5);
        }
        context.takeScreenshot("timed-out");
        throw new AssertionError("still busy after " + timeout + " ticks");
    }

    private static void expectHotbar(ClientGameTestContext context, String... items) {
        for (int i = 0; i < items.length; i++) {
            int slot = i;
            String found = context.computeOnClient(client -> Items.name(client.player.getInventory().getItem(slot)));
            if (!found.equals(items[i])) {
                throw new AssertionError("hotbar slot " + (i + 1) + " should hold " + items[i] + " but holds " + found);
            }
        }
    }

    /** Only the first five slots may hold tools: older pickaxes belong in the inventory. */
    private static void expectNoSpares(ClientGameTestContext context) {
        for (int i = 5; i < 9; i++) {
            int slot = i;
            String found = context.computeOnClient(client -> Items.name(client.player.getInventory().getItem(slot)));
            if (found.matches(".*_(sword|axe|pickaxe|shovel|hoe)")) {
                throw new AssertionError("spare " + found + " left in hotbar slot " + (i + 1));
            }
        }
    }

    private static void expectNotCarried(ClientGameTestContext context, String item) {
        var inventory = context.computeOnClient(client -> Items.inventory(client.player));
        if (inventory.containsKey(item)) {
            throw new AssertionError("should have left the " + item + " standing, but carrying " + inventory);
        }
    }

    /** A table or furnace counts as kept if it is carried or still standing close by. */
    private static void expectKept(ClientGameTestContext context, String item) {
        boolean kept = context.computeOnClient(client -> {
            var block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(item));
            var me = client.player.blockPosition();
            return Items.count(client.player, item) > 0
                    || BlockPos.betweenClosedStream(me.offset(-48, -80, -48), me.offset(48, 80, 48))
                            .anyMatch(pos -> client.level.getBlockState(pos).is(block));
        });
        if (!kept) {
            throw new AssertionError("lost the " + item);
        }
    }

    private static void expect(ClientGameTestContext context, String item, int atLeast) {
        var inventory = context.computeOnClient(client -> Items.inventory(client.player));
        LOG.info("inventory: {}", inventory);
        if (inventory.getOrDefault(item, 0) < atLeast) {
            throw new AssertionError("expected " + atLeast + " " + item + " but carrying " + inventory);
        }
    }
}
