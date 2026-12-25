package com.cornspies.fusionfactions.industry;

import java.util.Comparator;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.registry.ModRecipes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

// A machine recipe (DESIGN.md §6b.4): shapeless inputs with counts, in any of the machine's input slots and nothing else,
// make one result in a number of ticks, at an FE cost per tick. A datapack can add or replace them:
// {"type": "fusionfactions:assembling", "inputs": [{"ingredient": "#c:leathers", "count": 2}, {"ingredient": "#c:ingots/iron", "count": 1}],
//  "result": {"id": "fusionfactions:grip"}, "ticks": 100, "energy_per_tick": 40}
public final class MachineRecipe implements Recipe<MachineRecipeInput> {
    private final Machine machine;
    private final List<SizedIngredient> inputs;
    private final ItemStackTemplate result;
    private final int ticks;
    private final int energyPerTick;

    public MachineRecipe(Machine machine, List<SizedIngredient> inputs, ItemStackTemplate result, int ticks, int energyPerTick) {
        this.machine = machine;
        this.inputs = List.copyOf(inputs);
        this.result = result;
        this.ticks = ticks;
        this.energyPerTick = energyPerTick;
    }

    public static MapCodec<MachineRecipe> codec(Machine machine) {
        return RecordCodecBuilder.mapCodec(i -> i.group(
                SizedIngredient.NESTED_CODEC.listOf(1, machine.inputCount()).fieldOf("inputs").forGetter(MachineRecipe::inputs),
                ItemStackTemplate.CODEC.fieldOf("result").forGetter(MachineRecipe::result),
                ExtraCodecs.POSITIVE_INT.optionalFieldOf("ticks", machine.defaultTicks()).forGetter(MachineRecipe::ticks),
                Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("energy_per_tick", machine.defaultEnergy()).forGetter(MachineRecipe::energyPerTick))
                .apply(i, (inputs, result, ticks, energy) -> new MachineRecipe(machine, inputs, result, ticks, energy)));
    }

    public static StreamCodec<RegistryFriendlyByteBuf, MachineRecipe> streamCodec(Machine machine) {
        return StreamCodec.composite(
                SizedIngredient.STREAM_CODEC.apply(ByteBufCodecs.list()), MachineRecipe::inputs,
                ItemStackTemplate.STREAM_CODEC, MachineRecipe::result,
                ByteBufCodecs.VAR_INT, MachineRecipe::ticks,
                ByteBufCodecs.VAR_INT, MachineRecipe::energyPerTick,
                (inputs, result, ticks, energy) -> new MachineRecipe(machine, inputs, result, ticks, energy));
    }

    public Machine machine() {
        return this.machine;
    }

    public List<SizedIngredient> inputs() {
        return this.inputs;
    }

    public ItemStackTemplate result() {
        return this.result;
    }

    public int ticks() {
        return this.ticks;
    }

    public int energyPerTick() {
        return this.energyPerTick;
    }

    // A machine's recipes in the order players choose from: by result, in the order the items were registered. It's the
    // same on the server and on its clients (ModRecipes.sendToClients), so a recipe's place in it says which one is meant.
    public static List<RecipeHolder<MachineRecipe>> list(RecipeMap recipes, Machine machine) {
        return recipes.byType(ModRecipes.type(machine)).stream()
                .sorted(Comparator.<RecipeHolder<MachineRecipe>>comparingInt(holder -> Item.getId(holder.value().result().item().value()))
                        .thenComparing(holder -> holder.id().identifier()))
                .toList();
    }

    // The input that takes this item, -1 if none does.
    public int inputFor(ItemStack stack) {
        for (int i = 0; i < this.inputs.size(); i++) {
            if (this.inputs.get(i).ingredient().test(stack)) {
                return i;
            }
        }
        return -1;
    }

    // For each input slot, the recipe input that takes its items (-1 for empty slots): each input claims the slots
    // holding what it accepts, so two inputs never share a slot. Null if the slots don't hold enough of every input, or
    // hold something the recipe doesn't use, unless other items may be there.
    public int @Nullable [] claim(MachineRecipeInput input, boolean othersAllowed) {
        int[] claimedBy = new int[input.size()];
        java.util.Arrays.fill(claimedBy, -1);
        for (int i = 0; i < this.inputs.size(); i++) {
            SizedIngredient ingredient = this.inputs.get(i);
            int found = 0;
            for (int slot = 0; slot < input.size(); slot++) {
                ItemStack stack = input.getItem(slot);
                if (claimedBy[slot] < 0 && !stack.isEmpty() && ingredient.ingredient().test(stack)) {
                    claimedBy[slot] = i;
                    found += stack.getCount();
                }
            }
            if (found < ingredient.count()) {
                return null;
            }
        }
        // Items the recipe doesn't use mean it's not this recipe: an airframe, fuel and a chip with TNT and a battery make guided
        // rockets, not interceptor rockets plus leftovers.
        for (int slot = 0; slot < input.size() && !othersAllowed; slot++) {
            if (claimedBy[slot] < 0 && !input.getItem(slot).isEmpty()) {
                return null;
            }
        }
        return claimedBy;
    }

    @Override
    public boolean matches(MachineRecipeInput input, Level level) {
        return this.claim(input, false) != null;
    }

    @Override
    public ItemStack assemble(MachineRecipeInput input) {
        return this.result.create();
    }

    // Not for the recipe book. Without this the server warns about every machine recipe when it starts, as if they were broken.
    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public boolean showNotification() {
        return false;
    }

    @Override
    public String group() {
        return "";
    }

    @Override
    public RecipeSerializer<MachineRecipe> getSerializer() {
        return ModRecipes.serializer(this.machine);
    }

    @Override
    public RecipeType<MachineRecipe> getType() {
        return ModRecipes.type(this.machine);
    }

    @Override
    public PlacementInfo placementInfo() {
        return PlacementInfo.NOT_PLACEABLE;
    }

    @Override
    public RecipeBookCategory recipeBookCategory() {
        return ModRecipes.BOOK_CATEGORY.get();
    }
}
