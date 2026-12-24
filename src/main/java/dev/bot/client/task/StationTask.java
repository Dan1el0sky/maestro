package dev.bot.client.task;

import baritone.api.pathing.goals.GoalGetToBlock;
import dev.bot.client.GameWorld;
import dev.bot.client.Items;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A task done at a crafting table or furnace. This part finds or places one, walks up and opens
 * it; the subclass then does the work in {@link #use()}.
 */
public abstract class StationTask extends Task {
    private static final double REACH = 4;
    private static final double USE_OWN_BEYOND = 6;
    /** Further than this, making a new one is less work than walking back. */
    public static final double WORTH_WALKING_BACK = 64;

    /** Null when the 2x2 grid in the inventory is enough. */
    protected final Station station;
    protected final StationKeeper keeper;

    private BlockPos pos;
    private BlockPos placing;
    private BlockPos clearing;
    private BlockPos lastFeet;
    private boolean walking;
    private boolean open;
    private boolean clicked;
    private int ticks;
    private int clickedAt = -10;
    private int lastProgress;

    protected StationTask(Station station, StationKeeper keeper) {
        this.station = station;
        this.keeper = keeper;
    }

    /** One small piece of the work, with the right screen open. */
    protected abstract Status use();

    @Override
    public final Status tick() {
        ticks++;
        if (sinceProgress() > 20 * 40) {
            // or the next attempt would start with the wrong screen still open
            if (clicked) {
                closeScreen();
            }
            return fail("Got stuck " + describe() + ".");
        }
        if (open && menuIsRight()) {
            return use();
        }
        if (open) {
            // you closed it: leave a couple of seconds, to type @stop for instance
            clickedAt = ticks + 30;
        }
        open = false;
        return openStation();
    }

    protected void progress() {
        lastProgress = ticks;
    }

    protected int sinceProgress() {
        return ticks - lastProgress;
    }

    protected boolean menuIsRight() {
        var player = Actions.player();
        return station == null ? player.containerMenu == player.inventoryMenu
                : station.menu.isInstance(player.containerMenu);
    }

    protected boolean isOwn() {
        return pos != null && pos.equals(keeper.placed(station));
    }

    /** Closes the screen and picks a different block next time. */
    protected void avoidThisOne() {
        keeper.leaveAlone(pos);
        Actions.player().closeContainer();
        pos = null;
        open = false;
    }

    protected void closeScreen() {
        var player = Actions.player();
        if (player.containerMenu != player.inventoryMenu) {
            player.closeContainer();
        }
    }

    private Status openStation() {
        var player = Actions.player();
        if (menuIsRight()) {
            open = true;
            progress();
            return Status.RUNNING;
        }
        if (player.containerMenu != player.inventoryMenu) {
            // if our own click just opened the wrong thing, close it; otherwise it is yours to close
            if (clicked && ticks - clickedAt < 20) {
                closeScreen();
            }
            return Status.RUNNING;
        }
        if (Actions.client().screen != null && !menuIsRight()) {
            // chat or a menu of yours is open: a click now would replace it
            progress();
            return Status.RUNNING;
        }
        if (clearing != null) {
            if (Actions.baritone().getBuilderProcess().isActive()) {
                return Status.RUNNING;
            }
            clearing = null;
        }
        // Note our own block first: it shows up at once, and the search below would
        // otherwise find it and treat it as someone else's.
        if (placing != null && Actions.client().level.getBlockState(placing).is(station.block)) {
            keeper.set(station, placing);
            pos = placing;
            placing = null;
        }
        if (pos == null || !Actions.client().level.getBlockState(pos).is(station.block)) {
            pos = choose();
            if (pos == null) {
                return place();
            }
        }
        if (player.getEyePosition().distanceTo(Vec3.atCenterOf(pos)) > REACH) {
            var goal = Actions.baritone().getCustomGoalProcess();
            if (!walking || !goal.isActive()) {
                walking = true;
                goal.setGoalAndPath(new GoalGetToBlock(pos));
            }
            // walking back can take a while: only count it as stuck when standing still
            if (!player.blockPosition().equals(lastFeet)) {
                lastFeet = player.blockPosition();
                progress();
            }
            return Status.RUNNING;
        }
        Actions.stopMoving();
        // right away, then again if the screen has not opened after half a second
        if (ticks - clickedAt >= 10) {
            clickedAt = ticks;
            clicked = true;
            // an empty hand avoids placing a block against it by accident
            holdNothing();
            Actions.useOn(pos, Direction.UP);
        }
        return Status.RUNNING;
    }

    /** The block to use, or null if the bot should put down the one it carries. */
    private BlockPos choose() {
        BlockPos own = keeper.placed(station);
        if (own != null && own.closerThan(Actions.player().blockPosition(), WORTH_WALKING_BACK)) {
            return own;
        }
        BlockPos other = GameWorld.scan(java.util.List.of(), keeper.leftAlone()).nearest(station);
        boolean carrying = Items.count(Actions.player(), station.item) > 0;
        if (other != null && carrying
                && Math.sqrt(other.distSqr(Actions.player().blockPosition())) > USE_OWN_BEYOND) {
            return null;
        }
        return other;
    }

    private Status place() {
        var level = Actions.client().level;
        var player = Actions.player();
        if (Items.count(player, station.item) == 0) {
            // wait a moment for the server to confirm the placement
            return sinceProgress() > 40 ? fail("There is no " + station.item + " to place.") : Status.RUNNING;
        }
        Actions.stopMoving();
        if (!Actions.hold(stack -> Items.name(stack).equals(station.item), station.hotbarSlot)) {
            return Status.RUNNING;
        }
        if (ticks - clickedAt < 5) {
            return Status.RUNNING;
        }
        BlockPos spot = findSpot();
        if (spot != null) {
            clickedAt = ticks;
            clicked = true;
            placing = spot;
            Actions.useOn(spot.below(), Direction.UP);
            // so that opening it is not held up by the click that placed it
            clickedAt = ticks - 8;
        } else {
            // boxed in: dig out a space next to the player
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos beside = player.blockPosition().relative(side);
                if (level.getBlockState(beside.below()).isFaceSturdy(level, beside.below(), Direction.UP)
                        && level.getFluidState(beside).isEmpty() && !opensAScreen(beside)) {
                    clearing = beside;
                    Actions.baritone().getBuilderProcess().clearArea(beside, beside);
                    break;
                }
            }
        }
        return Status.RUNNING;
    }

    private BlockPos findSpot() {
        var level = Actions.client().level;
        var player = Actions.player();
        BlockPos feet = player.blockPosition();
        BlockPos best = null;
        for (BlockPos spot : BlockPos.betweenClosed(feet.offset(-2, -1, -2), feet.offset(2, 1, 2))) {
            var state = level.getBlockState(spot);
            if (!state.canBeReplaced() || !state.getFluidState().isEmpty()
                    || !level.getBlockState(spot.below()).isFaceSturdy(level, spot.below(), Direction.UP)
                    // clicking a furnace or chest opens it instead of putting something on top
                    || opensAScreen(spot.below())
                    || player.getBoundingBox().intersects(new AABB(spot))
                    || player.getEyePosition().distanceTo(Vec3.atCenterOf(spot)) > REACH) {
                continue;
            }
            if (best == null || spot.distSqr(feet) < best.distSqr(feet)) {
                best = spot.immutable();
            }
        }
        return best;
    }

    private static boolean opensAScreen(BlockPos pos) {
        var level = Actions.client().level;
        return level.getBlockState(pos).getMenuProvider(level, pos) != null;
    }

    private void holdNothing() {
        var inventory = Actions.player().getInventory();
        for (int slot = 0; slot < 9; slot++) {
            if (inventory.getItem(slot).isEmpty()) {
                inventory.setSelectedSlot(slot);
                return;
            }
        }
    }
}
