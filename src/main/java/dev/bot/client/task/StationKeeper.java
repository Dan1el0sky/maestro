package dev.bot.client.task;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;

/** Remembers what the bot put down, so that it only ever takes its own. */
public final class StationKeeper {
    private final Map<Station, BlockPos> placed = new EnumMap<>(Station.class);
    private final Set<BlockPos> inUse = new HashSet<>();

    public BlockPos placed(Station station) {
        BlockPos pos = placed.get(station);
        if (pos != null && Actions.client().level.isLoaded(pos)
                && !Actions.client().level.getBlockState(pos).is(station.block)) {
            placed.remove(station);
            return null;
        }
        return pos;
    }

    public void set(Station station, BlockPos pos) {
        placed.put(station, pos);
    }

    public void forget(Station station) {
        placed.remove(station);
    }

    /** Someone else's furnace with things in it is left alone from then on. */
    public void leaveAlone(BlockPos pos) {
        inUse.add(pos);
    }

    public Set<BlockPos> leftAlone() {
        return inUse;
    }

    public void forgetAll() {
        placed.clear();
        inUse.clear();
    }
}
