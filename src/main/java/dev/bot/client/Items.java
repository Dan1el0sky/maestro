package dev.bot.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.BlockItem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Item names and inventory counting. Names are the game's own, without "minecraft:". */
public final class Items {
    private Items() {
    }

    public static String name(Item item) {
        Identifier id = BuiltInRegistries.ITEM.getKey(item);
        return id.getNamespace().equals("minecraft") ? id.getPath() : id.toString();
    }

    public static String name(ItemStack stack) {
        return name(stack.getItem());
    }

    /** One of the named item. */
    public static ItemStack stack(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(name)));
    }

    /** Tools, food, ores, shulker boxes and the like, which are never thrown away. */
    public static boolean precious(String name) {
        ItemStack stack = stack(name);
        return stack.isDamageableItem() || stack.has(DataComponents.FOOD) || name.endsWith("_ore")
                || name.equals("ancient_debris") || name.endsWith("shulker_box")
                || name.equals("crafting_table") || name.endsWith("furnace") || name.equals("smoker");
    }

    public static boolean isBlock(String name) {
        return stack(name).getItem() instanceof BlockItem;
    }

    public static boolean exists(String name) {
        Identifier id = Identifier.tryParse(name);
        return id != null && BuiltInRegistries.ITEM.containsKey(id);
    }

    public static List<String> allNames() {
        return BuiltInRegistries.ITEM.keySet().stream()
                .map(id -> id.getNamespace().equals("minecraft") ? id.getPath() : id.toString())
                .filter(n -> !n.equals("air"))
                .toList();
    }

    /** Everything carried: hotbar, main inventory and off hand. */
    public static Map<String, Integer> inventory(LocalPlayer player) {
        Map<String, Integer> counts = new HashMap<>();
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty()) {
                counts.merge(name(stack), stack.getCount(), Integer::sum);
            }
        }
        return counts;
    }

    public static int count(LocalPlayer player, String item) {
        return inventory(player).getOrDefault(item, 0);
    }
}
