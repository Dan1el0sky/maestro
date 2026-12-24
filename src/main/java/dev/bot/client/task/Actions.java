package dev.bot.client.task;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import dev.bot.core.Hotbar;
import java.util.Map;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Small things the player can do, shared by the tasks. */
public final class Actions {
    private Actions() {
    }

    public static Minecraft client() {
        return Minecraft.getInstance();
    }

    public static LocalPlayer player() {
        return client().player;
    }

    public static IBaritone baritone() {
        return BaritoneAPI.getProvider().getPrimaryBaritone();
    }

    public static void stopMoving() {
        baritone().getPathingBehavior().cancelEverything();
    }

    public static void click(int slot, int button, ClickType type) {
        client().gameMode.handleInventoryMouseClick(player().containerMenu.containerId, slot, button, type, player());
    }

    /** Right-clicks one face of a block with whatever is in the main hand. */
    public static void useOn(BlockPos pos, Direction face) {
        // no need to turn to it: the server only checks that it is within reach
        Vec3 point = Vec3.atCenterOf(pos).relative(face, 0.5);
        client().gameMode.useItemOn(player(), InteractionHand.MAIN_HAND, new BlockHitResult(point, face, pos, false));
        player().swing(InteractionHand.MAIN_HAND);
    }

    /**
     * Moves items into one square of the open screen by clicking, the way a player would.
     *
     * @param firstCarried the screen's slot number where your own 36 slots begin
     * @return how many were moved
     */
    public static int move(String item, int count, int firstCarried, int target) {
        int moved = 0;
        for (int slot = firstCarried; slot < firstCarried + 36 && moved < count; slot++) {
            ItemStack stack = player().containerMenu.getSlot(slot).getItem();
            if (stack.isEmpty() || !dev.bot.client.Items.name(stack).equals(item)) {
                continue;
            }
            int here = Math.min(count - moved, stack.getCount());
            // pick up the stack, drop one at a time, put the rest back
            click(slot, 0, ClickType.PICKUP);
            for (int i = 0; i < here; i++) {
                click(target, 1, ClickType.PICKUP);
            }
            click(slot, 0, ClickType.PICKUP);
            moved += here;
        }
        return moved;
    }

    /**
     * Sorts the best tools into the first hotbar slots. That also puts them where Baritone looks
     * while digging its way somewhere. With no tool for a block it digs by hand.
     */
    public static void arrangeHotbar() {
        if (player().containerMenu != player().inventoryMenu) {
            return;
        }
        // one swap at a time, looking again after each, since a swap moves two items
        for (int target = 0; target < 5; target++) {
            List<Integer> wanted = Hotbar.layout(carried());
            if (target >= wanted.size()) {
                break;
            }
            int from = wanted.get(target);
            if (from != target) {
                // the screen numbers the hotbar after the rest of the inventory
                click(from < 9 ? 36 + from : from, target, ClickType.SWAP);
            }
        }
        // shift-click the spares back into the inventory
        for (int slot : Hotbar.spares(carried())) {
            click(36 + slot, 0, ClickType.QUICK_MOVE);
        }
    }

    /** Drops this many of each item behind the player, so that walking on does not pick them up. */
    public static void throwAway(Map<String, Integer> amounts) {
        if (amounts.isEmpty() || player().containerMenu != player().inventoryMenu) {
            return;
        }
        Map<String, Integer> left = new HashMap<>(amounts);
        // only the server is told to turn round, so your view stays where it is
        face(player().getYRot() + 180, 0);
        // the back of the inventory first, leaving the hotbar as it is for as long as possible
        for (int slot = 35; slot >= 0; slot--) {
            ItemStack stack = player().getInventory().getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            String name = dev.bot.client.Items.name(stack);
            int count = stack.getCount();
            int wanted = Math.min(left.getOrDefault(name, 0), count);
            if (wanted == 0) {
                continue;
            }
            left.merge(name, -wanted, Integer::sum);
            // the screen numbers the hotbar after the rest of the inventory
            int shown = slot < 9 ? 36 + slot : slot;
            if (wanted == count) {
                click(shown, 1, ClickType.THROW);
            } else {
                for (int i = 0; i < wanted; i++) {
                    click(shown, 0, ClickType.THROW);
                }
            }
        }
        face(player().getYRot(), player().getXRot());
    }

    private static void face(float yaw, float pitch) {
        player().connection.send(new ServerboundMovePlayerPacket.Rot(
                yaw, pitch, player().onGround(), player().horizontalCollision));
    }

    /** Item names by inventory slot, hotbar first, "" for empty. */
    private static List<String> carried() {
        var inventory = player().getInventory();
        List<String> carried = new ArrayList<>();
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = inventory.getItem(slot);
            carried.add(stack.isEmpty() ? "" : dev.bot.client.Items.name(stack));
        }
        return carried;
    }

    /**
     * Holds the fastest tool in the hotbar for this block. If no tool helps, holds something that
     * cannot wear out, so that a pickaxe is not used up on dirt.
     */
    public static void holdToolFor(BlockPos pos) {
        var inventory = player().getInventory();
        var state = client().level.getBlockState(pos);
        int best = -1;
        float bestSpeed = 1; // the speed of a bare hand
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inventory.getItem(slot);
            boolean sword = dev.bot.client.Items.name(stack).endsWith("_sword");
            if (sword || state.requiresCorrectToolForDrops() && !stack.isCorrectToolForDrops(state)) {
                continue;
            }
            if (stack.getDestroySpeed(state) > bestSpeed) {
                best = slot;
                bestSpeed = stack.getDestroySpeed(state);
            }
        }
        if (best < 0) {
            // by hand: an empty slot if there is one, and rather not a table or furnace
            best = inventory.getSelectedSlot();
            for (int slot = 0; slot < 9; slot++) {
                if (asHand(inventory.getItem(slot)) < asHand(inventory.getItem(best))) {
                    best = slot;
                }
            }
        }
        inventory.setSelectedSlot(best);
    }

    /** How poorly something does as a bare hand, lowest being best. Tools are worst, as they wear out. */
    private static int asHand(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        if (stack.isDamageableItem()) {
            return 3;
        }
        String name = dev.bot.client.Items.name(stack);
        if (name.endsWith("bucket")) {
            return 2;
        }
        return Arrays.stream(Station.values()).anyMatch(station -> station.item.equals(name)) ? 2 : 1;
    }

    /**
     * Makes sure an item is in the hotbar and held. Only works while no chest or table is open.
     *
     * @return false if it is not carried or cannot be moved right now
     */
    public static boolean hold(Predicate<ItemStack> wanted, int sparehotbarSlot) {
        var inventory = player().getInventory();
        for (int slot = 0; slot < 9; slot++) {
            if (wanted.test(inventory.getItem(slot))) {
                inventory.setSelectedSlot(slot);
                return true;
            }
        }
        if (player().containerMenu != player().inventoryMenu) {
            return false;
        }
        for (int slot = 9; slot < 36; slot++) {
            if (wanted.test(inventory.getItem(slot))) {
                click(slot, sparehotbarSlot, ClickType.SWAP);
                inventory.setSelectedSlot(sparehotbarSlot);
                return true;
            }
        }
        return false;
    }
}
