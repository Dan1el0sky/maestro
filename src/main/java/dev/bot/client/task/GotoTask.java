package dev.bot.client.task;

import baritone.api.pathing.goals.GoalBlock;
import net.minecraft.core.BlockPos;

/** Walks to a position. */
public class GotoTask extends Task {
    private final BlockPos target;
    private int ticks;

    public GotoTask(BlockPos target) {
        this.target = target;
    }

    @Override
    public Status tick() {
        var goal = Actions.baritone().getCustomGoalProcess();
        if (Actions.player().blockPosition().equals(target)) {
            Actions.stopMoving();
            return Status.DONE;
        }
        if (ticks++ == 0) {
            goal.setGoalAndPath(new GoalBlock(target));
        } else if (ticks > 40 && !goal.isActive()) {
            return fail("Couldn't find a way there.");
        }
        return Status.RUNNING;
    }

    @Override
    public String describe() {
        return "walking to " + target.getX() + " " + target.getY() + " " + target.getZ();
    }
}
