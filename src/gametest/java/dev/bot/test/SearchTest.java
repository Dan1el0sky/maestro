package dev.bot.test;

import dev.bot.core.Throwing;
import dev.bot.core.Unobtainable;
import dev.bot.client.Items;
import dev.bot.client.GameWorld;
import dev.bot.core.Gathering;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.BlockPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Checks the search of the surroundings against one that simply reads every block, for the same
 * answers and for speed. Run it with ./gradlew runProductionGameTest -Ponly=quick
 */
final class SearchTest {
    private static final Logger LOG = LoggerFactory.getLogger("bot-test");
    private static final int CHUNKS = 5;

    static void run(ClientGameTestContext context) {
        try (TestSingleplayerContext game = context.worldBuilder()
                .setUseConsistentSettings(false)
                .adjustSettings(settings -> settings.setSeed("maestro"))
                .create()) {
            game.getClientWorld().waitForChunksRender();
            game.getServer().runCommand("difficulty peaceful");
            game.getServer().runCommand("gamemode survival @p");
            context.waitTicks(100);
            context.runOnClient(client -> {
                var named = new ArrayList<>(Unobtainable.NAMES);
                named.addAll(Throwing.ACTIONS.keySet());
                for (String name : named) {
                    if (!Items.exists(name)) {
                        throw new AssertionError("there is no item called " + name);
                    }
                }
                // and no item of the game is left out of the file
                for (var id : BuiltInRegistries.ITEM.keySet()) {
                    if (id.getNamespace().equals("minecraft") && !Throwing.ACTIONS.containsKey(id.getPath())) {
                        throw new AssertionError("items.json has no line for " + id.getPath());
                    }
                }
            });
            context.runOnClient(client -> compare(client, "on the surface"));
            // deep underground, where the ores are
            game.getServer().runCommand("execute at @p run fill ~-1 -50 ~-1 ~1 -49 ~1 air");
            game.getServer().runCommand("execute at @p run tp @p ~ -50 ~");
            context.waitTicks(60);
            context.runOnClient(client -> compare(client, "deep underground"));
        }
    }

    private static void compare(Minecraft client, String where) {
        List<String> names = new ArrayList<>(
                Gathering.defaults().stream().flatMap(g -> g.blocks().stream()).distinct().toList());
        GameWorld quick = null;
        double[] slow = null;
        long quickTime = Long.MAX_VALUE;
        long slowTime = Long.MAX_VALUE;
        // the best of several goes, so that the first run's warming up does not count
        for (int go = 0; go < 5; go++) {
            long start = System.nanoTime();
            quick = GameWorld.scan(names);
            quickTime = Math.min(quickTime, System.nanoTime() - start);
            start = System.nanoTime();
            slow = readEverything(client, names);
            slowTime = Math.min(slowTime, System.nanoTime() - start);
        }
        for (int i = 0; i < names.size(); i++) {
            OptionalDouble found = quick.distanceTo(List.of(names.get(i)));
            double answer = found.orElse(Double.MAX_VALUE);
            if (Math.abs(answer - slow[i]) > 1e-6) {
                throw new AssertionError(where + ", " + names.get(i) + ": found " + answer + " but it is " + slow[i]);
            }
        }
        LOG.info("search ok {}: same answers, {} ms instead of {} ms", where,
                String.format("%.1f", quickTime / 1e6), String.format("%.1f", slowTime / 1e6));
    }

    private static double[] readEverything(Minecraft client, List<String> names) {
        var blocks = names.stream().map(GameWorld::block).toList();
        double[] best = new double[names.size()];
        java.util.Arrays.fill(best, Double.MAX_VALUE);
        var level = client.level;
        BlockPos me = client.player.blockPosition();
        var cursor = new BlockPos.MutableBlockPos();
        for (int cx = (me.getX() >> 4) - CHUNKS; cx <= (me.getX() >> 4) + CHUNKS; cx++) {
            for (int cz = (me.getZ() >> 4) - CHUNKS; cz <= (me.getZ() >> 4) + CHUNKS; cz++) {
                if (!level.hasChunk(cx, cz)) {
                    continue;
                }
                var sections = level.getChunk(cx, cz).getSections();
                for (int i = 0; i < sections.length; i++) {
                    var section = sections[i];
                    if (section.hasOnlyAir() || !section.maybeHas(state -> blocks.contains(state.getBlock()))) {
                        continue;
                    }
                    int bottom = level.getSectionYFromSectionIndex(i) << 4;
                    for (int x = 0; x < 16; x++) {
                        for (int y = 0; y < 16; y++) {
                            for (int z = 0; z < 16; z++) {
                                int kind = blocks.indexOf(section.getBlockState(x, y, z).getBlock());
                                if (kind >= 0) {
                                    cursor.set((cx << 4) + x, bottom + y, (cz << 4) + z);
                                    best[kind] = Math.min(best[kind], Math.sqrt(cursor.distSqr(me)));
                                }
                            }
                        }
                    }
                }
            }
        }
        return best;
    }
}
