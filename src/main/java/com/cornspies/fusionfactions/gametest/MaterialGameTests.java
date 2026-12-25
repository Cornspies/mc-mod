package com.cornspies.fusionfactions.gametest;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.industry.MachineRecipe;
import com.cornspies.fusionfactions.registry.ModChemicals;
import com.cornspies.fusionfactions.registry.ModItems;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalIds;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.ChemicalStackTemplate;
import mekanism.api.recipes.ItemStackToChemicalRecipe;
import mekanism.api.recipes.ItemStackToItemStackRecipe;
import mekanism.api.recipes.MekanismRecipe;
import mekanism.common.recipe.MekanismRecipeType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismFluids;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.base.TileEntityMekanism;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.item.ItemResource;

// The part of the material chain that runs through Mekanism's machines (D92). Its machines silently take the first recipe that
// fits, so these tests also notice when an update of Mekanism brings a recipe of its own for one of our materials. Registered by
// MachineGameTests.
public final class MaterialGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> TESTS = List.of(
            TEST_FUNCTIONS.register("lithium_comes_from_ore", () -> MaterialGameTests::lithiumComesFromOre),
            TEST_FUNCTIONS.register("mekanism_makes_materials", () -> MaterialGameTests::mekanismMakesMaterials),
            TEST_FUNCTIONS.register("infuser_makes_rocket_fuel", () -> MaterialGameTests::infuserMakesRocketFuel),
            TEST_FUNCTIONS.register("gunpowder_from_niter", () -> MaterialGameTests::gunpowderFromNiter),
            TEST_FUNCTIONS.register("ores_smelt_into_ours", () -> MaterialGameTests::oresSmeltIntoOurs),
            TEST_FUNCTIONS.register("contested_ores_stay_ours", () -> MaterialGameTests::contestedOresStayOurs),
            TEST_FUNCTIONS.register("gregtech_materials_fit", () -> MaterialGameTests::gregTechMaterialsFit));

    private static ChemicalStack chemical(GameTestHelper helper, ResourceKey<Chemical> chemical, int amount) {
        return new ChemicalStack(helper.getLevel().registryAccess().getOrThrow(chemical), amount);
    }

    // One result, the one we want: neither nothing nor a choice.
    private static void expect(GameTestHelper helper, Stream<ItemStack> results, String from, ItemLike item, int count) {
        List<ItemStack> made = results.toList();
        helper.assertTrue(made.size() == 1 && made.getFirst().is(item.asItem()) && made.getFirst().getCount() == count,
                from + " should make " + count + " " + item.asItem() + ", not " + made);
    }

    private static void process(GameTestHelper helper, List<? extends RecipeHolder<? extends ItemStackToItemStackRecipe<?, ?>>> recipes, ItemLike input, int needed,
            ItemLike result, int made) {
        ItemStack stack = new ItemStack(input, 64);
        List<? extends ItemStackToItemStackRecipe<?, ?>> fitting = recipes.stream().map(RecipeHolder::value).filter(recipe -> recipe.test(stack)).toList();
        expect(helper, fitting.stream().map(recipe -> recipe.getOutput(stack).create()), needed + " " + input.asItem(), result, made);
        helper.assertValueEqual(fitting.getFirst().getInput().getNeededAmount(stack), needed, input.asItem() + " used up");
    }

    private static void infuse(GameTestHelper helper, ItemLike input, ResourceKey<Chemical> chemical, int amount, ItemLike result, int made) {
        ItemStack stack = new ItemStack(input);
        ChemicalStack infused = chemical(helper, chemical, amount);
        expect(helper, MekanismRecipeType.METALLURGIC_INFUSING.getRecipes(helper.getLevel()).stream().map(RecipeHolder::value)
                .filter(recipe -> recipe.test(stack, infused)).map(recipe -> recipe.getOutput(stack, infused).create()),
                input.asItem() + " and " + amount + " mB of " + chemical.identifier(), result, made);
    }

    private static void turnsInto(GameTestHelper helper, List<? extends RecipeHolder<? extends ItemStackToChemicalRecipe<?, ?>>> recipes, ItemLike input,
            ResourceKey<Chemical> chemical, int amount) {
        ItemStack stack = new ItemStack(input);
        List<ChemicalStackTemplate> made = recipes.stream().map(RecipeHolder::value).filter(recipe -> recipe.test(stack)).<ChemicalStackTemplate>map(recipe -> recipe.getOutput(stack))
                .toList();
        helper.assertTrue(made.size() == 1 && made.getFirst().chemical().is(chemical) && made.getFirst().amount() == amount,
                input.asItem() + " should turn into " + amount + " mB of " + chemical.identifier() + ", not " + made);
    }

    // Ores and raw materials, silicon and rocket fuel.
    private static void mekanismMakesMaterials(GameTestHelper helper) {
        var enriching = MekanismRecipeType.ENRICHING.getRecipes(helper.getLevel());
        for (Item ore : List.of(ModItems.BAUXITE_ORE.get(), ModItems.DEEPSLATE_BAUXITE_ORE.get())) {
            process(helper, enriching, ore, 1, ModItems.ALUMINUM_DUST, 2);
        }
        process(helper, enriching, ModItems.RAW_BAUXITE, 3, ModItems.ALUMINUM_DUST, 4);
        for (Item ore : List.of(ModItems.RARE_EARTH_ORE.get(), ModItems.DEEPSLATE_RARE_EARTH_ORE.get())) {
            process(helper, enriching, ore, 1, ModItems.RARE_EARTH_DUST, 2);
        }
        process(helper, enriching, ModItems.RAW_RARE_EARTH, 3, ModItems.RARE_EARTH_DUST, 4);
        for (Item ore : List.of(ModItems.LITHIUM_ORE.get(), ModItems.DEEPSLATE_LITHIUM_ORE.get())) {
            process(helper, enriching, ore, 1, MekanismItems.LITHIUM_DUST, 2);
        }
        process(helper, enriching, ModItems.RAW_LITHIUM, 3, MekanismItems.LITHIUM_DUST, 4);
        for (Item ore : List.of(ModItems.NITER_ORE.get(), ModItems.DEEPSLATE_NITER_ORE.get())) {
            process(helper, enriching, ore, 1, ModItems.NITER, 6);
        }
        var crushing = MekanismRecipeType.CRUSHING.getRecipes(helper.getLevel());
        process(helper, crushing, ModItems.ALUMINUM_INGOT, 1, ModItems.ALUMINUM_DUST, 1);
        process(helper, crushing, ModItems.LITHIUM_INGOT, 1, MekanismItems.LITHIUM_DUST, 1);

        infuse(helper, MekanismItems.QUARTZ_DUST, ChemicalIds.CARBON, 20, ModItems.SILICON, 1);
        infuse(helper, Items.SAND, ChemicalIds.CARBON, 40, ModItems.SILICON, 1);
        turnsInto(helper, MekanismRecipeType.CHEMICAL_CONVERSION.getRecipes(helper.getLevel()), ModItems.NITER, ModChemicals.NITER, 10);
        turnsInto(helper, MekanismRecipeType.OXIDIZING.getRecipes(helper.getLevel()), ModItems.NITER, ModChemicals.NITER, 10);
        infuse(helper, ModItems.ALUMINUM_DUST, ModChemicals.NITER, 20, ModItems.ROCKET_FUEL, 2);
        ItemStack rocketFuel = new ItemStack(ModItems.ROCKET_FUEL.get());
        FluidStack ethene = new FluidStack(MekanismFluids.ETHENE, 100);
        ChemicalStack oxygen = chemical(helper, ChemicalIds.OXYGEN, 100);
        expect(helper, MekanismRecipeType.REACTION.getRecipes(helper.getLevel()).stream().map(RecipeHolder::value)
                .filter(recipe -> recipe.test(rocketFuel, ethene, oxygen)).map(recipe -> recipe.getOutput(rocketFuel, ethene, oxygen).item().create()),
                "rocket fuel, ethene and oxygen", ModItems.COMPOSITE_FUEL, 1);
        helper.succeed();
    }

    // A real Metallurgic Infuser with power, niter and aluminum dust makes rocket fuel.
    private static void infuserMakesRocketFuel(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, MekanismBlocks.METALLURGIC_INFUSER.value());
        TileEntityMekanism infuser = helper.getBlockEntity(pos, TileEntityMekanism.class);
        EmpGameTests.fill(infuser.getEnergyContainer());
        // Its slots: what it infuses with, what it infuses, the output.
        infuser.getInventorySlots().get(0).setContents(ItemResource.of(ModItems.NITER.get()), 2, null);
        infuser.getInventorySlots().get(1).setContents(ItemResource.of(ModItems.ALUMINUM_DUST.get()), 1, null);
        helper.succeedWhen(() -> {
            var output = infuser.getInventorySlots().get(2);
            helper.assertTrue(output.resource().is(ModItems.ROCKET_FUEL.get()) && output.amountAsLong() == 2,
                    "the infuser should have made 2 rocket fuel, not " + output.amountAsLong() + " " + output.resource());
            helper.assertTrue(infuser.getInventorySlots().get(0).isEmpty() && infuser.getInventorySlots().get(1).isEmpty(), "niter and aluminum should be used up");
        });
    }

    // There is one lithium dust, Mekanism's, and it comes from the ore of the deserts only: lithium from salt water stays a gas,
    // for fusion reactors.
    private static void lithiumComesFromOre(GameTestHelper helper) {
        CompoundTag saved = new CompoundTag();
        saved.putString("id", "fusionfactions:lithium_dust");
        saved.putInt("count", 5);
        ItemStack loaded = ItemStack.CODEC.parse(helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE), saved).getOrThrow();
        helper.assertTrue(loaded.is(MekanismItems.LITHIUM_DUST.get()) && loaded.getCount() == 5,
                "our lithium dust in a world of 0.3.1 should turn into Mekanism's, not " + loaded);
        helper.assertTrue(MekanismRecipeType.CRYSTALLIZING.getInputCache().findFirstRecipe(helper.getLevel(), chemical(helper, ChemicalIds.LITHIUM, 1_000)) == null,
                "a crystallizer should make nothing from lithium");
        helper.succeed();
    }

    // Gunpowder takes niter, sulfur and charcoal. None of Mekanism's machines makes it or TNT, or missiles would cost little more
    // than cobblestone.
    private static void gunpowderFromNiter(GameTestHelper helper) {
        ItemStack niter = new ItemStack(ModItems.NITER.get());
        CraftingInput grid = CraftingInput.of(2, 3, List.of(niter, niter, niter, new ItemStack(MekanismItems.SULFUR_DUST.get()), new ItemStack(Items.CHARCOAL),
                ItemStack.EMPTY));
        expect(helper, helper.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, grid, helper.getLevel()).stream().map(holder -> holder.value().assemble(grid)),
                "niter, sulfur and charcoal", Items.GUNPOWDER, 4);

        ContextMap context = SlotDisplayContext.fromLevel(helper.getLevel());
        for (RecipeHolder<?> holder : helper.getLevel().recipeAccess().getRecipes()) {
            if (holder.value() instanceof MekanismRecipe<?, ?, ?> recipe) {
                for (RecipeDisplay display : recipe.display()) {
                    for (ItemStack made : display.result().resolveForStacks(context)) {
                        helper.assertFalse(made.is(Items.GUNPOWDER) || made.is(Items.TNT), holder.id().identifier() + " makes " + made);
                    }
                }
            }
        }
        helper.succeed();
    }

    // GregTech has furnace recipes for every ore and dust with a shared tag. Ours still give our ingots, and nothing else.
    private static void oresSmeltIntoOurs(GameTestHelper helper) {
        Map<Item, List<ItemLike>> smelted = Map.of(
                ModItems.ALUMINUM_INGOT.get(), List.of(ModItems.RAW_BAUXITE, ModItems.BAUXITE_ORE, ModItems.DEEPSLATE_BAUXITE_ORE, ModItems.ALUMINUM_DUST),
                ModItems.LITHIUM_INGOT.get(), List.of(ModItems.RAW_LITHIUM, ModItems.LITHIUM_ORE, ModItems.DEEPSLATE_LITHIUM_ORE, MekanismItems.LITHIUM_DUST),
                ModItems.SILICON.get(), List.of(ModItems.SILICON_DUST));
        for (RecipeType<? extends AbstractCookingRecipe> furnace : List.of(RecipeType.SMELTING, RecipeType.BLASTING)) {
            smelted.forEach((ingot, inputs) -> inputs.forEach(input -> {
                SingleRecipeInput stack = new SingleRecipeInput(new ItemStack(input));
                expect(helper, helper.getLevel().recipeAccess().recipeMap().byType(furnace).stream().map(RecipeHolder::value)
                        .filter(recipe -> recipe.matches(stack, helper.getLevel())).map(recipe -> recipe.assemble(stack)), furnace + ": " + input.asItem(), ingot, 1);
            }));
        }
        helper.succeed();
    }

    // GregTech makes rare earth from redstone and lithium from salt or clay, and has a lithium ore of its own, all over the world.
    // None of it takes the place of ours, or nobody would have to fight for the contested ores (D69, D112).
    private static void contestedOresStayOurs(GameTestHelper helper) {
        List<ItemStack> theirs = List.of(ChemicalHelper.get(TagPrefix.dust, GTMaterials.RareEarth), ChemicalHelper.get(TagPrefix.dust, GTMaterials.Lithium),
                ChemicalHelper.get(TagPrefix.rawOre, GTMaterials.Lithium), ChemicalHelper.get(TagPrefix.ore, GTMaterials.Lithium));
        List<ItemStack> ours = Stream.<ItemLike>of(ModItems.RARE_EARTH_DUST, MekanismItems.LITHIUM_DUST, ModItems.LITHIUM_INGOT).map(ItemStack::new).toList();
        for (ItemStack stack : theirs) {
            helper.assertFalse(stack.isEmpty(), "GregTech should have these: " + theirs);
        }
        for (RecipeHolder<?> holder : helper.getLevel().recipeAccess().getRecipes()) {
            Identifier id = holder.id().identifier();
            switch (holder.value()) {
                case MachineRecipe recipe -> theirs.forEach(stack -> helper.assertFalse(
                        recipe.inputs().stream().anyMatch(input -> input.ingredient().test(stack)), id + " takes " + stack));
                case AbstractCookingRecipe recipe -> theirs.stream().filter(recipe.input()).forEach(stack -> isNot(helper, id, recipe.assemble(new SingleRecipeInput(stack)), ours));
                case ItemStackToItemStackRecipe<?, ?> recipe -> theirs.stream().map(stack -> stack.copyWithCount(64)).filter(recipe)
                        .forEach(stack -> isNot(helper, id, recipe.getOutput(stack).create(), ours));
                case GTRecipe recipe -> recipe.getOutputContents(ItemRecipeCapability.CAP).stream().map(made -> ItemRecipeCapability.CAP.of(made.content()).ingredient())
                        .forEach(made -> ours.forEach(stack -> helper.assertFalse(made.test(stack), id + " makes " + stack)));
                default -> {
                }
            }
        }
        helper.succeed();
    }

    private static void isNot(GameTestHelper helper, Identifier recipe, ItemStack made, List<ItemStack> ours) {
        helper.assertFalse(ours.stream().anyMatch(stack -> stack.is(made.getItem())), recipe + " makes " + made);
    }

    // GregTech's aluminium, saltpeter and silicon work in our recipes, but ours are no way around its electric blast furnace.
    private static void gregTechMaterialsFit(GameTestHelper helper) {
        ItemStack aluminium = ChemicalHelper.get(TagPrefix.ingot, GTMaterials.Aluminium);
        ItemStack silicon = ChemicalHelper.get(TagPrefix.ingot, GTMaterials.Silicon);
        for (Map.Entry<String, ItemStack> input : Map.of("assembling/barrel", aluminium, "fabricating/silicon_wafer", silicon).entrySet()) {
            MachineRecipe recipe = (MachineRecipe) helper.getLevel().recipeAccess().byKey(ResourceKey.create(Registries.RECIPE, FusionFactions.id(input.getKey()))).orElseThrow()
                    .value();
            helper.assertTrue(recipe.inputs().stream().anyMatch(slot -> slot.ingredient().test(input.getValue())), input.getKey() + " should take " + input.getValue());
        }
        infuse(helper, ChemicalHelper.get(TagPrefix.dust, GTMaterials.Aluminium).getItem(), ModChemicals.NITER, 20, ModItems.ROCKET_FUEL, 2);
        turnsInto(helper, MekanismRecipeType.CHEMICAL_CONVERSION.getRecipes(helper.getLevel()), ChemicalHelper.get(TagPrefix.dust, GTMaterials.Saltpeter).getItem(),
                ModChemicals.NITER, 10);
        for (String theirs : List.of("ingots/aluminium", "dusts/aluminium", "ingots/silicon")) {
            TagKey<Item> tag = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", theirs));
            for (ItemLike ours : List.of(ModItems.ALUMINUM_INGOT, ModItems.ALUMINUM_DUST, ModItems.SILICON)) {
                helper.assertFalse(new ItemStack(ours).is(tag), ours.asItem() + " shouldn't be in " + theirs);
            }
        }
        helper.succeed();
    }

    private MaterialGameTests() {
    }
}
