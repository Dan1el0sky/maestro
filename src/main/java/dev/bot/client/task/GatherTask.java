package dev.bot.client.task;

import baritone.api.BaritoneAPI;
import baritone.api.utils.BlockOptionalMetaLookup;
import dev.bot.client.GameWorld;
import dev.bot.client.Items;
import dev.bot.core.GatherSource;
import dev.bot.core.Gathering;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/** Lets Baritone dig until enough has been collected. Explores when there is none around. */
public class GatherTask extends Task {
    private static final int GIVE_UP_AFTER = 20 * 180;
    /** Blocks that are all over the place, where any one will do. */
    private static final Set<String> EVERYWHERE = Set.of(
            "dirt", "sand", "red_sand", "gravel", "cobblestone", "cobbled_deepslate", "netherrack");

    private final GatherSource source;
    private final int target;
    private int ticks;
    private int lastCount;
    private int lastProgress;
    private int idle;
    private boolean started;
    private boolean exploring;
    /** The block Baritone could not get to, and where the bot was then. */
    private BlockPos gaveUpOn;
    private BlockPos gaveUpAt;

    public GatherTask(GatherSource source, int target) {
        this.source = source;
        this.target = target;
    }

    @Override
    public Status tick() {
        ticks++;
        int count = Items.count(Actions.player(), source.item());
        if (count >= target) {
            Actions.stopMoving();
            return Status.DONE;
        }
        if (count > lastCount) {
            lastCount = count;
            lastProgress = ticks;
        }
        if (ticks - lastProgress > GIVE_UP_AFTER) {
            return fail("Couldn't find any more " + source.item() + ".");
        }
        if (source.pickaxeTier() > 0 && !hasPickaxe()) {
            // it broke: stop here so the planner can make another one
            Actions.stopMoving();
            return Status.DONE;
        }
        var inventory = Actions.player().getInventory();
        // room for what drops (cobblestone), which is not always the block that is dug (stone)
        if (inventory.getSlotWithRemainingSpace(Items.stack(source.item())) < 0 && inventory.getFreeSlot() < 0) {
            return fail("The inventory is full.");
        }

        var mine = Actions.baritone().getMineProcess();
        if (!started) {
            started = true;
            mine();
            return Status.RUNNING;
        }
        if (mine.isActive()) {
            idle = 0;
            return Status.RUNNING;
        }
        if (exploring) {
            if (ticks % 40 == 0) {
                BlockPos seen = nearest();
                // not straight back to one it could not reach, unless it has come at it from elsewhere
                if (seen != null && (!seen.equals(gaveUpOn)
                        || !Actions.player().blockPosition().closerThan(gaveUpAt, 32))) {
                    Actions.stopMoving();
                    exploring = false;
                    mine();
                }
            }
        } else if (++idle > 30) {
            // Baritone gave up: walk somewhere new and look again
            var here = Actions.player().blockPosition();
            gaveUpOn = nearest();
            gaveUpAt = here;
            exploring = true;
            // at whatever height it is: by default Baritone pulls towards 64
            BaritoneAPI.getSettings().exploreMaintainY.value = -1;
            Actions.baritone().getExploreProcess().explore(here.getX(), here.getZ());
        }
        return Status.RUNNING;
    }

    private BlockPos nearest() {
        return GameWorld.scan(source.blocks(), Set.of()).nearestOf(source.blocks());
    }

    /** Is it walking about because none of what it wants can be had from here? */
    public boolean exploring() {
        return exploring;
    }

    public String item() {
        return source.item();
    }

    /** Tells Baritone how many to get, so that it stops there instead of looking for more. */
    private void mine() {
        // Baritone counts the block itself as well as what it drops (stone as well as cobblestone),
        // so ask for what it already counts plus what is still missing
        var wanted = new BlockOptionalMetaLookup(blocks());
        int counted = Actions.player().getInventory().getNonEquipmentItems().stream()
                .filter(wanted::has)
                .mapToInt(ItemStack::getCount)
                .sum();
        int missing = target - Items.count(Actions.player(), source.item());
        // Baritone boxes and weighs every target it keeps, which lags for blocks that are everywhere.
        // Ores and logs keep its usual 64: its search takes the first it finds, not the nearest,
        // so a short list could pass over a closer one.
        BaritoneAPI.getSettings().mineMaxOreLocationsCount.value = EVERYWHERE.contains(source.item()) ? 16 : 64;
        // With nothing in sight Baritone would dig down to diamond height to look. That suits ores;
        // for trees, sand and the like this walks about on the surface instead.
        BaritoneAPI.getSettings().exploreForBlocks.value = source.pickaxeTier() > 0;
        Actions.baritone().getMineProcess().mine(counted + missing, blocks());
    }

    private Block[] blocks() {
        return source.blocks().stream().map(GameWorld::block).toArray(Block[]::new);
    }

    private boolean hasPickaxe() {
        var inventory = Items.inventory(Actions.player());
        return Gathering.PICKAXES.entrySet().stream()
                .anyMatch(e -> e.getValue() >= source.pickaxeTier() && inventory.containsKey(e.getKey()));
    }

    @Override
    public String describe() {
        return (exploring ? "looking for " : "gathering ") + source.item()
                + " (" + Items.count(Actions.player(), source.item()) + "/" + target + ")";
    }
}
