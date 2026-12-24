package dev.bot.client;

import dev.bot.core.Recipe;
import dev.bot.core.SmeltRecipe;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.SmokingRecipe;

/**
 * Reads every crafting and furnace recipe from the single-player world, so nothing is typed in by hand.
 * (A normal server does not send its recipes to the game, hence single-player only.)
 */
public final class GameRecipes {
    private GameRecipes() {
    }

    public record Book(List<Recipe> crafting, List<SmeltRecipe> smelting) {
    }

    public static Book load(IntegratedServer server) {
        List<Recipe> recipes = new ArrayList<>();
        List<SmeltRecipe> smelting = new ArrayList<>();
        Set<String> blastable = new HashSet<>();
        Set<String> smokable = new HashSet<>();
        for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
            if (holder.value() instanceof BlastingRecipe blast) {
                blastable.add(Items.name(result(server, blast)));
            } else if (holder.value() instanceof SmokingRecipe smoke) {
                smokable.add(Items.name(result(server, smoke)));
            }
        }
        for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
            if (holder.value() instanceof ShapedRecipe shaped) {
                List<List<String>> slots = new ArrayList<>();
                for (Optional<Ingredient> square : shaped.getIngredients()) {
                    slots.add(square.map(GameRecipes::options).orElse(List.of()));
                }
                add(recipes, server, shaped, shaped.getWidth(), shaped.getHeight(), slots);
            } else if (holder.value() instanceof ShapelessRecipe shapeless) {
                List<List<String>> slots = new ArrayList<>();
                for (Ingredient ingredient : shapeless.placementInfo().ingredients()) {
                    slots.add(options(ingredient));
                }
                int size = slots.size() <= 4 ? 2 : 3;
                while (slots.size() < size * size) {
                    slots.add(List.of());
                }
                add(recipes, server, shapeless, size, size, slots);
            } else if (holder.value() instanceof SmeltingRecipe smelt) {
                ItemStack result = result(server, smelt);
                // smelting for nuggets melts down tools and armour, which may be ones you want
                if (!result.isEmpty() && !Items.name(result).endsWith("_nugget")) {
                    String output = Items.name(result);
                    String faster = blastable.contains(output) ? "blast_furnace"
                            : smokable.contains(output) ? "smoker" : "";
                    smelting.add(new SmeltRecipe(output, options(smelt.input()), faster));
                }
            }
        }
        return new Book(recipes, smelting);
    }

    private static ItemStack result(IntegratedServer server, AbstractCookingRecipe recipe) {
        return recipe.assemble(new SingleRecipeInput(ItemStack.EMPTY), server.registryAccess());
    }

    private static void add(List<Recipe> recipes, IntegratedServer server, CraftingRecipe recipe,
            int width, int height, List<List<String>> slots) {
        ItemStack result = recipe.assemble(CraftingInput.EMPTY, server.registryAccess());
        if (!result.isEmpty()) {
            recipes.add(new Recipe(Items.name(result), result.getCount(), width, height, slots));
        }
    }

    @SuppressWarnings("deprecation")
    private static List<String> options(Ingredient ingredient) {
        return ingredient.items().map(item -> Items.name(item.value())).toList();
    }
}
