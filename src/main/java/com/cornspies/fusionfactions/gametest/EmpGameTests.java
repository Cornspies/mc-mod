package com.cornspies.fusionfactions.gametest;

import java.util.List;
import java.util.function.Consumer;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.ServerConfig;
import com.cornspies.fusionfactions.missile.EmpZone;
import com.cornspies.fusionfactions.missile.MissileBlast;
import com.cornspies.fusionfactions.missile.MissileLauncherBlockEntity;
import com.cornspies.fusionfactions.missile.MissileType;
import com.cornspies.fusionfactions.power.ChargingStationBlockEntity;
import com.cornspies.fusionfactions.power.CombustionGeneratorBlockEntity;
import com.cornspies.fusionfactions.registry.ModBlocks;
import com.cornspies.fusionfactions.registry.ModDataComponents;
import com.cornspies.fusionfactions.registry.ModItems;

import mekanism.api.AutomationType;
import mekanism.api.energy.IEnergyContainer;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.inventory.slot.EnergyInventorySlot;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.registries.MekanismItems;
import mekanism.common.resource.BlockResourceInfo;
import mekanism.common.tile.base.TileEntityMekanism;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

// What an EMP missile does to a base (D89, DESIGN.md §6.6): no power for a while, in our blocks and in Mekanism's. The
// EMPs go off without a flight; ImpactGameTests has a whole one. Registered by MissileGameTests.
public final class EmpGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> TESTS = List.of(
            TEST_FUNCTIONS.register("emp_stops_our_machines", () -> EmpGameTests::stopsOurMachines),
            TEST_FUNCTIONS.register("emp_stops_mekanism", () -> EmpGameTests::stopsMekanism),
            TEST_FUNCTIONS.register("emp_stops_induction_matrix", () -> EmpGameTests::stopsInductionMatrix),
            TEST_FUNCTIONS.register("emp_hits_new_blocks", () -> EmpGameTests::hitsNewBlocks),
            TEST_FUNCTIONS.register("emp_kept_out_by_lead", () -> EmpGameTests::keptOutByLead),
            TEST_FUNCTIONS.register("emp_kept_out_by_claims", () -> EmpGameTests::keptOutByClaims),
            TEST_FUNCTIONS.register("emp_drains_gear", () -> EmpGameTests::drainsGear));

    private static final int SECONDS = 3;
    private static final int TICKS = SECONDS * 20;

    // An EMP on top of this block, with a radius of 8 blocks and an effect that lasts for 3 seconds.
    private static void pulse(GameTestHelper helper, BlockPos pos) {
        ModConfigSpec.ConfigValue<List<? extends Number>> seconds = ServerConfig.SPEC.getValues().get(List.of("missiles", "empDisableSeconds"));
        List<? extends Number> before = seconds.get();
        seconds.set(List.of(SECONDS, SECONDS, SECONDS));
        MissileBlast.detonate(helper.getLevel(), MissileType.EMP, 1, Vec3.atBottomCenterOf(helper.absolutePos(pos.above())), null, null);
        seconds.set(before);
    }

    private static ItemStack tablet() {
        ItemStack tablet = new ItemStack(MekanismItems.ENERGY_TABLET.get());
        tablet.set(MekanismDataComponents.ATTACHED_ENERGY, 1_000_000L);
        return tablet;
    }

    // Places a machine of Mekanism's, filled up, with an energy tablet that it can fill up from again.
    private static IEnergyContainer placeCharged(GameTestHelper helper, BlockPos pos, Block block) {
        helper.setBlock(pos, block);
        TileEntityMekanism machine = helper.getBlockEntity(pos, TileEntityMekanism.class);
        fill(machine.getEnergyContainer());
        for (IInventorySlot slot : machine.getInventorySlots()) {
            if (slot instanceof EnergyInventorySlot && slot.isValidForInsertion(ItemResource.of(tablet()), AutomationType.EXTERNAL)) {
                slot.setContents(ItemResource.of(tablet()), 1, null);
                break;
            }
        }
        return machine.getEnergyContainer();
    }

    private static int fill(IEnergyContainer container) {
        try (Transaction transaction = Transaction.openRoot()) {
            int filled = container.insert(Integer.MAX_VALUE, transaction, AutomationType.MANUAL);
            transaction.commit();
            return filled;
        }
    }

    // A generator stops burning, and what it feeds stays empty until the EMP is over. Then both carry on.
    private static void stopsOurMachines(GameTestHelper helper) {
        BlockPos pos = new BlockPos(4, 1, 4);
        helper.setBlock(pos, ModBlocks.COMBUSTION_GENERATOR.get());
        helper.setBlock(pos.east(), ModBlocks.CHARGING_STATION.get());
        CombustionGeneratorBlockEntity generator = helper.getBlockEntity(pos, CombustionGeneratorBlockEntity.class);
        ChargingStationBlockEntity station = helper.getBlockEntity(pos.east(), ChargingStationBlockEntity.class);
        generator.setItem(CombustionGeneratorBlockEntity.FUEL_SLOT, new ItemStack(Items.COAL, 4));
        helper.startSequence()
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(station.energy().getAmountAsLong() > 0, "the station should have power before the EMP");
                    pulse(helper, pos);
                    helper.assertValueEqual(station.energy().shutdownSeconds(), SECONDS, "seconds the station is shut down");
                })
                .thenExecuteFor(TICKS - 2, () -> {
                    helper.assertValueEqual(generator.energy().getAmountAsLong(), 0L, "FE in the generator during the EMP");
                    helper.assertValueEqual(station.energy().getAmountAsLong(), 0L, "FE in the station during the EMP");
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(station.energy().getAmountAsLong() > 0, "the station should have power again");
                    helper.assertValueEqual(generator.getItem(CombustionGeneratorBlockEntity.FUEL_SLOT).getCount(), 3, "coal left");
                })
                .thenSucceed();
    }

    // Mekanism's machines, energy cubes and generators lose their energy and stay without any, although some have a full
    // energy tablet inside and get power from an energy cube. Afterwards they fill up from it.
    private static void stopsMekanism(GameTestHelper helper) {
        BlockPos pos = new BlockPos(4, 1, 4);
        IEnergyContainer cube = placeCharged(helper, pos, MekanismBlocks.BASIC_ENERGY_CUBE.value());
        IEnergyContainer chamber = placeCharged(helper, pos.east(), MekanismBlocks.ENRICHMENT_CHAMBER.value());
        IEnergyContainer teleporter = placeCharged(helper, pos.west(), MekanismBlocks.TELEPORTER.value());
        List<IEnergyContainer> containers = List.of(cube, chamber, teleporter);
        helper.startSequence()
                .thenExecuteAfter(5, () -> {
                    containers.forEach(container -> helper.assertFalse(container.isEmpty(), "everything should have energy before the EMP"));
                    pulse(helper, pos);
                })
                .thenExecuteFor(TICKS - 2, () -> containers.forEach(container -> {
                    helper.assertValueEqual(container.getAmountAsLong(), 0L, "energy during the EMP");
                    helper.assertValueEqual(fill(container), 0, "energy that goes in during the EMP");
                }))
                .thenExecuteAfter(20, () -> containers.forEach(container -> helper.assertFalse(container.isEmpty(), "everything should have energy again")))
                .thenSucceed();
    }

    // An induction matrix keeps what it has, but nothing goes in or out.
    private static void stopsInductionMatrix(GameTestHelper helper) {
        BlockPos corner = new BlockPos(3, 1, 3);
        for (BlockPos offset : BlockPos.betweenClosed(0, 0, 0, 2, 3, 2)) {
            helper.setBlock(corner.offset(offset), MekanismBlocks.INDUCTION_CASING.value());
        }
        helper.setBlock(corner.offset(1, 1, 1), MekanismBlocks.BASIC_INDUCTION_CELL.value());
        helper.setBlock(corner.offset(1, 2, 1), MekanismBlocks.BASIC_INDUCTION_PROVIDER.value());
        BlockPos portPos = corner.offset(1, 1, 0);
        helper.setBlock(portPos, MekanismBlocks.INDUCTION_PORT.value());
        TileEntityMekanism port = helper.getBlockEntity(portPos, TileEntityMekanism.class);
        long[] stored = new long[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(port.getEnergyContainer() != null && fill(port.getEnergyContainer()) > 0,
                        "the matrix should form and take energy"))
                .thenExecuteAfter(5, () -> {
                    stored[0] = port.getEnergyContainer().getAmountAsLong();
                    helper.assertTrue(stored[0] > 0, "the matrix should hold energy");
                    pulse(helper, corner.above(3));
                })
                .thenExecuteFor(TICKS - 2, () -> {
                    IEnergyContainer matrix = port.getEnergyContainer();
                    helper.assertValueEqual(fill(matrix), 0, "energy that goes in during the EMP");
                    helper.assertValueEqual(take(matrix), 0, "energy that comes out during the EMP");
                    helper.assertValueEqual(matrix.getAmountAsLong(), stored[0], "energy in the matrix");
                })
                .thenExecuteAfter(5, () -> helper.assertTrue(take(port.getEnergyContainer()) > 0, "it should give energy again"))
                .thenSucceed();
    }

    private static int take(IEnergyContainer container) {
        try (Transaction transaction = Transaction.openRoot()) {
            int taken = container.extract(1000, transaction, AutomationType.MANUAL);
            transaction.commit();
            return taken;
        }
    }

    // Whatever is placed where the EMP went off is dead as well: breaking a launcher and placing it again is no way out.
    private static void hitsNewBlocks(GameTestHelper helper) {
        BlockPos pos = new BlockPos(4, 1, 4);
        IEnergyContainer[] cube = new IEnergyContainer[1];
        helper.startSequence()
                .thenExecute(() -> pulse(helper, pos.below()))
                .thenExecuteAfter(5, () -> {
                    helper.setBlock(pos, ModBlocks.MISSILE_LAUNCHER.get());
                    MissileGameTests.charge(helper.getBlockEntity(pos, MissileLauncherBlockEntity.class).energy(), 40_000);
                    cube[0] = placeCharged(helper, pos.east(3), MekanismBlocks.BASIC_ENERGY_CUBE.value());
                })
                .thenExecuteAfter(12, () -> {
                    MissileLauncherBlockEntity launcher = helper.getBlockEntity(pos, MissileLauncherBlockEntity.class);
                    helper.assertTrue(launcher.energy().isShutDown(), "the new launcher should be shut down");
                    helper.assertValueEqual(launcher.energy().getAmountAsLong(), 0L, "FE in the new launcher");
                    helper.assertValueEqual(cube[0].getAmountAsLong(), 0L, "energy in the new cube");
                })
                .thenExecuteAfter(TICKS, () -> {
                    helper.assertFalse(helper.getBlockEntity(pos, MissileLauncherBlockEntity.class).energy().isShutDown(), "the launcher should work again");
                    helper.assertFalse(cube[0].isEmpty(), "the cube should work again");
                })
                .thenSucceed();
    }

    // Lead between the EMP and a block protects it, but not what stands next to it.
    private static void keptOutByLead(GameTestHelper helper) {
        BlockPos center = new BlockPos(4, 1, 4);
        BlockPos behind = center.east(4);
        BlockPos beside = center.west(4);
        for (BlockPos offset : BlockPos.betweenClosed(2, -1, -1, 2, 1, 1)) {
            helper.setBlock(center.offset(offset), MekanismBlocks.PROCESSED_RESOURCE_BLOCKS.get(BlockResourceInfo.LEAD).value());
        }
        IEnergyContainer cube = placeCharged(helper, behind, MekanismBlocks.BASIC_ENERGY_CUBE.value());
        IEnergyContainer unprotected = placeCharged(helper, beside, MekanismBlocks.BASIC_ENERGY_CUBE.value());
        helper.setBlock(behind.north(), ModBlocks.CHARGING_STATION.get());
        ChargingStationBlockEntity station = helper.getBlockEntity(behind.north(), ChargingStationBlockEntity.class);
        MissileGameTests.charge(station.energy(), 40_000);
        pulse(helper, center.below());
        helper.assertValueEqual(unprotected.getAmountAsLong(), 0L, "energy in the cube without lead");
        helper.assertFalse(cube.isEmpty(), "the cube behind lead should keep its energy");
        helper.assertValueEqual(station.energy().getAmountAsLong(), 40_000L, "FE in the charging station behind lead");
        helper.assertFalse(station.energy().isShutDown(), "the charging station behind lead should work");
        helper.succeed();
    }

    // A claim mod can take single blocks out of the explosion event: they never notice the EMP.
    private static void keptOutByClaims(GameTestHelper helper) {
        BlockPos center = new BlockPos(4, 1, 4);
        BlockPos claimed = center.east(2);
        BlockPos claimedAbsolute = helper.absolutePos(claimed);
        IEnergyContainer cube = placeCharged(helper, claimed, MekanismBlocks.BASIC_ENERGY_CUBE.value());
        IEnergyContainer unclaimed = placeCharged(helper, center.west(2), MekanismBlocks.BASIC_ENERGY_CUBE.value());
        Consumer<ExplosionEvent.Detonate> claim = event -> event.getAffectedBlocks().remove(claimedAbsolute);
        NeoForge.EVENT_BUS.addListener(ExplosionEvent.Detonate.class, claim);
        pulse(helper, center);
        helper.startSequence()
                .thenExecuteAfter(25, () -> {
                    NeoForge.EVENT_BUS.unregister(claim);
                    helper.assertValueEqual(unclaimed.getAmountAsLong(), 0L, "energy in the cube outside the claim");
                    helper.assertFalse(cube.isEmpty(), "the claimed cube should keep its energy");
                })
                .thenSucceed();
    }

    // What players wear and carry loses a share of its charge: Mekanism's gear, which gives nothing away to others, and
    // our handheld radar.
    private static void drainsGear(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack suit = new ItemStack(MekanismItems.MEKASUIT_BODYARMOR.get());
        suit.set(MekanismDataComponents.ATTACHED_ENERGY, 4_000_001L);
        ItemStack radar = new ItemStack(ModItems.HANDHELD_RADAR.get());
        radar.set(ModDataComponents.ENERGY.get(), 80_000);
        player.setItemSlot(EquipmentSlot.CHEST, suit);
        player.setItemSlot(EquipmentSlot.OFFHAND, radar);
        player.getInventory().setItem(9, tablet());
        player.getInventory().setItem(10, new ItemStack(Items.DIRT, 64));
        helper.assertTrue(EmpZone.drainGear(player, 25), "there was gear to drain");
        helper.assertValueEqual(player.getItemBySlot(EquipmentSlot.CHEST).getOrDefault(MekanismDataComponents.ATTACHED_ENERGY, 0L), 3_000_001L, "charge of the suit");
        helper.assertValueEqual(player.getItemBySlot(EquipmentSlot.OFFHAND).getOrDefault(ModDataComponents.ENERGY.get(), 0), 60_000, "charge of the radar");
        helper.assertValueEqual(player.getInventory().getItem(9).getOrDefault(MekanismDataComponents.ATTACHED_ENERGY, 0L), 750_000L, "charge of the tablet");
        helper.assertTrue(EmpZone.drainGear(player, 100), "there still was gear to drain");
        helper.assertValueEqual(player.getItemBySlot(EquipmentSlot.CHEST).getOrDefault(MekanismDataComponents.ATTACHED_ENERGY, 0L), 0L, "charge of the suit");
        helper.assertFalse(EmpZone.drainGear(player, 100), "nothing is left to drain");
        helper.succeed();
    }

    private EmpGameTests() {
    }
}
