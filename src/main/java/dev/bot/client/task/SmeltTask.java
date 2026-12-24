package dev.bot.client.task;

import dev.bot.client.Items;
import dev.bot.core.Step;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ClickType;

/** Loads a furnace, waits next to it and takes each item out as soon as it is ready. */
public class SmeltTask extends StationTask {
    private static final int FIRST_CARRIED = 3;

    private enum Phase {
        EMPTY, FILL, COLLECT
    }

    private final Step.Smelt step;
    private Phase phase = Phase.EMPTY;
    private int before;
    private int done;

    public SmeltTask(Step.Smelt step, StationKeeper keeper) {
        super(Station.of(step.furnace()), keeper);
        this.step = step;
    }

    @Override
    protected Status use() {
        return switch (phase) {
            case EMPTY -> empty();
            case FILL -> fill();
            case COLLECT -> collect();
        };
    }

    private void next(Phase next) {
        phase = next;
        progress();
    }

    private Status empty() {
        var menu = Actions.player().containerMenu;
        // let the furnace's contents arrive from the server first
        if (sinceProgress() < 6) {
            return Status.RUNNING;
        }
        for (int slot = 0; slot < FIRST_CARRIED; slot++) {
            if (!menu.getSlot(slot).hasItem()) {
                continue;
            }
            if (!isOwn()) {
                avoidThisOne(); // somebody is using it
                return Status.RUNNING;
            }
            Actions.click(slot, 0, ClickType.QUICK_MOVE);
            return sinceProgress() > 60 ? fail("There is no room to empty the furnace.") : Status.RUNNING;
        }
        next(Phase.FILL);
        return Status.RUNNING;
    }

    private Status fill() {
        before = Items.count(Actions.player(), step.output());
        if (Actions.move(step.input(), step.count(), FIRST_CARRIED, AbstractFurnaceMenu.INGREDIENT_SLOT) < step.count()) {
            return fail("Ran out of " + step.input() + ".");
        }
        if (Actions.move(step.fuel(), step.fuelCount(), FIRST_CARRIED, AbstractFurnaceMenu.FUEL_SLOT) < step.fuelCount()) {
            return fail("Ran out of " + step.fuel() + ".");
        }
        next(Phase.COLLECT);
        return Status.RUNNING;
    }

    private Status collect() {
        int got = Items.count(Actions.player(), step.output()) - before;
        if (got > done) {
            done = got;
            progress();
        }
        if (done >= step.count()) {
            // give the server a moment to agree before closing
            if (sinceProgress() < 6) {
                return Status.RUNNING;
            }
            closeScreen();
            return Status.DONE;
        }
        boolean waiting = Actions.player().containerMenu.getSlot(AbstractFurnaceMenu.RESULT_SLOT).hasItem();
        if (waiting) {
            Actions.click(AbstractFurnaceMenu.RESULT_SLOT, 0, ClickType.QUICK_MOVE);
        }
        // one item takes ten seconds
        if (sinceProgress() > 20 * 30) {
            return fail(waiting ? "There was no room for " + step.output() + "." : "The furnace stopped working.");
        }
        return Status.RUNNING;
    }

    @Override
    public void cancel() {
        super.cancel();
        // take back what was loaded before walking away
        if (menuIsRight() && phase != Phase.EMPTY) {
            for (int slot = 0; slot < FIRST_CARRIED; slot++) {
                Actions.click(slot, 0, ClickType.QUICK_MOVE);
            }
        }
        closeScreen();
    }

    @Override
    public String describe() {
        return "smelting " + step.input() + (station == Station.FURNACE ? "" : " in the " + station.item)
                + " (" + done + "/" + step.count() + ")";
    }
}
