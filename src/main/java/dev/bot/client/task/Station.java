package dev.bot.client.task;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.BlastFurnaceMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.SmokerMenu;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** A block the bot works at: it can carry one, put it down and take it back. */
public enum Station {
    TABLE("crafting_table", Blocks.CRAFTING_TABLE, CraftingMenu.class, 7),
    FURNACE("furnace", Blocks.FURNACE, FurnaceMenu.class, 5),
    BLAST_FURNACE("blast_furnace", Blocks.BLAST_FURNACE, BlastFurnaceMenu.class, 5),
    SMOKER("smoker", Blocks.SMOKER, SmokerMenu.class, 5);

    public final String item;
    public final Block block;
    public final Class<? extends AbstractContainerMenu> menu;
    final int hotbarSlot;

    Station(String item, Block block, Class<? extends AbstractContainerMenu> menu, int hotbarSlot) {
        this.item = item;
        this.block = block;
        this.menu = menu;
        this.hotbarSlot = hotbarSlot;
    }

    /** The station that is placed with this item. */
    public static Station of(String item) {
        for (Station station : values()) {
            if (station.item.equals(item)) {
                return station;
            }
        }
        throw new IllegalArgumentException("not a station: " + item);
    }
}
