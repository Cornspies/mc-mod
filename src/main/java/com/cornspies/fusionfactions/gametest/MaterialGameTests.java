package com.cornspies.fusionfactions.gametest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.industry.Machine;
import com.cornspies.fusionfactions.industry.MachineRecipe;
import com.cornspies.fusionfactions.missile.MissileType;
import com.cornspies.fusionfactions.registry.ModItems;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.SimpleTieredMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import mekanism.api.chemical.ChemicalIds;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.recipes.ItemStackChemicalToItemStackRecipe;
import mekanism.api.recipes.ItemStackToItemStackRecipe;
import mekanism.common.recipe.MekanismRecipeType;
import mekanism.common.registries.MekanismFluids;
import mekanism.common.registries.MekanismItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// What our things are made of: only Mekanism's and GregTech's materials (D116), and how far a team gets without GregTech's machines
// (D115). Machines silently take the first recipe that fits, so these tests also notice when an update of either mod brings a recipe
// that gets in the way of ours. Registered by MachineGameTests.
public final class MaterialGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> TESTS = List.of(
            TEST_FUNCTIONS.register("old_items_become_theirs", () -> MaterialGameTests::oldItemsBecomeTheirs),
            TEST_FUNCTIONS.register("guns_need_no_gregtech", () -> MaterialGameTests::gunsNeedNoGregTech),
            TEST_FUNCTIONS.register("missiles_need_gregtech", () -> MaterialGameTests::missilesNeedGregTech),
            TEST_FUNCTIONS.register("only_reactors_make_tnt", () -> MaterialGameTests::onlyReactorsMakeTnt),
            TEST_FUNCTIONS.register("mixer_makes_rocket_fuel", () -> MaterialGameTests::mixerMakesRocketFuel),
            TEST_FUNCTIONS.register("composite_fuel", () -> MaterialGameTests::compositeFuel),
            TEST_FUNCTIONS.register("redstone_blocks_by_hand", () -> MaterialGameTests::redstoneBlocksByHand));

    // Everything version 0.4.0 had that is gone now (registry.OldNames).
    private static final List<String> OLD_BLOCKS = List.of("bauxite_ore", "deepslate_bauxite_ore", "niter_ore", "deepslate_niter_ore", "rare_earth_ore",
            "deepslate_rare_earth_ore", "lithium_ore", "deepslate_lithium_ore", "crusher", "chemical_mixer");
    private static final List<String> OLD_ITEMS = List.of("raw_bauxite", "niter", "raw_rare_earth", "raw_lithium", "aluminum_ingot", "aluminum_dust",
            "rare_earth_dust", "lithium_ingot", "lithium_dust", "silicon_dust", "silicon", "silicon_wafer", "battery");

    // What is left of our ores and materials in a world turns into Mekanism's and GregTech's when it is loaded, and nothing is lost.
    private static void oldItemsBecomeTheirs(GameTestHelper helper) {
        for (String name : Stream.concat(OLD_BLOCKS.stream(), OLD_ITEMS.stream()).toList()) {
            ItemStack loaded = load(helper, name);
            helper.assertTrue(isTheirs(BuiltInRegistries.ITEM.getKey(loaded.getItem())) && loaded.getCount() == 64, "64 " + name + " should not become " + loaded);
        }
        for (String name : OLD_BLOCKS) {
            CompoundTag saved = new CompoundTag();
            saved.putString("id", "fusionfactions:" + name);
            BlockState loaded = BlockState.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
            helper.assertTrue(isTheirs(BuiltInRegistries.BLOCK.getKey(loaded.getBlock())), "the block " + name + " should not become " + loaded);
        }
        helper.assertTrue(load(helper, "aluminum_ingot").is(ChemicalHelper.get(TagPrefix.ingot, GTMaterials.Aluminium).getItem()), "aluminum");
        helper.assertTrue(load(helper, "niter").is(ChemicalHelper.get(TagPrefix.dust, GTMaterials.Saltpeter).getItem()), "niter");
        helper.assertTrue(load(helper, "lithium_dust").is(MekanismItems.LITHIUM_DUST.get()), "lithium dust");
        helper.succeed();
    }

    private static boolean isTheirs(Identifier id) {
        return id.getNamespace().equals("gtceu") || id.getNamespace().equals("mekanism");
    }

    private static ItemStack load(GameTestHelper helper, String name) {
        CompoundTag saved = new CompoundTag();
        saved.putString("id", "fusionfactions:" + name);
        saved.putInt("count", 64);
        return ItemStack.CODEC.parse(helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE), saved).getOrThrow();
    }

    // What a new team finds in the overworld in its first evening is enough for our machines, a gun and rounds for it, with
    // Mekanism's first machine and none of GregTech's.
    private static void gunsNeedNoGregTech(GameTestHelper helper) {
        Set<Item> made = makeAll(helper, Stream.of(Items.OAK_LOG, Items.COBBLESTONE, Items.STONE, Items.COAL, Items.RAW_IRON, Items.RAW_COPPER, Items.REDSTONE,
                Items.LEATHER, Items.KELP, Items.AMETHYST_SHARD, Items.GUNPOWDER, BuiltInRegistries.ITEM.getValue(Identifier.parse("mekanism:raw_osmium"))));
        for (ItemLike item : List.of(ModItems.COMBUSTION_GENERATOR, ModItems.FE_CABLE, ModItems.CHARGING_STATION, ModItems.machine(Machine.ASSEMBLER),
                ModItems.WEAPON_WORKBENCH, ModItems.PISTOL, ModItems.AUTO_PISTOL, ModItems.SMG, ModItems.SHOTGUN, ModItems.AMMO)) {
            helper.assertTrue(made.contains(item.asItem()), item.asItem() + " shouldn't take more than the first evening");
        }
        helper.succeed();
    }

    // With everything that can be mined, hunted and picked up anywhere, but none of GregTech's machines, there are still no missiles,
    // no rockets, and nothing that launches, sees or stops them.
    private static void missilesNeedGregTech(GameTestHelper helper) {
        Set<Item> made = makeAll(helper, Stream.concat(
                Stream.of(Tags.Items.RAW_MATERIALS, Tags.BlockItems.ORES.item(), Tags.Items.GEMS, Tags.Items.LEATHERS, Tags.Items.CROPS).flatMap(tag ->
                        BuiltInRegistries.ITEM.getOrThrow(tag).stream().map(Holder::value)),
                Stream.of(Items.OAK_LOG, Items.COBBLESTONE, Items.STONE, Items.SAND, Items.CLAY_BALL, Items.COAL, Items.REDSTONE, Items.GLOWSTONE_DUST, Items.STRING,
                        Items.KELP, Items.SUGAR_CANE, Items.AMETHYST_SHARD, Items.GUNPOWDER, Items.SLIME_BALL, Items.ENDER_PEARL, Items.BLAZE_ROD, Items.OBSIDIAN,
                        Items.NETHERITE_SCRAP, Items.FLINT, Items.BONE)));
        List<ItemLike> industry = new ArrayList<>(List.of(Items.TNT, ModItems.ROCKET_FUEL, ModItems.COMPOSITE_FUEL, ModItems.ROCKET, ModItems.INTERCEPTOR_ROCKET,
                ModItems.MISSILE_LAUNCHER, ModItems.SILO_CASING, ModItems.SILO_HATCH, ModItems.SILO_CONTROLLER, ModItems.RADAR, ModItems.INTERCEPTOR,
                ModItems.HANDHELD_RADAR, ModItems.TACTICAL_HELMET));
        for (MissileType type : MissileType.values()) {
            for (int tier = 1; tier <= MissileType.MAX_TIER; tier++) {
                industry.add(ModItems.missile(type, tier));
            }
        }
        for (ItemLike item : industry) {
            helper.assertFalse(made.contains(item.asItem()), item.asItem() + " can be made without GregTech's machines");
        }
        // The guns still can, so this isn't just because something is missing at the beginning.
        helper.assertTrue(made.contains(ModItems.SMG.get()) && made.contains(ModItems.machine(Machine.CIRCUIT_FABRICATOR)), "guns and the fabricator need no GregTech");
        helper.succeed();
    }

    private record Step(List<Set<Item>> inputs, List<Item> outputs) {
    }

    // Everything that can be made from these by hand, in a furnace, in our machines and in Mekanism's that take items only or an item
    // and a chemical.
    private static Set<Item> makeAll(GameTestHelper helper, Stream<Item> found) {
        ContextMap context = SlotDisplayContext.fromLevel(helper.getLevel());
        List<Step> steps = new ArrayList<>();
        for (RecipeHolder<?> holder : helper.getLevel().recipeAccess().getRecipes()) {
            switch (holder.value()) {
                case GTRecipe recipe -> {
                }
                case MachineRecipe recipe -> steps.add(new Step(recipe.inputs().stream().map(input -> items(input.ingredient())).toList(),
                        List.of(recipe.result().item().value())));
                case ItemStackToItemStackRecipe<?, ?> recipe -> steps.add(new Step(List.of(items(recipe.getInput().ingredient().ingredient())), results(recipe, context)));
                case ItemStackChemicalToItemStackRecipe<?, ?> recipe -> steps.add(new Step(List.of(items(recipe.getItemInput().ingredient().ingredient())),
                        results(recipe, context)));
                case Recipe<?> recipe when !recipe.placementInfo().isImpossibleToPlace() -> steps.add(new Step(
                        recipe.placementInfo().ingredients().stream().map(MaterialGameTests::items).toList(), results(recipe, context)));
                default -> {
                }
            }
        }
        Set<Item> made = found.collect(Collectors.toCollection(HashSet::new));
        boolean more = true;
        while (more) {
            more = false;
            for (Step step : steps) {
                if (!made.containsAll(step.outputs()) && step.inputs().stream().allMatch(input -> input.stream().anyMatch(made::contains))) {
                    made.addAll(step.outputs());
                    more = true;
                }
            }
        }
        return made;
    }

    @SuppressWarnings("deprecation")
    private static Set<Item> items(Ingredient ingredient) {
        return ingredient.items().map(Holder::value).collect(Collectors.toSet());
    }

    private static List<Item> results(Recipe<?> recipe, ContextMap context) {
        return recipe.display().stream().flatMap(display -> display.result().resolveForStacks(context).stream()).filter(stack -> !stack.isEmpty()).map(ItemStack::getItem)
                .toList();
    }

    // Nothing else makes TNT, neither by hand nor in one of Mekanism's machines, or missiles would cost little more than gravel:
    // Mekanism makes gunpowder from flint.
    private static void onlyReactorsMakeTnt(GameTestHelper helper) {
        ContextMap context = SlotDisplayContext.fromLevel(helper.getLevel());
        ItemStack tnt = new ItemStack(Items.TNT);
        int reactors = 0;
        for (RecipeHolder<?> holder : helper.getLevel().recipeAccess().getRecipes()) {
            Identifier id = holder.id().identifier();
            if (holder.value() instanceof GTRecipe recipe) {
                if (recipe.getOutputContents(ItemRecipeCapability.CAP).stream().anyMatch(made -> ItemRecipeCapability.CAP.of(made.content()).ingredient().test(tnt))) {
                    helper.assertTrue(id.getPath().contains("chemical_reactor/"), id + " makes TNT");
                    reactors++;
                }
            } else {
                helper.assertFalse(results(holder.value(), context).contains(Items.TNT), id + " makes TNT");
            }
        }
        helper.assertTrue(reactors > 0, "GregTech's reactors should make TNT");
        helper.succeed();
    }

    // A real mixer of the first tier with power makes solid rocket fuel from aluminium and saltpeter, in ten seconds.
    private static void mixerMakesRocketFuel(GameTestHelper helper) {
        SimpleTieredMachine mixer = GregTechGameTests.place(helper, new BlockPos(2, 1, 2), GTMachines.MIXER[GTValues.LV].getBlock(), Direction.NORTH, SimpleTieredMachine.class);
        mixer.importItems.setStackInSlot(0, ChemicalHelper.get(TagPrefix.dust, GTMaterials.Aluminium));
        mixer.importItems.setStackInSlot(1, ChemicalHelper.get(TagPrefix.dust, GTMaterials.Saltpeter).copyWithCount(2));
        helper.onEachTick(() -> mixer.energyContainer.changeEnergy(GTValues.V[GTValues.LV]));
        helper.succeedWhen(() -> {
            ItemStack made = mixer.exportItems.getStackInSlot(0);
            helper.assertTrue(made.is(ModItems.ROCKET_FUEL.get()) && made.getCount() == 2, "the mixer should have made 2 rocket fuel, not " + made);
            helper.assertTrue(mixer.importItems.isEmpty(), "aluminium and saltpeter should be used up");
        });
    }

    // Mekanism's reaction chamber makes the fuel of tier II missiles: one result, neither nothing nor a choice.
    private static void compositeFuel(GameTestHelper helper) {
        ItemStack rocketFuel = new ItemStack(ModItems.ROCKET_FUEL.get());
        FluidStack ethene = new FluidStack(MekanismFluids.ETHENE, 100);
        ChemicalStack oxygen = new ChemicalStack(helper.getLevel().registryAccess().getOrThrow(ChemicalIds.OXYGEN), 100);
        List<ItemStack> made = MekanismRecipeType.REACTION.getRecipes(helper.getLevel()).stream().map(RecipeHolder::value)
                .filter(recipe -> recipe.test(rocketFuel, ethene, oxygen)).map(recipe -> recipe.getOutput(rocketFuel, ethene, oxygen).item().create()).toList();
        helper.assertTrue(made.size() == 1 && made.getFirst().is(ModItems.COMPOSITE_FUEL.get()) && made.getFirst().getCount() == 1,
                "rocket fuel, ethene and oxygen should make composite fuel, not " + made);
        helper.succeed();
    }

    // Vanilla's two recipes, which GregTech takes away (D117).
    private static void redstoneBlocksByHand(GameTestHelper helper) {
        CraftingInput dust = CraftingInput.of(3, 3, Stream.generate(() -> new ItemStack(Items.REDSTONE)).limit(9).toList());
        CraftingInput block = CraftingInput.of(1, 1, List.of(new ItemStack(Items.REDSTONE_BLOCK)));
        helper.assertTrue(ItemStack.matches(craft(helper, dust), new ItemStack(Items.REDSTONE_BLOCK)), "nine redstone should make a block, not " + craft(helper, dust));
        helper.assertTrue(ItemStack.matches(craft(helper, block), new ItemStack(Items.REDSTONE, 9)), "a block should give nine redstone, not " + craft(helper, block));
        helper.succeed();
    }

    private static ItemStack craft(GameTestHelper helper, CraftingInput grid) {
        return helper.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, grid, helper.getLevel()).map(holder -> holder.value().assemble(grid)).orElse(ItemStack.EMPTY);
    }

    private MaterialGameTests() {
    }
}
