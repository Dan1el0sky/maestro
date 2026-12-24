package dev.bot.client.task;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;

/**
 * Remembers what the bot put down. It only ever uses and takes its own tables and furnaces, never
 * ones found in the world, which would have it trudging back to some igloo or village.
 */
public final class StationKeeper {
    private final Map<Station, BlockPos> placed = new EnumMap<>(Station.class);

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

    public void forgetAll() {
        placed.clear();
    }
}
