package com.cornspies.fusionfactions.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.MissileConfig;
import com.cornspies.fusionfactions.industry.Machine;
import com.cornspies.fusionfactions.industry.MachineRecipe;
import com.cornspies.fusionfactions.industry.MachineRecipeInput;
import com.cornspies.fusionfactions.industry.ProcessingMachineBlockEntity;
import com.cornspies.fusionfactions.missile.MissileType;
import com.cornspies.fusionfactions.power.MachineMenu;
import com.cornspies.fusionfactions.registry.ModBlocks;
import com.cornspies.fusionfactions.registry.ModItems;
import com.cornspies.fusionfactions.registry.ModRecipes;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import mekanism.common.registries.MekanismItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.storage.TagValueInput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

// Machines and the material chain (D70-D74, DESIGN.md §6b.4, §6b.5). Registered by WeaponGameTests.
public final class MachineGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> MACHINES_NEED_POWER =
            TEST_FUNCTIONS.register("machines_need_power", () -> MachineGameTests::machinesNeedPower);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> ASSEMBLER_BUILDS_MISSILE =
            TEST_FUNCTIONS.register("assembler_builds_missile", () -> MachineGameTests::assemblerBuildsMissile);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> MATERIAL_CHAIN =
            TEST_FUNCTIONS.register("material_chain", () -> MachineGameTests::materialChain);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> MACHINE_SLOTS =
            TEST_FUNCTIONS.register("machine_slots", () -> MachineGameTests::machineSlots);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> PIPES_REACH_SLOTS =
            TEST_FUNCTIONS.register("pipes_reach_slots", () -> MachineGameTests::pipesReachSlots);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> CHOSEN_RECIPE_ONLY =
            TEST_FUNCTIONS.register("chosen_recipe_only", () -> MachineGameTests::chosenRecipeOnly);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> RECIPE_BUTTONS =
            TEST_FUNCTIONS.register("recipe_buttons", () -> MachineGameTests::recipeButtons);

    // The assembler takes 200 ticks for a missile.
    private static final int MAX_TICKS = 600;
    private static final int PADDING = 8;

    static void register(RegisterGameTestsEvent event, Holder<TestEnvironmentDefinition<?>> environment) {
        List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> functions = new ArrayList<>(List.of(MACHINES_NEED_POWER,
                ASSEMBLER_BUILDS_MISSILE, MATERIAL_CHAIN, MACHINE_SLOTS, PIPES_REACH_SLOTS, CHOSEN_RECIPE_ONLY, RECIPE_BUTTONS));
        functions.addAll(MaterialGameTests.TESTS);
        for (var function : functions) {
            TestData<Holder<TestEnvironmentDefinition<?>>> data = new TestData<>(environment, Level.OVERWORLD, Identifier.withDefaultNamespace("empty"),
                    MAX_TICKS, 0, true, Rotation.NONE, false, 1, 1, false, PADDING);
            event.registerTest(function.getId(), new FunctionGameTestInstance(function.key(), data));
        }
    }

    private static ProcessingMachineBlockEntity place(GameTestHelper helper, Machine machine, BlockPos pos) {
        helper.setBlock(pos, ModBlocks.machine(machine));
        return helper.getBlockEntity(pos, ProcessingMachineBlockEntity.class);
    }

    // An assembler makes a grip and leaves what it doesn't need for it. Without power it waits, if power is required.
    private static void machinesNeedPower(GameTestHelper helper) {
        ProcessingMachineBlockEntity assembler = place(helper, Machine.ASSEMBLER, new BlockPos(2, 1, 2));
        assembler.setItem(0, new ItemStack(Items.LEATHER, 3));
        assembler.setItem(1, new ItemStack(Items.IRON_INGOT, 2));
        int output = Machine.ASSEMBLER.inputCount();
        helper.startSequence()
                // Twice as long as a grip takes.
                .thenExecuteAfter(200, () -> {
                    if (MissileConfig.requirePower()) {
                        helper.assertTrue(assembler.getItem(output).isEmpty(), "an assembler without power should not work");
                        helper.assertValueEqual(assembler.getItem(0).getCount(), 3, "leather left without power");
                    }
                    MissileGameTests.charge(assembler.energy(), 40_000);
                })
                .thenWaitUntil(() -> helper.assertFalse(assembler.getItem(output).isEmpty(), "the assembler should have made a grip"))
                .thenExecute(() -> {
                    helper.assertTrue(assembler.getItem(output).is(ModItems.GRIP.get()), "assembler output");
                    helper.assertValueEqual(assembler.getItem(0).getCount(), 1, "leather left after one round");
                    helper.assertValueEqual(assembler.getItem(1).getCount(), 1, "metal left after one round");
                })
                .thenSucceed();
    }

    // An assembler builds an explosive missile I from inputs spread over its grid, and uses them up.
    private static void assemblerBuildsMissile(GameTestHelper helper) {
        ProcessingMachineBlockEntity assembler = place(helper, Machine.ASSEMBLER, new BlockPos(2, 1, 2));
        MissileGameTests.charge(assembler.energy(), 40_000);
        assembler.setItem(0, new ItemStack(Items.TNT, 2));
        assembler.setItem(4, new ItemStack(ModItems.AIRFRAME.get()));
        assembler.setItem(5, new ItemStack(ModItems.ROCKET_FUEL.get(), 2));
        assembler.setItem(8, new ItemStack(ModItems.BASIC_CHIP.get()));
        int output = Machine.ASSEMBLER.inputCount();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!assembler.getItem(output).isEmpty(), "the assembler should have built something"))
                .thenExecute(() -> {
                    helper.assertTrue(assembler.getItem(output).is(ModItems.missile(MissileType.EXPLOSIVE, 1).get()), "assembler output");
                    for (int slot = 0; slot < output; slot++) {
                        helper.assertTrue(assembler.getItem(slot).isEmpty(), "input slot " + slot + " should be used up");
                    }
                })
                .thenSucceed();
    }

    // Every step from both mods' circuits and metals to a missile has a recipe in the right machine.
    private static void materialChain(GameTestHelper helper) {
        expect(helper, Machine.CIRCUIT_FABRICATOR, List.of(any(helper, "gtceu:circuits/lv", 1), new ItemStack(Items.COPPER_INGOT),
                new ItemStack(MekanismItems.BASIC_CONTROL_CIRCUIT.get())), ModItems.BASIC_CHIP.get(), 1);
        expect(helper, Machine.CIRCUIT_FABRICATOR, List.of(new ItemStack(ModItems.BASIC_CHIP.get()), new ItemStack(MekanismItems.ADVANCED_CONTROL_CIRCUIT.get()),
                any(helper, "gtceu:circuits/mv", 1), any(helper, "c:dusts/rare_earth", 1)), ModItems.ADVANCED_CHIP.get(), 1);
        expect(helper, Machine.CIRCUIT_FABRICATOR, List.of(new ItemStack(ModItems.ADVANCED_CHIP.get()), new ItemStack(MekanismItems.ELITE_CONTROL_CIRCUIT.get()),
                any(helper, "gtceu:circuits/hv", 1), new ItemStack(MekanismItems.LITHIUM_DUST.get(), 2)), ModItems.MILITARY_CHIP.get(), 1);
        ItemStack steelFrame = any(helper, "c:frames/steel", 1);
        expect(helper, Machine.ASSEMBLER, List.of(any(helper, "c:plates/steel", 4), steelFrame), ModItems.AIRFRAME.get(), 1);
        expect(helper, Machine.ASSEMBLER, List.of(any(helper, "c:plates/aluminium", 4), any(helper, "c:plates/steel", 4),
                new ItemStack(MekanismItems.REFINED_OBSIDIAN_INGOT.get(), 4)), ModItems.SILO_CASING.get(), 8);
        // Tier II takes the better fuel.
        for (Item fuel : List.of(ModItems.ROCKET_FUEL.get(), ModItems.COMPOSITE_FUEL.get())) {
            ItemStack missile = recipe(helper, Machine.ASSEMBLER, List.of(new ItemStack(ModItems.AIRFRAME.get(), 2), new ItemStack(fuel, 4),
                    new ItemStack(ModItems.ADVANCED_CHIP.get()), new ItemStack(Items.TNT, 4)));
            helper.assertTrue(fuel == ModItems.ROCKET_FUEL.get() ? missile == null : missile != null && missile.is(ModItems.missile(MissileType.EXPLOSIVE, 2).get()),
                    "a tier II missile with " + fuel + " should not be " + missile);
        }
        // Both mods' steel makes guns.
        for (ItemStack steel : List.of(new ItemStack(MekanismItems.STEEL_INGOT.get()), ChemicalHelper.get(TagPrefix.ingot, GTMaterials.Steel))) {
            expect(helper, Machine.ASSEMBLER, List.of(new ItemStack(MekanismItems.BASIC_CONTROL_CIRCUIT.get()), new ItemStack(Items.AMETHYST_SHARD), steel),
                    ModItems.FUSION_CORE.get(), 1);
        }
        // Not enough of an input: no recipe.
        helper.assertTrue(recipe(helper, Machine.ASSEMBLER, List.of(any(helper, "c:plates/steel", 3), steelFrame)) == null,
                "three plates should not make an airframe");
        helper.succeed();
    }

    // Something from an item tag of Mekanism or GregTech.
    private static ItemStack any(GameTestHelper helper, String tag, int count) {
        for (Holder<Item> item : BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM, Identifier.parse(tag)))) {
            return new ItemStack(item, count);
        }
        throw helper.assertionException("nothing is in the tag " + tag);
    }

    private static void expect(GameTestHelper helper, Machine machine, List<ItemStack> inputs, Item result, int count) {
        ItemStack made = recipe(helper, machine, inputs);
        helper.assertTrue(made != null && made.is(result) && made.getCount() == count,
                machine.id() + " should make " + count + " " + result + " from " + inputs + ", not " + made);
    }

    private static ItemStack recipe(GameTestHelper helper, Machine machine, List<ItemStack> inputs) {
        List<ItemStack> slots = new ArrayList<>(inputs);
        while (slots.size() < machine.inputCount()) {
            slots.add(ItemStack.EMPTY);
        }
        MachineRecipeInput input = new MachineRecipeInput(slots);
        return helper.getLevel().recipeAccess().getRecipeFor(ModRecipes.type(machine), input, helper.getLevel())
                .map(holder -> holder.value().assemble(input))
                .orElse(null);
    }

    // Each input slot holds one kind of item, and nothing goes into the output slot.
    private static void machineSlots(GameTestHelper helper) {
        ProcessingMachineBlockEntity fabricator = place(helper, Machine.CIRCUIT_FABRICATOR, new BlockPos(2, 1, 2));
        fabricator.setItem(0, new ItemStack(Items.COPPER_INGOT));
        helper.assertTrue(fabricator.canPlaceItem(0, new ItemStack(Items.COPPER_INGOT)), "more copper should fit with the copper");
        helper.assertFalse(fabricator.canPlaceItem(1, new ItemStack(Items.COPPER_INGOT)), "copper should not go into a second slot");
        helper.assertTrue(fabricator.canPlaceItem(1, new ItemStack(Items.GOLD_INGOT)), "another item should fit in another slot");
        helper.assertFalse(fabricator.canPlaceItem(Machine.CIRCUIT_FABRICATOR.inputCount(), new ItemStack(ModItems.BASIC_CHIP.get())), "nothing goes into the output");
        helper.succeed();
    }

    // Other mods' pipes reach the slots of our blocks, by the same rules as hoppers.
    private static void pipesReachSlots(GameTestHelper helper) {
        ProcessingMachineBlockEntity fabricator = place(helper, Machine.CIRCUIT_FABRICATOR, new BlockPos(1, 1, 1));
        fabricator.setItem(Machine.CIRCUIT_FABRICATOR.inputCount(), new ItemStack(ModItems.BASIC_CHIP.get(), 3));
        helper.assertValueEqual(insert(helper, new BlockPos(1, 1, 1), Direction.UP, Items.COPPER_INGOT, 5), 5, "copper put into the fabricator");
        helper.assertValueEqual(extract(helper, new BlockPos(1, 1, 1), Direction.DOWN, Items.COPPER_INGOT, 5), 0, "copper taken out of its input");
        helper.assertValueEqual(extract(helper, new BlockPos(1, 1, 1), Direction.DOWN, ModItems.BASIC_CHIP.get(), 3), 3, "chips taken out of the fabricator");

        helper.setBlock(new BlockPos(3, 1, 1), ModBlocks.MISSILE_LAUNCHER.get());
        Item missile = ModItems.missile(MissileType.EXPLOSIVE, 1).get();
        helper.assertValueEqual(insert(helper, new BlockPos(3, 1, 1), Direction.NORTH, missile, 2), 2, "missiles put into the launcher");
        helper.assertValueEqual(insert(helper, new BlockPos(3, 1, 1), Direction.NORTH, Items.DIRT, 1), 0, "dirt put into the launcher");

        helper.setBlock(new BlockPos(5, 1, 1), ModBlocks.INTERCEPTOR.get());
        helper.assertValueEqual(insert(helper, new BlockPos(5, 1, 1), Direction.NORTH, ModItems.INTERCEPTOR_ROCKET.get(), 4), 4, "rockets put into the interceptor");
        helper.assertValueEqual(extract(helper, new BlockPos(5, 1, 1), Direction.DOWN, ModItems.INTERCEPTOR_ROCKET.get(), 4), 0, "rockets taken out of it");
        helper.succeed();
    }

    // An assembler set to a missile builds nothing else (D87): an airframe, fuel and a chip make interceptor rockets, but it
    // waits for the TNT. Hoppers only bring it what the missile needs, each ingredient into one slot.
    private static void chosenRecipeOnly(GameTestHelper helper) {
        Item missile = ModItems.missile(MissileType.EXPLOSIVE, 1).get();
        ProcessingMachineBlockEntity assembler = place(helper, Machine.ASSEMBLER, new BlockPos(2, 1, 2));
        MachineMenu menu = open(helper, assembler);
        helper.assertTrue(menu.clickMenuButton(null, recipeNumber(helper, Machine.ASSEMBLER, missile)), "choosing the missile");
        MissileGameTests.charge(assembler.energy(), 50_000);
        assembler.setItem(1, new ItemStack(ModItems.ROCKET_FUEL.get(), 4));
        assembler.setItem(3, new ItemStack(ModItems.AIRFRAME.get(), 2));
        assembler.setItem(5, new ItemStack(ModItems.BASIC_CHIP.get(), 2));
        // Something the missile doesn't need is no reason to stop.
        assembler.setItem(7, new ItemStack(Items.DIRT));
        int output = Machine.ASSEMBLER.inputCount();
        helper.assertTrue(assembler.canPlaceItem(0, new ItemStack(Items.TNT)), "hoppers should bring TNT");
        helper.assertFalse(assembler.canPlaceItem(0, new ItemStack(Items.IRON_INGOT)), "but nothing the missile doesn't need");
        helper.assertFalse(assembler.canPlaceItem(0, new ItemStack(ModItems.BASIC_CHIP.get())), "and no second slot of chips");
        helper.startSequence()
                .thenExecuteAfter(150, () -> {
                    helper.assertTrue(assembler.getItem(output).isEmpty(), "without TNT it should wait, not build " + assembler.getItem(output));
                    assembler.setItem(0, new ItemStack(Items.TNT, 2));
                })
                .thenWaitUntil(() -> helper.assertTrue(assembler.getItem(output).is(missile), "it should build the missile"))
                .thenExecuteAfter(150, () -> {
                    helper.assertValueEqual(assembler.getItem(output).getCount(), 1, "missiles built");
                    helper.assertValueEqual(assembler.getItem(3).getCount(), 1, "airframes left");
                    helper.assertTrue(menu.clickMenuButton(null, ProcessingMachineBlockEntity.ANY_RECIPE), "back to whatever fits");
                    assembler.setItem(output, ItemStack.EMPTY);
                    assembler.setItem(7, ItemStack.EMPTY);
                })
                .thenWaitUntil(() -> helper.assertTrue(assembler.getItem(output).is(ModItems.INTERCEPTOR_ROCKET.get()), "then the rest makes interceptor rockets"))
                .thenSucceed();
    }

    // The machine keeps its recipe when the world is saved, shows it in its menu, and refuses numbers that aren't in its list.
    private static void recipeButtons(GameTestHelper helper) {
        ProcessingMachineBlockEntity fabricator = place(helper, Machine.CIRCUIT_FABRICATOR, new BlockPos(2, 1, 2));
        MachineMenu menu = open(helper, fabricator);
        int recipes = MachineRecipe.list(helper.getLevel().recipeAccess().recipeMap(), Machine.CIRCUIT_FABRICATOR).size();
        int number = recipeNumber(helper, Machine.CIRCUIT_FABRICATOR, ModItems.ADVANCED_CHIP.get());
        helper.assertValueEqual(menu.data(5), ProcessingMachineBlockEntity.ANY_RECIPE, "recipe of a new machine");
        helper.assertTrue(menu.clickMenuButton(null, number), "choosing the advanced chip");
        helper.assertFalse(menu.clickMenuButton(null, recipes + 1), "there is no recipe with this number");
        helper.assertFalse(menu.clickMenuButton(null, -1), "nor with this one");
        helper.assertValueEqual(menu.data(5), number, "chosen recipe");

        ProcessingMachineBlockEntity loaded = place(helper, Machine.CIRCUIT_FABRICATOR, new BlockPos(4, 1, 2));
        loaded.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(),
                fabricator.saveCustomOnly(helper.getLevel().registryAccess())));
        helper.assertValueEqual(open(helper, loaded).data(5), number, "chosen recipe after loading");
        helper.succeed();
    }

    private static MachineMenu open(GameTestHelper helper, ProcessingMachineBlockEntity machine) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        return (MachineMenu) machine.createMenu(1, player.getInventory(), player);
    }

    private static int recipeNumber(GameTestHelper helper, Machine machine, Item result) {
        List<RecipeHolder<MachineRecipe>> recipes = MachineRecipe.list(helper.getLevel().recipeAccess().recipeMap(), machine);
        for (int i = 0; i < recipes.size(); i++) {
            if (recipes.get(i).value().result().is(result)) {
                return i + 1;
            }
        }
        throw helper.assertionException("no recipe makes " + result);
    }

    private static int insert(GameTestHelper helper, BlockPos pos, Direction side, Item item, int count) {
        try (Transaction transaction = Transaction.openRoot()) {
            int inserted = items(helper, pos, side).insert(ItemResource.of(item), count, transaction);
            transaction.commit();
            return inserted;
        }
    }

    private static int extract(GameTestHelper helper, BlockPos pos, Direction side, Item item, int count) {
        try (Transaction transaction = Transaction.openRoot()) {
            int extracted = items(helper, pos, side).extract(ItemResource.of(item), count, transaction);
            transaction.commit();
            return extracted;
        }
    }

    private static ResourceHandler<ItemResource> items(GameTestHelper helper, BlockPos pos, Direction side) {
        ResourceHandler<ItemResource> handler = helper.getLevel().getCapability(Capabilities.Item.BLOCK, helper.absolutePos(pos), side);
        helper.assertTrue(handler != null, "pipes should reach " + helper.getBlockState(pos));
        return handler;
    }

    private MachineGameTests() {
    }
}
