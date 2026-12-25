package com.cornspies.fusionfactions.gametest;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.missile.MissileBlast;
import com.cornspies.fusionfactions.missile.MissileType;
import com.cornspies.fusionfactions.registry.ModTags;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.item.datacomponents.LargeFluidContent;
import com.gregtechceu.gtceu.api.item.datacomponents.LargeItemContent;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.SimpleTieredMachine;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.gregtechceu.gtceu.common.machine.electric.BatteryBufferMachine;
import com.gregtechceu.gtceu.common.machine.storage.CrateMachine;
import com.gregtechceu.gtceu.common.machine.storage.CreativeChestMachine;
import com.gregtechceu.gtceu.common.machine.storage.CreativeTankMachine;
import com.gregtechceu.gtceu.common.machine.storage.DrumMachine;
import com.gregtechceu.gtceu.common.machine.storage.QuantumChestMachine;
import com.gregtechceu.gtceu.common.machine.storage.QuantumTankMachine;
import com.gregtechceu.gtceu.utils.ExtendedUseOnContext;

import mekanism.api.inventory.IInventorySlot;
import mekanism.api.security.SecurityMode;
import mekanism.common.component.containers.type.ContainerType;
import mekanism.common.content.qio.QIOFrequency;
import mekanism.common.lib.frequency.Frequency.FrequencyIdentity;
import mekanism.common.lib.frequency.FrequencyTypes;
import mekanism.common.lib.inventory.personalstorage.PersonalStorageManager;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.qio.TileEntityQIODriveArray;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

// What missiles leave of storage blocks and machines (D52, D88). Registered by MissileGameTests.
public final class StorageGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> TESTS = List.of(
            TEST_FUNCTIONS.register("blast_leaves_storage", () -> StorageGameTests::leavesStorage),
            TEST_FUNCTIONS.register("blast_leaves_qio_drives", () -> StorageGameTests::leavesQioDrives),
            TEST_FUNCTIONS.register("blast_leaves_gregtech_storage", () -> StorageGameTests::leavesGregTechStorage),
            TEST_FUNCTIONS.register("blast_spills_machines", () -> StorageGameTests::spillsMachines),
            TEST_FUNCTIONS.register("blast_spills_gregtech_machines", () -> StorageGameTests::spillsGregTechMachines),
            TEST_FUNCTIONS.register("blast_spares_items", () -> StorageGameTests::sparesItems));

    // Everything here stands around this block, out of reach of the test's own block.
    static final BlockPos CENTER = new BlockPos(12, 2, 12);
    private static final int REACH = 14;

    // An explosive missile II goes off at CENTER, and everything it breaks is gone right away.
    static void blast(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MissileBlast.Result result = MissileBlast.detonate(level, MissileType.EXPLOSIVE, 2, Vec3.atCenterOf(helper.absolutePos(CENTER)), null, null);
        for (BlockPos pos : result.blocks()) {
            MissileBlast.breakBlock(level, result.explosion(), pos);
        }
    }

    private static List<ItemStack> drops(GameTestHelper helper, Predicate<ItemStack> which) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(CENTER)).inflate(REACH)).stream().map(ItemEntity::getItem)
                .filter(which).toList();
    }

    private static int count(GameTestHelper helper, Item item) {
        return drops(helper, stack -> stack.is(item)).stream().mapToInt(ItemStack::getCount).sum();
    }

    private static ItemStack dropped(GameTestHelper helper, Block block) {
        List<ItemStack> found = drops(helper, stack -> stack.is(block.asItem()));
        helper.assertValueEqual(found.size(), 1, "number of dropped items of " + block);
        return found.getFirst();
    }

    private static TileEntityMekanism place(GameTestHelper helper, BlockPos pos, Block block) {
        helper.setBlock(pos, block);
        return helper.getBlockEntity(pos, TileEntityMekanism.class);
    }

    private static void fill(TileEntityMekanism tile, int slot, Item item, int amount) {
        tile.getInventorySlots().get(slot).setContents(ItemResource.of(item), amount, null);
    }

    // The first item in the slots a dropped block kept, as "amount x item".
    private static String kept(ItemStack stack) {
        return ContainerType.ITEM.getAttachedContents(ItemResource.of(stack)).stream().filter(slot -> !slot.isEmpty())
                .map(slot -> slot.amount() + " " + slot.resource().getItem()).findFirst().orElse("nothing");
    }

    // Bins, personal chests and boxed up blocks drop as an item with everything in it. A personal chest that has no owner
    // can't, so it spills its contents.
    private static void leavesStorage(GameTestHelper helper) {
        fill(place(helper, CENTER.north(2), MekanismBlocks.BASIC_BIN.value()), 0, Items.COBBLESTONE, 1000);
        TileEntityMekanism owned = place(helper, CENTER.south(2), MekanismBlocks.PERSONAL_CHEST.value());
        owned.setOwnerUUID(UUID.randomUUID(), null);
        owned.setSecurityMode(SecurityMode.PRIVATE, null);
        fill(owned, 7, Items.DIAMOND, 5);
        fill(place(helper, CENTER.east(2), MekanismBlocks.PERSONAL_BARREL.value()), 3, Items.EMERALD, 6);

        BlockPos boxed = CENTER.west(2);
        helper.setBlock(boxed, Blocks.BARREL);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        MekanismGameTests.box(helper, player, boxed);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.assertBlockPresent(MekanismBlocks.CARDBOARD_BOX.value(), boxed);

        blast(helper);
        helper.assertValueEqual(kept(dropped(helper, MekanismBlocks.BASIC_BIN.value())), "1000 minecraft:cobblestone", "what the bin holds");
        ItemStack chest = dropped(helper, MekanismBlocks.PERSONAL_CHEST.value());
        helper.assertTrue(PersonalStorageManager.getInventoryIfPresent(ItemAccess.forStack(chest), null) != null, "the personal chest should have kept its inventory");
        IInventorySlot diamonds = PersonalStorageManager.getInventoryIfPresent(ItemAccess.forStack(chest), null).getContainers().get(7);
        helper.assertTrue(diamonds.resource().is(Items.DIAMOND) && diamonds.amountAsLong() == 5, "the personal chest should still hold 5 diamonds");
        helper.assertValueEqual(chest.get(MekanismDataComponents.SECURITY), SecurityMode.PRIVATE, "the lock of the personal chest");
        helper.assertValueEqual(count(helper, Items.DIAMOND), 0, "diamonds next to the chest that holds them");
        dropped(helper, MekanismBlocks.PERSONAL_BARREL.value());
        helper.assertValueEqual(count(helper, Items.EMERALD), 6, "emeralds out of the barrel without an owner");
        helper.assertTrue(dropped(helper, MekanismBlocks.CARDBOARD_BOX.value()).has(MekanismDataComponents.BLOCK_DATA), "the box should still have the barrel in it");
        helper.assertValueEqual(count(helper, Items.BARREL), 0, "barrels next to the box that holds it");
        helper.succeed();
    }

    // The drives of a QIO network drop with what is in them at that moment, not with what they were last saved with.
    private static void leavesQioDrives(GameTestHelper helper) {
        TileEntityMekanism array = place(helper, CENTER.north(2), MekanismBlocks.QIO_DRIVE_ARRAY.value());
        UUID owner = UUID.randomUUID();
        fill(array, 0, MekanismItems.BASE_QIO_DRIVE.get(), 1);
        array.setFrequency(FrequencyTypes.QIO, new FrequencyIdentity("blast " + owner, SecurityMode.PUBLIC, owner), owner);
        QIOFrequency frequency = ((TileEntityQIODriveArray) array).getQIOFrequency();
        helper.assertTrue(frequency != null, "the array should have a frequency");
        try (Transaction transaction = Transaction.openRoot()) {
            helper.assertValueEqual(frequency.massInsert(ItemResource.of(Items.GOLD_INGOT), 3000, transaction), 3000L, "gold that went into the network");
            transaction.commit();
        }
        // The same number of items and types, so Mekanism sees nothing to save.
        try (Transaction transaction = Transaction.openRoot()) {
            frequency.massExtract(ItemResource.of(Items.GOLD_INGOT), 3000, transaction);
            frequency.massInsert(ItemResource.of(Items.IRON_INGOT), 3000, transaction);
            transaction.commit();
        }
        blast(helper);
        List<ItemResource> drives = ContainerType.ITEM.getAttachedContents(ItemResource.of(dropped(helper, MekanismBlocks.QIO_DRIVE_ARRAY.value()))).stream()
                .filter(slot -> !slot.isEmpty()).map(slot -> slot.resource()).toList();
        helper.assertValueEqual(drives.size(), 1, "drives in the dropped array");
        var contents = drives.getFirst().get(MekanismDataComponents.DRIVE_CONTENTS);
        helper.assertTrue(contents != null, "the drive should not be empty");
        contents.loadItemMap((item, amount) -> helper.assertTrue(item.is(Items.IRON_INGOT) && amount == 3000, "the drive should hold 3000 iron ingots, not "
                + amount + " " + item));
        helper.assertValueEqual(frequency.getTotalItemCount(), 0L, "items the network still has");
        helper.succeed();
    }

    // GregTech's chests, tanks, drums and taped crates drop with everything in them. A crate without tape spills its
    // contents, as if somebody had broken it.
    private static void leavesGregTechStorage(GameTestHelper helper) {
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block instanceof MetaMachineBlock machine) {
                BlockEntity storage = machine.newBlockEntity(BlockPos.ZERO, block.defaultBlockState());
                boolean creative = storage instanceof CreativeChestMachine || storage instanceof CreativeTankMachine;
                boolean stores = !creative && (storage instanceof QuantumChestMachine || storage instanceof QuantumTankMachine || storage instanceof DrumMachine
                        || storage instanceof CrateMachine);
                helper.assertValueEqual(block.defaultBlockState().is(ModTags.MISSILE_DROPS), stores, "whether missiles leave " + block);
            }
        }
        MetaMachine chest = GregTechGameTests.place(helper, CENTER.north(2), GTMachines.SUPER_CHEST[GTValues.LV].getBlock(), Direction.SOUTH, MetaMachine.class);
        MetaMachine drum = GregTechGameTests.place(helper, CENTER.south(2), GTMachines.STEEL_DRUM.getBlock(), Direction.NORTH, MetaMachine.class);
        MetaMachine tank = GregTechGameTests.place(helper, CENTER.south(2).east(2), GTMachines.SUPER_TANK[GTValues.LV].getBlock(), Direction.NORTH, MetaMachine.class);
        CrateMachine taped = GregTechGameTests.place(helper, CENTER.east(2), GTMachines.STEEL_CRATE.getBlock(), Direction.NORTH, CrateMachine.class);
        taped.inventory.setStackInSlot(7, new ItemStack(Items.DIAMOND, 5));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPose(Pose.CROUCHING);
        player.setItemInHand(InteractionHand.MAIN_HAND, GTItems.DUCT_TAPE.asStack());
        taped.onUseWithItem(new ExtendedUseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(taped.getBlockPos()), Direction.UP, taped.getBlockPos(), false)));
        helper.assertTrue(taped.isTaped(), "the crate should be taped");
        GregTechGameTests.place(helper, CENTER.west(2), GTMachines.BRONZE_CRATE.getBlock(), Direction.NORTH, CrateMachine.class).inventory
                .setStackInSlot(3, new ItemStack(Items.EMERALD, 6));
        // They only notice what goes in once they are loaded, which is in the next tick.
        helper.startSequence().thenExecuteAfter(2, () -> {
            for (int stack = 0; stack < 20; stack++) {
                fill(helper, Capabilities.Item.BLOCK, chest, ItemResource.of(Items.COBBLESTONE), 64);
            }
            fill(helper, Capabilities.Fluid.BLOCK, drum, FluidResource.of(GTMaterials.Diesel.getFluid()), 12_000);
            fill(helper, Capabilities.Fluid.BLOCK, tank, FluidResource.of(GTMaterials.Diesel.getFluid()), 500_000);
            blast(helper);
            checkGregTechStorage(helper);
        }).thenSucceed();
    }

    // As a pipe from above would.
    private static <R extends Resource> void fill(GameTestHelper helper, BlockCapability<ResourceHandler<R>, Direction> kind, MetaMachine storage, R resource, int amount) {
        try (Transaction transaction = Transaction.openRoot()) {
            int taken = helper.getLevel().getCapability(kind, storage.getBlockPos(), Direction.UP).insert(resource, amount, transaction);
            helper.assertValueEqual(taken, amount, resource + " that went into the storage");
            transaction.commit();
        }
    }

    private static void checkGregTechStorage(GameTestHelper helper) {
        LargeItemContent cobblestone = dropped(helper, GTMachines.SUPER_CHEST[GTValues.LV].getBlock()).get(GTDataComponents.LARGE_ITEM_CONTENT);
        helper.assertTrue(cobblestone != null && cobblestone.stored().is(Items.COBBLESTONE), "the chest should still hold cobblestone");
        helper.assertValueEqual(cobblestone.amount(), 1280L, "cobblestone in the chest");
        SimpleFluidContent diesel = dropped(helper, GTMachines.STEEL_DRUM.getBlock()).get(GTDataComponents.FLUID_CONTENT);
        helper.assertValueEqual(diesel == null ? 0 : diesel.getAmount(), 12_000, "diesel in the drum");
        LargeFluidContent more = dropped(helper, GTMachines.SUPER_TANK[GTValues.LV].getBlock()).get(GTDataComponents.LARGE_FLUID_CONTENT);
        helper.assertValueEqual(more == null ? 0L : more.amount(), 500_000L, "diesel in the tank");
        ItemContainerContents diamonds = dropped(helper, GTMachines.STEEL_CRATE.getBlock()).get(DataComponents.CONTAINER);
        helper.assertTrue(diamonds != null && diamonds.nonEmptyItemCopyStream().anyMatch(stack -> stack.is(Items.DIAMOND) && stack.getCount() == 5),
                "the taped crate should still hold 5 diamonds");
        helper.assertValueEqual(count(helper, Items.DIAMOND), 0, "diamonds next to the crate that holds them");
        helper.assertFalse(dropped(helper, GTMachines.BRONZE_CRATE.getBlock()).has(DataComponents.CONTAINER), "the crate without tape should be empty");
        helper.assertValueEqual(count(helper, Items.EMERALD), 6, "emeralds out of the crate without tape");
    }

    // Machines are gone, but spill the items in their slots, each of them once.
    private static void spillsMachines(GameTestHelper helper) {
        fill(place(helper, CENTER.north(2), MekanismBlocks.CRUSHER.value()), 0, Items.RAW_IRON, 10);
        // One log in a crafting grid. The planks it would make are only shown.
        TileEntityMekanism dashboard = place(helper, CENTER.south(2), MekanismBlocks.QIO_DASHBOARD.value());
        fill(dashboard, 0, Items.OAK_LOG, 1);
        helper.assertTrue(dashboard.getInventorySlots().stream().anyMatch(slot -> slot.resource().is(Items.OAK_PLANKS)), "the dashboard should show planks");
        // Three blocks wide and two high: the blast breaks its parts as well.
        BlockPos miner = CENTER.offset(4, -1, 0);
        TileEntityMekanism digitalMiner = place(helper, miner, MekanismBlocks.DIGITAL_MINER.value());
        // Its other parts come with a player's placing it.
        digitalMiner.getBlockState().getBlock().setPlacedBy(helper.getLevel(), digitalMiner.getBlockPos(), digitalMiner.getBlockState(), null, ItemStack.EMPTY);
        helper.assertBlockPresent(MekanismBlocks.BOUNDING_BLOCK.value(), miner.above());
        fill(digitalMiner, 0, Items.COAL, 20);

        blast(helper);
        helper.assertValueEqual(count(helper, Items.RAW_IRON), 10, "raw iron out of the crusher");
        helper.assertValueEqual(count(helper, Items.OAK_LOG), 1, "logs out of the dashboard");
        helper.assertValueEqual(count(helper, Items.OAK_PLANKS), 0, "planks out of the dashboard");
        helper.assertValueEqual(count(helper, Items.COAL), 20, "coal out of the digital miner");
        for (Block block : List.of(MekanismBlocks.CRUSHER.value(), MekanismBlocks.QIO_DASHBOARD.value(), MekanismBlocks.DIGITAL_MINER.value())) {
            helper.assertValueEqual(count(helper, block.asItem()), 0, "dropped items of " + block);
        }
        helper.assertBlockNotPresent(MekanismBlocks.DIGITAL_MINER.value(), miner);
        helper.assertBlockNotPresent(MekanismBlocks.BOUNDING_BLOCK.value(), miner.above());
        helper.succeed();
    }

    // GregTech's machines spill what is in their slots by themselves, batteries included.
    private static void spillsGregTechMachines(GameTestHelper helper) {
        GregTechGameTests.place(helper, CENTER.north(2), GTMachines.MACERATOR[GTValues.LV].getBlock(), Direction.SOUTH, SimpleTieredMachine.class).importItems
                .setStackInSlot(0, new ItemStack(Items.RAW_IRON, 10));
        GregTechGameTests.place(helper, CENTER.south(2), GTMachines.BATTERY_BUFFER_4[GTValues.LV].getBlock(), Direction.NORTH, BatteryBufferMachine.class)
                .getBatteryInventory().setStackInSlot(0, GTItems.BATTERY_LV_SODIUM.asStack());
        blast(helper);
        helper.assertValueEqual(count(helper, Items.RAW_IRON), 10, "raw iron out of the macerator");
        helper.assertValueEqual(count(helper, GTItems.BATTERY_LV_SODIUM.asItem()), 1, "batteries out of the buffer");
        for (Block block : List.of(GTMachines.MACERATOR[GTValues.LV].getBlock(), GTMachines.BATTERY_BUFFER_4[GTValues.LV].getBlock())) {
            helper.assertValueEqual(count(helper, block.asItem()), 0, "dropped items of " + block);
            helper.assertBlockNotPresent(block, block == GTMachines.MACERATOR[GTValues.LV].getBlock() ? CENTER.north(2) : CENTER.south(2));
        }
        helper.succeed();
    }

    // The next missile of a salvo hurts who is there, but leaves what the first one knocked out of the containers.
    private static void sparesItems(GameTestHelper helper) {
        ItemEntity item = helper.spawnItem(Items.DIAMOND, Vec3.atBottomCenterOf(CENTER.north()));
        Pig pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, CENTER.south());
        blast(helper);
        helper.assertTrue(pig.isDeadOrDying(), "the pig should be dead");
        helper.assertTrue(item.isAlive(), "the diamond should still be there");
        helper.succeed();
    }

    private StorageGameTests() {
    }
}
