package dev.bot.test;

import static dev.bot.test.InGameTest.type;
import static dev.bot.test.InGameTest.waitUntilIdle;

import dev.bot.client.BotClient;
import dev.bot.client.Items;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.AbstractFurnaceScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Only the rules for the crafting table and furnace: when they are left standing, when they are
 * taken along and when a new one is made, with both values of @settings grab. Run it alone with
 * ./gradlew runProductionGameTest -Ponly=stations
 */
final class StationRulesTest {
    private static final Logger LOG = LoggerFactory.getLogger("bot-test");

    private final ClientGameTestContext context;
    private final TestSingleplayerContext game;
    private BlockPos home;

    private StationRulesTest(ClientGameTestContext context, TestSingleplayerContext game) {
        this.context = context;
        this.game = game;
    }

    static void run(ClientGameTestContext context) {
        try (TestSingleplayerContext game = context.worldBuilder().create()) {
            game.getClientWorld().waitForChunksRender();
            new StationRulesTest(context, game).cases();
        }
    }

    private void cases() {
        command("difficulty peaceful");
        command("gamemode survival @p");
        command("clear @p");
        context.waitTicks(20);
        home = feet();

        alwaysGrabs();

        order("@settings grab far");
        command("clear @p");
        context.waitTicks(20);
        home = feet();
        give("oak_planks 16");
        give("stick 8");
        order("@get wooden_pickaxe");
        BlockPos table = standingNear(home, Blocks.CRAFTING_TABLE);
        carried("crafting_table", 0);
        passed("table stays standing when the order ends");

        order("@get wooden_axe");
        check(isAt(table, Blocks.CRAFTING_TABLE), "the table should still be there");
        carried("crafting_table", 0);
        passed("the same table is used again");

        // each patch is exactly three stone, so it is used up and cannot be picked again
        stonePatch(home.offset(20, 0, 0));
        order("@get cobblestone 3");
        check(isAt(table, Blocks.CRAFTING_TABLE), "20 blocks is not far, the table should stay");
        carried("crafting_table", 0);
        passed("left standing while fetching something close by");

        order("@get stone_pickaxe");
        check(isAt(table, Blocks.CRAFTING_TABLE), "the table should still be there");
        check(feet().closerThan(table, 6), "it should have walked back to the table");
        carried("crafting_table", 0);
        passed("walks back to the table when it needs it");

        stonePatch(home.offset(0, 0, 45));
        order("@get cobblestone 3");
        check(!isAt(table, Blocks.CRAFTING_TABLE), "the table should have been taken before fetching far away");
        carried("crafting_table", 1);
        passed("taken along before fetching something far away");

        someoneElsesIsLeftAlone();

        home = feet();
        order("@get wooden_shovel");
        BlockPos own = standingNear(home, Blocks.CRAFTING_TABLE);
        command("tp @p " + (home.getX() + 100) + " " + home.getY() + " " + home.getZ());
        context.waitTicks(20);
        game.getClientWorld().waitForChunksRender();
        BlockPos away = feet();
        give("oak_planks 16");
        give("stick 8");
        order("@get wooden_hoe");
        BlockPos second = standingNear(away, Blocks.CRAFTING_TABLE);
        check(isAt(own, Blocks.CRAFTING_TABLE), "the old table is too far to bother with");
        check(feet().closerThan(away, 8), "it should not have walked back");
        passed("too far away, so a new one is made");

        stonePatch(feet().offset(0, 0, 45));
        clear("cobblestone");
        order("@get cobblestone 3");
        check(!isAt(second, Blocks.CRAFTING_TABLE), "the table should have been taken before going for stone");
        carried("crafting_table", 1);
        passed("the new table follows the same rule");

        give("furnace");
        give("raw_iron 1");
        give("coal 1");
        order("@get iron_ingot");
        BlockPos furnace = standingNear(feet(), Blocks.FURNACE);
        carried("furnace", 0);
        stonePatch(feet().offset(0, 0, -45));
        clear("cobblestone");
        order("@get cobblestone 3");
        check(!isAt(furnace, Blocks.FURNACE), "the furnace should have been taken");
        carried("furnace", 1);
        passed("the furnace follows the same rule");

        // a hill 15 blocks high: heading down takes the table along even though it is not far
        BlockPos foot = feet().offset(20, 0, 20);
        command("fill " + at(foot) + " " + at(foot.offset(6, 14, 6)) + " dirt");
        BlockPos top = foot.offset(3, 15, 3);
        command("tp @p " + at(top));
        context.waitTicks(20);
        give("oak_planks 16");
        give("stick 8");
        order("@get wooden_sword");
        BlockPos high = standingNear(top, Blocks.CRAFTING_TABLE);
        stonePatch(foot.offset(10, 0, 3));
        clear("cobblestone");
        order("@get cobblestone 3");
        check(!isAt(high, Blocks.CRAFTING_TABLE), "the table should have been taken before going down");
        carried("crafting_table", 1);
        passed("taken along before going more than 10 blocks down");

        // and the other way: stone at the top of a staircase 12 blocks high
        clear("wooden_sword");
        give("oak_planks 16");
        give("stick 8");
        order("@get wooden_sword");
        BlockPos low = standingNear(feet(), Blocks.CRAFTING_TABLE);
        BlockPos base = feet().offset(0, 0, -5);
        for (int step = 0; step < 12; step++) {
            command("fill " + at(base.offset(-1, 0, -step)) + " " + at(base.offset(1, step, -step)) + " dirt");
        }
        // the platform reaches past the stone, or a drop can fly off it and be left far below
        command("fill " + at(base.offset(-3, 0, -12)) + " " + at(base.offset(3, 11, -17)) + " dirt");
        stonePatch(base.offset(-1, 12, -14));
        clear("cobblestone");
        order("@get cobblestone 3");
        check(!isAt(low, Blocks.CRAFTING_TABLE), "the table should have been taken before going up");
        carried("crafting_table", 1);
        passed("taken along before going more than 10 blocks up");

        order("@settings grab always");

        // walled in, with the furnace as the only thing there is room above
        BlockPos cell = feet().offset(30, 0, 30);
        command("fill " + at(cell.offset(-2, 0, -2)) + " " + at(cell.offset(2, 2, 2)) + " stone");
        setBlock(cell.above(), "air");
        setBlock(cell, "air");
        setBlock(cell.east(), "furnace");
        setBlock(cell.east().above(), "air");
        command("clear @p");
        command("tp @p " + at(cell));
        context.waitTicks(20);
        give("oak_planks 3");
        give("stick 2");
        give("crafting_table");
        order("@get wooden_pickaxe");
        carried("wooden_pickaxe", 1);
        check(isAt(cell.east(), Blocks.FURNACE), "the furnace should still be standing");
        passed("never tries to put a table on top of a furnace");

        typeWhileSmelting();
        roomInAStack();
    }

    /** Closing the furnace and taking a while to type must work, so that @stop can be run. */
    private void typeWhileSmelting() {
        command("tp @p " + at(feet().offset(30, 3, 30)));
        command("clear @p");
        context.waitTicks(40);
        give("furnace");
        give("raw_iron 3");
        give("coal 1");
        type(context, "@get iron_ingot 3");
        context.waitFor(client -> client.screen instanceof AbstractFurnaceScreen<?>, 200);
        // what pressing Esc does, then open chat and take your time
        context.runOnClient(client -> client.player.closeContainer());
        context.waitTicks(5);
        context.setScreen(() -> new ChatScreen("", false));
        context.waitTicks(100);
        check(context.computeOnClient(client -> client.screen instanceof ChatScreen),
                "the bot replaced the chat box while it was open");
        context.getInput().typeChars("@stop");
        context.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
        context.waitTicks(10);
        check(context.computeOnClient(client -> !BotClient.ENGINE.busy()), "@stop did not stop it");
        passed("chat can be used while it smelts");
    }

    /** A full inventory still has room for more of what is already in it. */
    private void roomInAStack() {
        command("tp @p " + at(feet().offset(30, 3, -30)));
        command("clear @p");
        context.waitTicks(40);
        give("stone_pickaxe");
        give("cobblestone 10");
        give("dirt 2176");
        stonePatch(feet().offset(3, 0, 0));
        order("@get cobblestone 13");
        carried("cobblestone", 13);
        carried("furnace", 0);
        passed("a full inventory with room in a stack is not called full, and the furnace is left standing");
    }

    /** The default: its own table or furnace comes along whenever it is about to leave. */
    private void alwaysGrabs() {
        give("oak_planks 16");
        give("stick 8");
        order("@get wooden_pickaxe");
        carried("crafting_table", 1);
        passed("taken along when the order ends");

        give("furnace");
        give("raw_iron 1");
        give("coal 1");
        order("@get iron_ingot");
        carried("furnace", 1);
        passed("the furnace too");

        // stone pickaxe from nothing: table, wooden pickaxe, fetch stone, table again
        clear("wooden_pickaxe");
        give("oak_planks 16");
        give("stick 8");
        BlockPos patch = feet().offset(20, 0, 0);
        stonePatch(patch);
        order("@get stone_pickaxe");
        check(feet().closerThan(patch, 8), "the table should have come along to the stone");
        carried("crafting_table", 1);
        passed("taken along before fetching something in the middle of an order");

        clear("crafting_table");
        clear("cobblestone");
        someoneElsesIsLeftAlone();
        neverUsesAnothers();
    }

    private void neverUsesAnothers() {
        // nor is one walked to or used, as with the table in an igloo: it makes its own where it is
        command("clear @p");
        context.waitTicks(20);
        BlockPos igloo = feet().offset(20, 0, 0);
        setBlock(igloo, "crafting_table");
        give("oak_planks 7");
        give("stick 2");
        BlockPos before = feet();
        order("@get wooden_hoe");
        check(feet().closerThan(before, 6), "it walked off to a table that is not its own");
        check(isAt(igloo, Blocks.CRAFTING_TABLE), "a table it did not place must never be taken");
        carried("crafting_table", 1);
        setBlock(igloo, "air");
        passed("someone else's table is not used either");
    }

    private void someoneElsesIsLeftAlone() {
        clear("crafting_table");
        clear("cobblestone");
        BlockPos theirs = feet().offset(3, 0, 0);
        setBlock(theirs, "crafting_table");
        stonePatch(feet().offset(0, 0, -20));
        order("@get cobblestone 3");
        check(isAt(theirs, Blocks.CRAFTING_TABLE), "a table it did not place must never be taken");
        carried("crafting_table", 0);
        setBlock(theirs, "air");
        passed("someone else's table is left alone");
    }

    private void stonePatch(BlockPos pos) {
        command("fill " + at(pos) + " " + at(pos.offset(2, 0, 0)) + " stone");
        context.waitTicks(20);
    }

    private void passed(String what) {
        LOG.info("station rule ok: {}", what);
    }

    private void command(String command) {
        game.getServer().runCommand(command);
    }

    private void clear(String item) {
        command("clear @p " + item);
        // the next order must not be typed before the game has caught up
        context.waitTicks(10);
    }

    private void give(String what) {
        command("give @p " + what);
        context.waitTicks(10);
    }

    private void order(String line) {
        type(context, line);
        waitUntilIdle(context, 20 * 120);
    }

    private static String at(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    private BlockPos feet() {
        return context.computeOnClient(client -> client.player.blockPosition());
    }

    private void setBlock(BlockPos pos, String block) {
        command("setblock " + at(pos) + " " + block);
        context.waitTicks(10);
    }

    private boolean isAt(BlockPos pos, Block block) {
        // asks the server, which can look even when the place is out of sight
        return game.getServer().computeOnServer(server -> server.overworld().getBlockState(pos).is(block));
    }

    private BlockPos standingNear(BlockPos centre, Block block) {
        BlockPos found = context.computeOnClient(client -> BlockPos
                .betweenClosedStream(centre.offset(-8, -3, -8), centre.offset(8, 3, 8))
                .filter(pos -> client.level.getBlockState(pos).is(block))
                .map(BlockPos::immutable)
                .findFirst()
                .orElse(null));
        check(found != null, "expected a " + block.getName().getString() + " standing near " + centre.toShortString());
        return found;
    }

    private void carried(String item, int count) {
        int have = context.computeOnClient(client -> Items.count(client.player, item));
        check(have == count, "expected to carry " + count + " " + item + " but carrying " + have);
    }

    private void check(boolean ok, String otherwise) {
        if (!ok) {
            context.takeScreenshot("station-rule-failed");
            throw new AssertionError(otherwise);
        }
    }
}
