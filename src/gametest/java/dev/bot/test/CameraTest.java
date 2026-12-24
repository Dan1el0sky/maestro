package dev.bot.test;

import static dev.bot.test.InGameTest.type;
import static dev.bot.test.InGameTest.waitUntilIdle;

import dev.bot.client.BotClient;
import dev.bot.client.Items;
import dev.bot.core.CameraFollow;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Only @settings camera. Run it alone with ./gradlew runProductionGameTest -Ponly=camera */
final class CameraTest {
    private static final Logger LOG = LoggerFactory.getLogger("bot-test");

    static void run(ClientGameTestContext context) {
        try (TestSingleplayerContext game = context.worldBuilder().create()) {
            game.getClientWorld().waitForChunksRender();
            var server = game.getServer();
            server.runCommand("difficulty peaceful");
            server.runCommand("gamemode survival @p");
            server.runCommand("clear @p");
            context.waitTicks(20);
            BlockPos home = context.computeOnClient(client -> client.player.blockPosition());

            // long walks first, to watch and to measure how closely the view follows
            type(context, "@settings camera follow");
            walkAndMeasure(context, game, 80, 0, "flat, straight", 1.5);
            walkAndMeasure(context, game, 60, 23, "flat, at an angle", 5);
            walkAndMeasure(context, game, -90, -40, "flat, back the other way", 5);
            walkAndMeasure(context, game, -50, 17, "flat, home", 5);

            // walking towards +x is a heading of -90 degrees
            look(context, 0, 10);
            type(context, "@goto " + (home.getX() + 40) + " " + home.getY() + " " + home.getZ());
            context.waitTicks(60);
            expectFacing(context, -90, "follow should face the walking direction");
            look(context, 150, 10);
            context.waitTicks(20);
            expectFacing(context, 150, "follow should not pull the view back while the direction is the same");
            waitUntilIdle(context, 20 * 60);
            LOG.info("camera ok: follow turns once and leaves the mouse free");

            type(context, "@settings camera free");
            look(context, 37, 12);
            type(context, "@goto " + home.getX() + " " + home.getY() + " " + home.getZ());
            expectUnmoved(context, 37, 12);
            waitUntilIdle(context, 20 * 60);
            LOG.info("camera ok: free never turns it while walking");

            server.runCommand("execute at @p run fill ~5 ~-1 ~5 ~7 ~-1 ~5 sand");
            context.waitTicks(10);
            look(context, 37, 12);
            type(context, "@get sand 3");
            expectUnmoved(context, 37, 12);
            waitUntilIdle(context, 20 * 90);
            int sand = context.computeOnClient(client -> Items.count(client.player, "sand"));
            if (sand < 3) {
                throw new AssertionError("could not mine without turning the camera, got " + sand + " sand");
            }
            LOG.info("camera ok: free mines without turning it");

            type(context, "@settings camera follow");
            server.runCommand("execute at @p run fill ~-7 ~-1 ~-5 ~-5 ~-1 ~-5 sand");
            context.waitTicks(10);
            look(context, 37, 0);
            type(context, "@get sand 6");
            expectLooksAtTheBlock(context);
            waitUntilIdle(context, 20 * 90);
            LOG.info("camera ok: follow looks at the block being mined");

            // away from the holes dug above: crossing those means looking at blocks
            server.runCommand("tp @p " + home.getX() + " " + home.getY() + " " + (home.getZ() + 60));
            context.waitTicks(20);
            home = context.computeOnClient(client -> client.player.blockPosition());
            type(context, "@settings camera blocks");
            look(context, 37, 12);
            type(context, "@goto " + (home.getX() + 30) + " " + home.getY() + " " + home.getZ());
            expectUnmoved(context, 37, 12);
            waitUntilIdle(context, 20 * 60);
            server.runCommand("execute at @p run fill ~5 ~-1 ~5 ~7 ~-1 ~5 sand");
            context.waitTicks(10);
            look(context, 37, 0);
            type(context, "@get sand 9");
            expectLooksAtTheBlock(context);
            waitUntilIdle(context, 20 * 90);
            LOG.info("camera ok: blocks looks at the block but never turns for walking");
            type(context, "@settings camera follow");
        }
        try (TestSingleplayerContext game = context.worldBuilder()
                .setUseConsistentSettings(false)
                .adjustSettings(settings -> settings.setSeed("maestro"))
                .create()) {
            game.getClientWorld().waitForChunksRender();
            game.getServer().runCommand("difficulty peaceful");
            game.getServer().runCommand("gamemode survival @p");
            context.waitTicks(100);
            walkAndMeasure(context, game, 70, 25, "natural, out", 0);
            walkAndMeasure(context, game, -70, -25, "natural, back", 0);
        }
    }

    /**
     * Walks to a spot and notes how many degrees the view is from the way the bot is going, how soon
     * it faced that way and how often it moved. An allowed error of 0 means only report it.
     */
    private static void walkAndMeasure(ClientGameTestContext context, TestSingleplayerContext game, int dx, int dz,
            String name, double allowed) {
        BlockPos from = context.computeOnClient(client -> client.player.blockPosition());
        int x = from.getX() + dx;
        int z = from.getZ() + dz;
        int y = game.getServer().computeOnServer(server -> {
            server.overworld().getChunk(x >> 4, z >> 4);
            return server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        });
        int started = -1;
        int facing = -1; // when the view first agreed with the way it was walking
        int turns = 0;
        int turned = -1; // when the view first moved
        type(context, "@goto " + x + " " + y + " " + z);
        List<double[]> seen = new ArrayList<>();
        List<Double> errors = new ArrayList<>();
        for (int i = 0; i < 20 * 120 && context.computeOnClient(client -> BotClient.ENGINE.busy()); i++) {
            seen.add(context.computeOnClient(client ->
                    new double[] {client.player.getX(), client.player.getZ(), client.player.getYRot()}));
            double[] latest = seen.get(seen.size() - 1);
            if (started < 0 && seen.size() > 1) {
                double[] last = seen.get(seen.size() - 2);
                if (Math.hypot(latest[0] - last[0], latest[1] - last[1]) > 0.02) {
                    started = i;
                }
            }
            if (seen.size() > 1) {
                double[] last = seen.get(seen.size() - 2);
                // a snap of the view; after the walk is over there is nothing to count
                if (Math.abs(CameraFollow.difference(last[2], latest[2])) > 0.5) {
                    turns++;
                    if (turned < 0) {
                        turned = i;
                    }
                }
                if (started >= 0 && i < started + 6) {
                    LOG.info("camera trace {}: tick {} view {} moved {} {}", name, i - started,
                            String.format("%.0f", latest[2]), String.format("%.2f", latest[0] - last[0]),
                            String.format("%.2f", latest[1] - last[1]));
                }
            }
            if (seen.size() > 4) {
                double[] then = seen.get(seen.size() - 4);
                if (Math.hypot(latest[0] - then[0], latest[1] - then[1]) > 0.3) {
                    double going = Math.toDegrees(Math.atan2(latest[1] - then[1], latest[0] - then[0])) - 90;
                    double off = Math.abs(CameraFollow.difference(going, latest[2]));
                    errors.add(off);
                    if (facing < 0 && started >= 0 && off <= 12) {
                        facing = i;
                    }
                }
            }
            context.waitTick();
        }
        waitUntilIdle(context, 20 * 60);
        int delay = facing < 0 ? Integer.MAX_VALUE : facing - started;
        LOG.info("camera walk {}: facing the way it walks {} ticks after setting off", name, delay);
        LOG.info("camera walk {}: view first moved on tick {} of the walk", name, turned < 0 ? "none" : turned - started);
        // the first steps go to the middle of a block, so they can point a little off the route:
        // either the view was already right, or it must have moved straight away
        if (turned >= 0) {
            delay = Math.min(delay, turned - started);
        }
        LOG.info("camera walk {}: the view turned {} times", name, turns);
        // three ticks is as soon as movement can be seen at all
        if (allowed > 0 && delay > 3) {
            throw new AssertionError(name + ": took " + delay + " ticks to face the way it walks");
        }
        if (errors.isEmpty()) {
            throw new AssertionError(name + ": never walked far enough to measure");
        }
        errors.sort(null);
        double median = errors.get(errors.size() / 2);
        double mostly = errors.get(errors.size() * 9 / 10);
        LOG.info("camera walk {}: degrees off, typical {}, 9 times in 10 under {}", name,
                String.format("%.1f", median), String.format("%.1f", mostly));
        if (allowed > 0 && turns > (dz == 0 ? 1 : 4)) {
            throw new AssertionError(name + ": the view kept adjusting, " + turns + " turns");
        }
        if (allowed > 0 && median > allowed) {
            throw new AssertionError(name + ": the view is typically " + median + " degrees off");
        }
    }

    private static void look(ClientGameTestContext context, float yaw, float pitch) {
        context.runOnClient(client -> {
            client.player.setYRot(yaw);
            client.player.setXRot(pitch);
        });
    }

    private static void expectFacing(ClientGameTestContext context, double yaw, String otherwise) {
        double found = context.computeOnClient(client -> (double) client.player.getYRot());
        if (Math.abs(CameraFollow.difference(yaw, found)) > 2) {
            throw new AssertionError(otherwise + ": facing " + found + " instead of " + yaw);
        }
    }

    /**
     * While the order runs, some moment must find the crosshair on the sand being dug, looking down.
     * The game's own "breaking a block" flag is no use here: Baritone clears it between its ticks.
     */
    private static void expectLooksAtTheBlock(ClientGameTestContext context) {
        double steepest = 0;
        for (int i = 0; i < 600 && context.computeOnClient(client -> BotClient.ENGINE.busy()); i++) {
            double[] seen = context.computeOnClient(client -> new double[] {client.player.getXRot(),
                    client.hitResult instanceof BlockHitResult hit
                            && client.level.getBlockState(hit.getBlockPos()).is(Blocks.SAND) ? 1 : 0});
            steepest = Math.max(steepest, seen[0]);
            if (seen[0] > 25 && seen[1] == 1) {
                LOG.info("camera: crosshair on the sand, looking {} degrees down", Math.round(seen[0]));
                return;
            }
            context.waitTick();
        }
        throw new AssertionError("follow never looked at the block it was mining, steepest view " + steepest);
    }

    /** Watches every few ticks, for as long as the order runs, that the view does not move at all. */
    private static void expectUnmoved(ClientGameTestContext context, float yaw, float pitch) {
        for (int i = 0; i < 400 && context.computeOnClient(client -> BotClient.ENGINE.busy()); i++) {
            float[] view = context.computeOnClient(client -> new float[] {client.player.getYRot(), client.player.getXRot()});
            if (Math.abs(view[0] - yaw) > 0.5 || Math.abs(view[1] - pitch) > 0.5) {
                throw new AssertionError("the view should not move here, but it is now " + view[0] + " / " + view[1]);
            }
            context.waitTick();
        }
    }
}
