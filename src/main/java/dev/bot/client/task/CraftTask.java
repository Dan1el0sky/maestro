package dev.bot.client.task;

import dev.bot.client.Items;
import dev.bot.core.Step;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;

/** Crafts one recipe by clicking items into the grid. */
public class CraftTask extends StationTask {
    private enum Phase {
        FILL, TAKE, CHECK
    }

    private final Step.Craft step;
    private Phase phase = Phase.FILL;
    private int before;

    public CraftTask(Step.Craft step, StationKeeper keeper) {
        super(step.recipe().needsTable() ? Station.TABLE : null, keeper);
        this.step = step;
    }

    @Override
    protected Status use() {
        return switch (phase) {
            case FILL -> fill();
            case TAKE -> take();
            case CHECK -> check();
        };
    }

    private void next(Phase next) {
        phase = next;
        progress();
    }

    private Status fill() {
        AbstractContainerMenu menu = Actions.player().containerMenu;
        boolean atTable = menu instanceof CraftingMenu;
        // slot numbers differ between the 2x2 grid in the inventory and a crafting table
        int gridSize = atTable ? 3 : 2;
        int firstCarried = atTable ? 10 : 9;
        for (int slot = 1; slot <= gridSize * gridSize; slot++) {
            if (menu.getSlot(slot).hasItem()) {
                Actions.click(slot, 0, ClickType.QUICK_MOVE);
                return Status.RUNNING;
            }
        }
        for (int i = 0; i < step.ingredients().size(); i++) {
            String ingredient = step.ingredients().get(i);
            if (ingredient.isEmpty()) {
                continue;
            }
            int row = i / step.recipe().width();
            int column = i % step.recipe().width();
            if (Actions.move(ingredient, 1, firstCarried, 1 + row * gridSize + column) < 1) {
                return fail("Ran out of " + ingredient + ".");
            }
        }
        next(Phase.TAKE);
        return Status.RUNNING;
    }

    private Status take() {
        ItemStack result = Actions.player().containerMenu.getSlot(0).getItem();
        if (!result.isEmpty() && Items.name(result).equals(step.recipe().output())) {
            before = Items.count(Actions.player(), step.recipe().output());
            Actions.click(0, 0, ClickType.QUICK_MOVE);
            next(Phase.CHECK);
        } else if (sinceProgress() > 40) {
            next(Phase.FILL);
        }
        return Status.RUNNING;
    }

    private Status check() {
        // give the server time to agree before moving on
        if (sinceProgress() < 3) {
            return Status.RUNNING;
        }
        if (Items.count(Actions.player(), step.recipe().output()) > before) {
            closeScreen();
            return Status.DONE;
        }
        return sinceProgress() > 40 ? fail("There was no room for " + step.recipe().output() + ".") : Status.RUNNING;
    }

    @Override
    public void cancel() {
        super.cancel();
        // closing also returns anything left in the grid to the inventory
        Actions.player().closeContainer();
    }

    @Override
    public String describe() {
        return "crafting " + step.recipe().output();
    }
}
