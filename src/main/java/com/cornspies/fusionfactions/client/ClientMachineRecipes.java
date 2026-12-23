package com.cornspies.fusionfactions.client;

import java.util.List;

import com.cornspies.fusionfactions.industry.Machine;
import com.cornspies.fusionfactions.industry.MachineRecipe;

import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeMap;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

// The machine recipes the server sent (ModRecipes.sendToClients), for the machines' recipe lists (D87) and for recipe
// viewers. JEI starts after this event (it listens with the lowest priority), so the recipes are here by the time our
// plugin asks for them.
public final class ClientMachineRecipes {
    private static RecipeMap recipes = RecipeMap.EMPTY;

    public static void onRecipesReceived(RecipesReceivedEvent event) {
        recipes = event.getRecipeMap();
    }

    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        recipes = RecipeMap.EMPTY;
    }

    public static List<RecipeHolder<MachineRecipe>> of(Machine machine) {
        return MachineRecipe.list(recipes, machine);
    }

    // The items that fit an ingredient, in the amount it takes. Ingredient.items() is deprecated in favour of SlotDisplay,
    // which has no count.
    @SuppressWarnings("deprecation")
    public static List<ItemStack> stacks(SizedIngredient input) {
        return input.ingredient().items().map(item -> new ItemStack(item, input.count())).toList();
    }

    // One of them, a different one every second.
    public static ItemStack example(SizedIngredient input) {
        List<ItemStack> stacks = stacks(input);
        return stacks.isEmpty() ? ItemStack.EMPTY : stacks.get((int) (Util.getMillis() / 1000 % stacks.size()));
    }

    private ClientMachineRecipes() {
    }
}
