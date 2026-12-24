package dev.bot.client.task;

import baritone.api.pathing.goals.GoalBlock;
import dev.bot.client.Items;
import dev.bot.core.Gathering;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;

/** Breaks the bot's own crafting table or furnace and collects it. */
public class PickUpTask extends Task {
    private final StationKeeper keeper;
    private final Station station;
    private final BlockPos pos;
    private int ticks;
    private int brokenAt = -1;
    private int before = -1;

    public PickUpTask(StationKeeper keeper, Station station, BlockPos pos) {
        this.keeper = keeper;
        this.station = station;
        this.pos = pos;
    }

    /** Without a place for it, breaking one would only leave it lying on the ground. */
    public static boolean roomFor(Station station) {
        var inventory = Actions.player().getInventory();
        return inventory.getFreeSlot() >= 0 || inventory.getSlotWithRemainingSpace(Items.stack(station.item)) >= 0;
    }

    @Override
    public Status tick() {
        ticks++;
        if (before < 0) {
            before = Items.count(Actions.player(), station.item);
        }
        if (Items.count(Actions.player(), station.item) > before) {
            return finish();
        }
        // not worth getting stuck over
        if (ticks > 20 * 90) {
            return finish();
        }
        var level = Actions.client().level;
        if (level.getBlockState(pos).is(station.block)) {
            // a furnace broken without a pickaxe is lost, so leave it standing instead
            if (station != Station.TABLE && ticks < 10 && !Actions.hold(
                    stack -> Gathering.PICKAXES.containsKey(Items.name(stack)), 6)) {
                return finish();
            }
            // an axe breaks a table twice as fast: use one if carried, but never make one for this
            if (station == Station.TABLE && ticks == 1) {
                Actions.hold(stack -> Items.name(stack).endsWith("_axe"), 6);
            }
            var builder = Actions.baritone().getBuilderProcess();
            if (!builder.isActive() && ticks % 10 == 1) {
                builder.clearArea(pos, pos);
            }
            return Status.RUNNING;
        }
        if (brokenAt < 0) {
            brokenAt = ticks;
            Actions.stopMoving();
        }
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(5),
                e -> Items.name(e.getItem()).equals(station.item));
        if (drops.isEmpty()) {
            return ticks - brokenAt > 40 ? finish() : Status.RUNNING;
        }
        var goal = Actions.baritone().getCustomGoalProcess();
        if (!goal.isActive()) {
            goal.setGoalAndPath(new GoalBlock(drops.get(0).blockPosition()));
        }
        return Status.RUNNING;
    }

    private Status finish() {
        Actions.stopMoving();
        keeper.forget(station);
        return Status.DONE;
    }

    @Override
    public String describe() {
        return "picking up the " + station.item;
    }
}
