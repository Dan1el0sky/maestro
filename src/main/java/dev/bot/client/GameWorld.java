package dev.bot.client;

import dev.bot.client.task.Station;
import dev.bot.client.task.StationKeeper;
import dev.bot.client.task.StationTask;
import dev.bot.core.WorldView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** A snapshot of the closest block of each wanted kind in the loaded chunks around the player. */
public final class GameWorld implements WorldView {
    private static final int CHUNK_RADIUS = 5;

    private final Map<Block, BlockPos> nearest = new HashMap<>();
    private final Map<Block, Double> distances = new HashMap<>();

    public static Block block(String name) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.parse(name));
    }

    /** Also counts the bot's own tables and furnaces, which may be further off than the search reaches. */
    public static GameWorld scan(Iterable<String> blockNames, StationKeeper keeper) {
        GameWorld world = scan(blockNames, keeper.leftAlone());
        BlockPos me = Minecraft.getInstance().player.blockPosition();
        for (Station station : Station.values()) {
            BlockPos own = keeper.placed(station);
            if (own != null) {
                world.note(station.block, own, Math.sqrt(own.distSqr(me)));
            }
        }
        return world;
    }

    /** @param leftAlone tables and furnaces that should be treated as if they were not there */
    public static GameWorld scan(Iterable<String> blockNames, Set<BlockPos> leftAlone) {
        Set<Block> wanted = new HashSet<>();
        blockNames.forEach(name -> wanted.add(block(name)));
        for (Station station : Station.values()) {
            wanted.add(station.block);
        }

        GameWorld world = new GameWorld();
        var client = Minecraft.getInstance();
        var level = client.level;
        BlockPos me = client.player.blockPosition();

        List<Section> sections = new ArrayList<>();
        for (int cx = (me.getX() >> 4) - CHUNK_RADIUS; cx <= (me.getX() >> 4) + CHUNK_RADIUS; cx++) {
            for (int cz = (me.getZ() >> 4) - CHUNK_RADIUS; cz <= (me.getZ() >> 4) + CHUNK_RADIUS; cz++) {
                if (!level.hasChunk(cx, cz)) {
                    continue;
                }
                LevelChunk chunk = level.getChunk(cx, cz);
                LevelChunkSection[] all = chunk.getSections();
                for (int i = 0; i < all.length; i++) {
                    if (!all[i].hasOnlyAir()) {
                        BlockPos corner = new BlockPos(cx << 4, level.getSectionYFromSectionIndex(i) << 4, cz << 4);
                        sections.add(new Section(all[i], corner, closestPossible(me, corner)));
                    }
                }
            }
        }
        // nearest first, so that the search can stop as soon as nothing further could be closer
        sections.sort(Comparator.comparingDouble(Section::reach));

        var cursor = new BlockPos.MutableBlockPos();
        Set<Block> open = new HashSet<>();
        for (Section candidate : sections) {
            // the kinds of block that might still be found closer than they have been so far
            open.clear();
            for (Block block : wanted) {
                if (world.distances.getOrDefault(block, Double.MAX_VALUE) > candidate.reach()) {
                    open.add(block);
                }
            }
            if (open.isEmpty()) {
                break;
            }
            LevelChunkSection section = candidate.section();
            // cheap check first: most sections contain none of the wanted blocks
            if (!section.maybeHas(state -> open.contains(state.getBlock()))) {
                continue;
            }
            BlockPos corner = candidate.corner();
            for (int x = 0; x < 16; x++) {
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        Block found = section.getBlockState(x, y, z).getBlock();
                        if (!open.contains(found)) {
                            continue;
                        }
                        cursor.set(corner.getX() + x, corner.getY() + y, corner.getZ() + z);
                        if (!leftAlone.contains(cursor)) {
                            world.note(found, cursor, Math.sqrt(cursor.distSqr(me)));
                        }
                    }
                }
            }
        }
        return world;
    }

    private record Section(LevelChunkSection section, BlockPos corner, double reach) {
    }

    /** The distance to the nearest point of the 16x16x16 cube starting at corner. */
    private static double closestPossible(BlockPos me, BlockPos corner) {
        int x = Math.max(0, Math.max(corner.getX() - me.getX(), me.getX() - corner.getX() - 15));
        int y = Math.max(0, Math.max(corner.getY() - me.getY(), me.getY() - corner.getY() - 15));
        int z = Math.max(0, Math.max(corner.getZ() - me.getZ(), me.getZ() - corner.getZ() - 15));
        return Math.sqrt(x * x + y * y + z * z);
    }

    private void note(Block block, BlockPos pos, double distance) {
        Double best = distances.get(block);
        if (best == null || distance < best) {
            distances.put(block, distance);
            nearest.put(block, pos.immutable());
        }
    }

    /** The closest table or furnace worth walking to, or null. */
    public BlockPos nearest(Station station) {
        Double distance = distances.get(station.block);
        return distance != null && distance <= StationTask.WORTH_WALKING_BACK ? nearest.get(station.block) : null;
    }

    /** Where the closest of these blocks is, or null. */
    public BlockPos nearestOf(List<String> blocks) {
        return blocks.stream()
                .map(GameWorld::block)
                .filter(nearest::containsKey)
                .min(java.util.Comparator.comparingDouble(distances::get))
                .map(nearest::get)
                .orElse(null);
    }

    @Override
    public OptionalDouble distanceTo(List<String> blocks) {
        return blocks.stream()
                .map(name -> distances.get(block(name)))
                .filter(d -> d != null)
                .mapToDouble(Double::doubleValue)
                .min();
    }

    @Override
    public boolean stationNearby(String item) {
        return nearest(Station.of(item)) != null;
    }
}
