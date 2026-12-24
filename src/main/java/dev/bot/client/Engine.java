package dev.bot.client;

import baritone.api.BaritoneAPI;
import baritone.api.pathing.calc.IPath;
import baritone.api.pathing.path.IPathExecutor;
import baritone.api.utils.BetterBlockPos;
import dev.bot.client.task.Actions;
import dev.bot.client.task.CraftTask;
import dev.bot.client.task.GatherTask;
import dev.bot.client.task.GotoTask;
import dev.bot.client.task.PickUpTask;
import dev.bot.client.task.SmeltTask;
import dev.bot.client.task.Station;
import dev.bot.client.task.StationKeeper;
import dev.bot.client.task.StationTask;
import dev.bot.client.task.Task;
import dev.bot.core.CameraFollow;
import dev.bot.core.GatherSource;
import dev.bot.core.Gathering;
import dev.bot.core.PlanException;
import dev.bot.core.Planner;
import dev.bot.core.Step;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Carries out one order at a time. For "get" it plans, does the first step, and plans again,
 * so it always works from what is really in the inventory.
 */
public final class Engine {
    private static final Logger LOG = LoggerFactory.getLogger("bot");
    private static final int MAX_FAILURES = 3;
    /** With @settings grab far, heading further than this from a table or furnace takes it along. */
    private static final double GOING_FAR = 32;
    /** Climbing is slow, so heading this far above or below it counts as far too. */
    private static final int GOING_UP_OR_DOWN = 10;
    /** The view stays on the work this long, so that it does not swing back and forth between blocks. */
    private static final int WORK_PAUSE = 10;

    private final List<GatherSource> gathers = Gathering.defaults();
    private final StationKeeper stations = new StationKeeper();

    private String order;      // null when idle
    private String item;       // set for get orders
    private int count;
    private Planner planner;
    /** What the last search of the surroundings found. */
    private GameWorld world;
    private Task task;
    /** Tasks waiting their turn, for orders that are not planned step by step. */
    private final Deque<Task> queued = new ArrayDeque<>();
    private final CameraFollow camera = new CameraFollow();
    /** Ticks since a block was last broken or placed. */
    private int sinceWork = WORK_PAUSE;
    /** The routes the camera was last told about. */
    private IPath seenPath;
    private IPath seenAfter;
    private int failures;

    /** Told whenever a block is being broken or placed. */
    public void worked() {
        sinceWork = 0;
    }

    public boolean busy() {
        return order != null;
    }

    public String status() {
        if (order == null) {
            return "Idle.";
        }
        return order + (task == null ? ": thinking" : ": " + task.describe());
    }

    public void get(String wanted, int amount, GameRecipes.Book recipes) {
        planner = new Planner(recipes.crafting(), recipes.smelting(), gathers);
        item = wanted;
        count = amount;
        task = null;
        queued.clear();
        failures = 0;
        // check now, so an impossible order is refused straight away
        try {
            plan();
        } catch (PlanException e) {
            Chat.say(e.getMessage());
            item = null;
            return;
        }
        order = "get " + wanted + (amount > 1 ? " " + amount : "");
        Chat.say("Started: " + order);
    }

    public void walk(BlockPos target) {
        item = null;
        failures = 0;
        queued.clear();
        Actions.arrangeHotbar();
        for (Station station : Station.values()) {
            BlockPos pos = stations.placed(station);
            if (pos != null && PickUpTask.roomFor(station) && worthGoingBackFor(pos)
                    && (alwaysGrab() || isFarFrom(pos, target))) {
                queued.add(new PickUpTask(stations, station, pos));
            }
        }
        queued.add(new GotoTask(target));
        task = queued.poll();
        order = "goto " + target.getX() + " " + target.getY() + " " + target.getZ();
        Chat.say("Started: " + order);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
        }
        Actions.stopMoving();
        order = null;
        item = null;
        task = null;
        queued.clear();
    }

    /** Called when leaving a world. */
    public void forget() {
        order = null;
        item = null;
        task = null;
        queued.clear();
        stations.forgetAll();
    }

    public void tick(Minecraft client) {
        // while an order runs only the mod picks the tool: with Baritone picking too, they kept swapping
        BaritoneAPI.getSettings().assumeExternalAutoTool.value = order != null;
        if (order == null || client.player == null || client.level == null) {
            camera.reset();
            return;
        }
        // ticks still arrive on the pause screen, and would count against the time limits
        if (client.isPaused()) {
            return;
        }
        try {
            turnCamera(client.player);
            if (client.player.isDeadOrDying()) {
                Chat.say("You died. Stopped " + order + ".");
                stop();
                stations.forgetAll();
                return;
            }
            if (task == null && !chooseTask()) {
                return;
            }
            switch (task.tick()) {
                case RUNNING -> {
                }
                case DONE -> {
                    failures = 0;
                    task = queued.poll();
                    if (item == null && task == null) {
                        finish();
                    }
                }
                case FAILED -> {
                    LOG.warn("{}: {}", order, task.problem());
                    if (item == null || ++failures >= MAX_FAILURES) {
                        Chat.say(task.problem() + " Stopped " + order + ".");
                        stop();
                    } else {
                        // closes any screen it left open, before trying again
                        task.cancel();
                        task = null;
                    }
                }
            }
        } catch (PlanException e) {
            Chat.say(e.getMessage() + " Stopped " + order + ".");
            stop();
        } catch (RuntimeException e) {
            // never take the game down with us
            LOG.error("{} broke", order, e);
            Chat.say("Something broke (details in the log). Stopped " + order + ".");
            try {
                stop();
            } catch (RuntimeException again) {
                LOG.error("could not stop cleanly", again);
                order = null;
                item = null;
                task = null;
                queued.clear();
            }
        }
    }

    private void turnCamera(LocalPlayer player) {
        String mode = BotClient.SETTINGS.get("camera");
        // Baritone turns to each block it works on; with "free" it has to do that unseen
        BaritoneAPI.getSettings().blockFreeLook.value = mode.equals("free");
        // a water bucket only lands where the view points, so with "free" it has to get down another way
        BaritoneAPI.getSettings().allowWaterBucketFall.value = !mode.equals("free");

        var pathing = Actions.baritone().getPathingBehavior();
        IPathExecutor current = pathing.getCurrent();
        IPathExecutor next = pathing.getNext();
        // the view stays on the work a moment, unless the way on is plainly open
        boolean working = sinceWork < WORK_PAUSE && !(sinceWork >= 2 && wayIsOpen(player, current));
        sinceWork++;
        // in a long drop Baritone aims a water bucket, and needs the view left there until it has it back
        if (!mode.equals("follow") || working || dropping(current)) {
            camera.reset();
            return;
        }
        if (current == null) {
            return;
        }
        IPath path = current.getPath();
        IPath after = next == null ? null : next.getPath();
        boolean newRoute = path != seenPath || after != seenAfter;
        if (newRoute) {
            seenPath = path;
            seenAfter = after;
            List<CameraFollow.Point> route = new ArrayList<>();
            path.positions().forEach(p -> route.add(new CameraFollow.Point(p.x, p.z)));
            if (after != null) {
                after.positions().forEach(p -> route.add(new CameraFollow.Point(p.x, p.z)));
            }
            camera.route(route);
        }
        camera.at(current.getPosition()).ifPresent(heading -> {
            // turn the short way round; the mouse is free again straight afterwards
            float yaw = player.getYRot();
            player.setYRot(yaw + (float) CameraFollow.difference(yaw, heading));
            level(player);
        });
        // Baritone can leave the view aimed at a block it then gave up on
        if (newRoute) {
            level(player);
        }
    }

    /** Is the step being taken a drop too far to just fall? */
    private static boolean dropping(IPathExecutor current) {
        if (current == null) {
            return false;
        }
        List<BetterBlockPos> positions = current.getPath().positions();
        int at = current.getPosition();
        return at >= 0 && at + 1 < positions.size() && positions.get(at).y - positions.get(at + 1).y > 3;
    }

    /** Stops looking at the ground or the sky, without touching a view that is roughly level. */
    private static void level(LocalPlayer player) {
        if (Math.abs(player.getXRot()) > 30) {
            player.setXRot(10);
        }
    }

    /** Can the next two places on the route be walked into without breaking anything? */
    private static boolean wayIsOpen(LocalPlayer player, IPathExecutor current) {
        if (current == null) {
            return false;
        }
        List<BetterBlockPos> positions = current.getPath().positions();
        int at = current.getPosition();
        if (at < 0 || at + 2 >= positions.size()) {
            return false;
        }
        var level = player.level();
        for (BlockPos feet : positions.subList(at + 1, at + 3)) {
            for (BlockPos pos : List.of(new BlockPos(feet), feet.above())) {
                var shape = level.getBlockState(pos).getCollisionShape(level, pos);
                if (!shape.isEmpty() && shape.max(Direction.Axis.Y) > 0.6) {
                    return false;
                }
            }
        }
        return true;
    }

    private List<Step> plan() {
        var player = Minecraft.getInstance().player;
        world = GameWorld.scan(
                gathers.stream().flatMap(g -> g.blocks().stream()).toList(), stations);
        return planner.plan(item, count, Items.inventory(player), world);
    }

    /** Picks what to do next. Returns false when the order is finished. */
    private boolean chooseTask() {
        Actions.arrangeHotbar();
        List<Step> steps = plan();
        Step next = steps.isEmpty() ? null : steps.get(0);
        // take back our own table or furnace before leaving it, as @settings grab says
        for (Station station : Station.values()) {
            BlockPos pos = stations.placed(station);
            if (pos != null && PickUpTask.roomFor(station) && leavingBehind(next, pos)) {
                task = new PickUpTask(stations, station, pos);
                LOG.info("{}: next {}", order, task.describe());
                return true;
            }
        }
        if (next == null) {
            finish();
            return false;
        } else if (next instanceof Step.Craft craft) {
            task = new CraftTask(craft, stations);
        } else if (next instanceof Step.Smelt smelt) {
            task = new SmeltTask(smelt, stations);
        } else if (next instanceof Step.Gather gather) {
            String wanted = gather.source().item();
            // collect everything the whole plan needs of this in one trip
            int total = steps.stream()
                    .filter(s -> s instanceof Step.Gather g && g.source().item().equals(wanted))
                    .mapToInt(s -> ((Step.Gather) s).amount())
                    .sum();
            task = new GatherTask(gather.source(), Items.count(Minecraft.getInstance().player, wanted) + total);
        }
        LOG.info("{}: next {}", order, task.describe());
        return true;
    }

    private static boolean isFarFrom(BlockPos station, BlockPos target) {
        return !target.closerThan(station, GOING_FAR) || Math.abs(station.getY() - target.getY()) > GOING_UP_OR_DOWN;
    }

    /** False once it is so far away that making a new one is less work. */
    private static boolean worthGoingBackFor(BlockPos pos) {
        return pos.closerThan(Minecraft.getInstance().player.blockPosition(), StationTask.WORTH_WALKING_BACK);
    }

    private static boolean alwaysGrab() {
        return BotClient.SETTINGS.get("grab").equals("always");
    }

    /**
     * Is the next step about to take the bot away from the thing it put down at pos?
     * A next step of null means the order is finished.
     */
    private boolean leavingBehind(Step next, BlockPos pos) {
        if (!worthGoingBackFor(pos)) {
            return false;
        }
        if (next instanceof Step.Gather gather) {
            if (alwaysGrab()) {
                return true;
            }
            BlockPos target = world.nearestOf(gather.source().blocks());
            return target == null || isFarFrom(pos, target);
        }
        return next == null && alwaysGrab();
    }

    private void finish() {
        Actions.arrangeHotbar();
        Chat.say("Done: " + order);
        order = null;
        item = null;
        task = null;
    }
}
