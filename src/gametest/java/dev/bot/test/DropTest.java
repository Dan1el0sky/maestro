package dev.bot.test;

import dev.bot.client.BotClient;
import dev.bot.client.Items;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Something to watch: on top of a tall column of dirt with a water bucket, does it dig its way down
 * or drop into water? It only reports. ./gradlew runProductionGameTest -Ponly=drop
 */
final class DropTest {
    private static final Logger LOG = LoggerFactory.getLogger("bot-test");
    private static final int HEIGHT = 15;

    private DropTest() {
    }

    static void run(ClientGameTestContext context) {
        drop(context, "follow");
        drop(context, "free");
    }

    private static void drop(ClientGameTestContext context, String camera) {
        try (TestSingleplayerContext game = context.worldBuilder().create()) {
            game.getClientWorld().waitForChunksRender();
            var server = game.getServer();
            server.runCommand("difficulty peaceful");
            server.runCommand("gamemode survival @p");
            server.runCommand("clear @p");
            context.waitTicks(20);

            BlockPos base = context.computeOnClient(client -> client.player.blockPosition()).offset(20, 0, 20);
            server.runCommand("fill " + at(base.offset(-1, 0, -1)) + " " + at(base.offset(1, HEIGHT - 1, 1)) + " dirt");
            server.runCommand("fill " + at(base.offset(7, 0, 0)) + " " + at(base.offset(9, 0, 0)) + " stone");
            server.runCommand("tp @p " + at(base.above(HEIGHT)) + " -90 30");
            context.waitTicks(40);
            server.runCommand("give @p water_bucket");
            server.runCommand("give @p stone_pickaxe");
            server.runCommand("give @p wooden_shovel");
            // time to see where it starts
            context.waitTicks(200);

            InGameTest.type(context, "@settings camera " + camera);
            context.waitTicks(5);
            double start = context.computeOnClient(client -> client.player.getY());
            InGameTest.type(context, "@get cobblestone 3");

            double standing = start;
            double biggestDrop = 0;
            float lowestHealth = 20;
            boolean poured = false;
            int ticks = 0;
            while (ticks++ < 20 * 90 && context.computeOnClient(client -> BotClient.ENGINE.busy())) {
                context.waitTick();
                double y = context.computeOnClient(client -> client.player.getY());
                if (context.computeOnClient(client -> client.player.onGround() || client.player.isInWater())) {
                    biggestDrop = Math.max(biggestDrop, standing - y);
                    standing = y;
                }
                lowestHealth = Math.min(lowestHealth, context.computeOnClient(client -> client.player.getHealth()));
                poured |= context.computeOnClient(client -> Items.count(client.player, "water_bucket")) == 0;
            }
            context.waitTicks(60);

            int dug = server.computeOnServer(s -> (int) BlockPos
                    .betweenClosedStream(base.offset(-1, 0, -1), base.offset(1, HEIGHT - 1, 1))
                    .filter(pos -> !s.overworld().getBlockState(pos).is(Blocks.DIRT))
                    .count());
            LOG.info("drop test ({} camera): started {} up, biggest single drop {}, water poured {}, water bucket back {}, "
                            + "column blocks dug {}, lowest health {}, cobblestone {}, finished {} in {} seconds",
                    camera, HEIGHT, Math.round(biggestDrop), poured,
                    context.computeOnClient(client -> Items.count(client.player, "water_bucket")) == 1,
                    dug, lowestHealth,
                    context.computeOnClient(client -> Items.count(client.player, "cobblestone")),
                    !context.computeOnClient(client -> BotClient.ENGINE.busy()), ticks / 20);
            context.takeScreenshot("drop-test-" + camera);
            context.waitTicks(100);
            InGameTest.type(context, "@settings camera follow");
        }
    }

    private static String at(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }
}
