package com.cornspies.fusionfactions.crafting;

import java.util.List;

import com.cornspies.fusionfactions.registry.ModDataComponents;
import com.cornspies.fusionfactions.weapon.WeaponItem;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.NormalCraftingRecipe;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.level.Level;

// Builds a gun from another gun (pistol to auto pistol to SMG): a shapeless recipe whose result keeps what the old gun
// had, its upgrade parts and its name, but not its rounds. New guns come loaded.
public class WeaponUpgradeRecipe extends NormalCraftingRecipe {
    public static final MapCodec<WeaponUpgradeRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Recipe.CommonInfo.MAP_CODEC.forGetter(recipe -> recipe.commonInfo),
            CraftingRecipe.CraftingBookInfo.MAP_CODEC.forGetter(recipe -> recipe.bookInfo),
            ItemStackTemplate.CODEC.fieldOf("result").forGetter(recipe -> recipe.result),
            Ingredient.CODEC.listOf(1, 9).fieldOf("ingredients").forGetter(recipe -> recipe.ingredients)).apply(instance, WeaponUpgradeRecipe::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, WeaponUpgradeRecipe> STREAM_CODEC = StreamCodec.composite(
            Recipe.CommonInfo.STREAM_CODEC, recipe -> recipe.commonInfo,
            CraftingRecipe.CraftingBookInfo.STREAM_CODEC, recipe -> recipe.bookInfo,
            ItemStackTemplate.STREAM_CODEC, recipe -> recipe.result,
            Ingredient.CONTENTS_STREAM_CODEC.apply(ByteBufCodecs.list()), recipe -> recipe.ingredients,
            WeaponUpgradeRecipe::new);
    public static final RecipeSerializer<WeaponUpgradeRecipe> SERIALIZER = new RecipeSerializer<>(CODEC, STREAM_CODEC);

    private final ItemStackTemplate result;
    private final List<Ingredient> ingredients;
    // Does the matching.
    private final ShapelessRecipe shapeless;

    public WeaponUpgradeRecipe(Recipe.CommonInfo commonInfo, CraftingRecipe.CraftingBookInfo bookInfo, ItemStackTemplate result, List<Ingredient> ingredients) {
        super(commonInfo, bookInfo);
        this.result = result;
        this.ingredients = ingredients;
        this.shapeless = new ShapelessRecipe(commonInfo, bookInfo, result, ingredients);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return this.shapeless.matches(input, level);
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        for (ItemStack stack : input.items()) {
            if (stack.getItem() instanceof WeaponItem) {
                DataComponentPatch kept = stack.getComponentsPatch().forget(type -> type == ModDataComponents.AMMO.get()
                        || type == ModDataComponents.RELOAD.get() || type == ModDataComponents.NEXT_SHOT.get());
                return this.result.apply(this.result.count(), kept);
            }
        }
        return this.shapeless.assemble(input);
    }

    @Override
    protected PlacementInfo createPlacementInfo() {
        return this.shapeless.placementInfo();
    }

    @Override
    public List<RecipeDisplay> display() {
        return this.shapeless.display();
    }

    @Override
    public RecipeSerializer<WeaponUpgradeRecipe> getSerializer() {
        return SERIALIZER;
    }
}
