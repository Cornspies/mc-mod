package com.cornspies.fusionfactions.gametest;

import static com.cornspies.fusionfactions.gametest.EmpGameTests.pulse;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.PowerConfig;
import com.cornspies.fusionfactions.config.ServerConfig;
import com.cornspies.fusionfactions.gametest.TestPlayers.TestPlayer;
import com.cornspies.fusionfactions.missile.EmpZone;
import com.cornspies.fusionfactions.missile.MissileData;
import com.cornspies.fusionfactions.missile.MissileFlight;
import com.cornspies.fusionfactions.missile.MissileManager;
import com.cornspies.fusionfactions.missile.MissileType;
import com.cornspies.fusionfactions.missile.RadarBlockEntity;
import com.cornspies.fusionfactions.power.ChargingStationBlockEntity;
import com.cornspies.fusionfactions.power.CombustionGeneratorBlockEntity;
import com.cornspies.fusionfactions.power.EnergyBuffer;
import com.cornspies.fusionfactions.registry.ModBlocks;
import com.cornspies.fusionfactions.supplydrop.CrateRarity;
import com.cornspies.fusionfactions.supplydrop.SupplyCrateBlock;
import com.cornspies.fusionfactions.supplydrop.SupplyCrateBlockEntity;
import com.cornspies.fusionfactions.weapon.ModDamageTypes;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.IElectricItem;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.item.module.ItemModule;
import com.gregtechceu.gtceu.api.item.tool.GTToolType;
import com.gregtechceu.gtceu.api.item.tool.ToolHelper;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.SimpleGeneratorMachine;
import com.gregtechceu.gtceu.api.machine.TieredEnergyMachine;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableEnergyContainer;
import com.gregtechceu.gtceu.common.blockentity.CableBlockEntity;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTItemModules;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterialBlocks;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.machines.GTMultiMachines;
import com.gregtechceu.gtceu.common.machine.electric.BatteryBufferMachine;
import com.gregtechceu.gtceu.common.machine.electric.ConverterMachine;
import com.gregtechceu.gtceu.common.machine.electric.WorldAcceleratorMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.electric.PowerSubstationMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import com.gregtechceu.gtceu.common.pipelike.cable.LevelEnergyNet;
import com.gregtechceu.gtceu.utils.ExtendedUseOnContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// What our game asks of GregTech (D108), as MekanismGameTests does of Mekanism: its machines and gear keep to our rules.
// These tests use GregTech's own code, so they notice when an update of it changes something we count on.
public final class GregTechGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> TESTS = List.of(
            TEST_FUNCTIONS.register("gregtech_shield_absorbs_part", () -> GregTechGameTests::shieldAbsorbsPart),
            TEST_FUNCTIONS.register("gregtech_suit_protects_like_netherite", () -> GregTechGameTests::suitProtectsLikeNetherite),
            TEST_FUNCTIONS.register("accelerator_keeps_off", () -> GregTechGameTests::acceleratorKeepsOff),
            TEST_FUNCTIONS.register("gregtech_cables_power_ours", () -> GregTechGameTests::cablesPowerOurs));

    // Need open sky or room for a blast.
    static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> MISSILE_TESTS = List.of(
            TEST_FUNCTIONS.register("emp_stops_gregtech", () -> GregTechGameTests::empStopsMachines),
            TEST_FUNCTIONS.register("emp_stops_gregtech_generator", () -> GregTechGameTests::empStopsGenerator),
            TEST_FUNCTIONS.register("emp_stops_power_substation", () -> GregTechGameTests::empStopsPowerSubstation),
            TEST_FUNCTIONS.register("emp_stops_substation_hatch", () -> GregTechGameTests::empStopsHatchOnly),
            TEST_FUNCTIONS.register("emp_drains_gregtech_gear", () -> GregTechGameTests::empDrainsGear),
            TEST_FUNCTIONS.register("blast_cuts_gregtech_power", () -> GregTechGameTests::blastCutsPower),
            TEST_FUNCTIONS.register("gregtech_suit_does_not_stop_missiles", () -> GregTechGameTests::suitDoesNotStopMissiles));

    static <T extends MetaMachine> T place(GameTestHelper helper, BlockPos pos, Block block, Direction front, Class<T> type) {
        helper.setBlock(pos, block);
        T machine = helper.getBlockEntity(pos, type);
        machine.setFrontFacing(front);
        return machine;
    }

    static ItemStack charged(ItemStack stack) {
        IElectricItem item = GTCapabilityHelper.getElectricItem(stack);
        item.charge(item.getMaxCharge(), item.getTier(), true, false);
        return stack;
    }

    private static long charge(ItemStack stack) {
        return GTCapabilityHelper.getElectricItem(stack).getCharge();
    }

    // A battery buffer loses what is in its batteries, and the machine it feeds stays empty until the EMP is over. A full
    // battery that somebody puts in meanwhile keeps its charge, but doesn't help before that, either.
    private static void empStopsMachines(GameTestHelper helper) {
        BlockPos pos = new BlockPos(4, 1, 4);
        BatteryBufferMachine buffer = place(helper, pos, GTMachines.BATTERY_BUFFER_4[GTValues.LV].getBlock(), Direction.EAST, BatteryBufferMachine.class);
        buffer.getBatteryInventory().setStackInSlot(0, charged(GTItems.BATTERY_LV_SODIUM.asStack()));
        NotifiableEnergyContainer macerator = place(helper, pos.east(), GTMachines.MACERATOR[GTValues.LV].getBlock(), Direction.NORTH, TieredEnergyMachine.class).energyContainer;
        ConverterMachine converter = place(helper, pos.north(3), GTMachines.ENERGY_CONVERTER_1A[GTValues.LV].getBlock(), Direction.NORTH, ConverterMachine.class);
        converter.setFeToEu(true);
        ItemStack fresh = charged(GTItems.BATTERY_LV_SODIUM.asStack());
        long full = charge(fresh);
        helper.startSequence()
                .thenExecuteAfter(10, () -> {
                    helper.assertTrue(macerator.getEnergyStored() > 0, "the macerator should have power before the EMP");
                    helper.assertTrue(converter.getConverterTrait().getFeContainer().receiveEnergy(400, false) > 0, "the converter should take FE before the EMP");
                    pulse(helper, pos);
                    buffer.getBatteryInventory().setStackInSlot(1, fresh);
                })
                .thenExecuteFor(EmpGameTests.TICKS - 2, () -> {
                    helper.assertValueEqual(macerator.getEnergyStored(), 0L, "EU in the macerator during the EMP");
                    helper.assertValueEqual(macerator.acceptEnergyFromNetwork(Direction.UP, GTValues.V[GTValues.LV], 1), 0L, "amperes the macerator takes during the EMP");
                    helper.assertValueEqual(charge(buffer.getBatteryInventory().getStackInSlot(0)), 0L, "EU in the battery during the EMP");
                    helper.assertValueEqual(charge(buffer.getBatteryInventory().getStackInSlot(1)), full, "EU in the new battery during the EMP");
                    helper.assertValueEqual(buffer.energyContainer.removeEnergy(100), 0L, "EU out of the buffer during the EMP");
                    helper.assertValueEqual(converter.getConverterTrait().getFeContainer().receiveEnergy(400, false), 0, "FE into the converter during the EMP");
                    helper.assertValueEqual(converter.energyContainer.getEnergyStored(), 0L, "EU in the converter during the EMP");
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(macerator.getEnergyStored() > 0, "the macerator should have power again");
                    helper.assertTrue(charge(buffer.getBatteryInventory().getStackInSlot(1)) < full, "it should come from the new battery");
                    helper.assertTrue(converter.getConverterTrait().getFeContainer().receiveEnergy(400, false) > 0, "the converter should take FE again");
                })
                .thenSucceed();
    }

    // A generator can't get rid of its energy: it keeps its fuel, and goes on by itself once the EMP is over. So does one
    // that gets its fuel only then.
    private static void empStopsGenerator(GameTestHelper helper) {
        BlockPos pos = new BlockPos(4, 1, 4);
        SimpleGeneratorMachine generator = place(helper, pos, GTMachines.COMBUSTION[GTValues.LV].getBlock(), Direction.EAST, SimpleGeneratorMachine.class);
        generator.importFluids.setFluidInTank(0, GTMaterials.Diesel.getFluid(1000));
        NotifiableEnergyContainer macerator = place(helper, pos.east(), GTMachines.MACERATOR[GTValues.LV].getBlock(), Direction.NORTH, TieredEnergyMachine.class).energyContainer;
        SimpleGeneratorMachine empty = place(helper, pos.north(3), GTMachines.COMBUSTION[GTValues.LV].getBlock(), Direction.EAST, SimpleGeneratorMachine.class);
        int[] fuel = new int[1];
        helper.startSequence()
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(macerator.getEnergyStored() > 0, "the generator should give power before the EMP");
                    fuel[0] = generator.importFluids.getFluidInTank(0).getAmount();
                    helper.assertTrue(fuel[0] < 1000, "the generator should burn fuel before the EMP");
                    pulse(helper, pos);
                    empty.importFluids.setFluidInTank(0, GTMaterials.Diesel.getFluid(1000));
                })
                .thenExecuteFor(EmpGameTests.TICKS - 2, () -> {
                    helper.assertValueEqual(generator.energyContainer.getEnergyStored(), 0L, "EU in the generator during the EMP");
                    helper.assertValueEqual(macerator.getEnergyStored(), 0L, "EU in the macerator during the EMP");
                    helper.assertValueEqual(generator.importFluids.getFluidInTank(0).getAmount(), fuel[0], "mB of diesel during the EMP");
                    helper.assertValueEqual(empty.importFluids.getFluidInTank(0).getAmount(), 1000, "mB of new diesel during the EMP");
                })
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(macerator.getEnergyStored() > 0, "the generator should give power again");
                    helper.assertTrue(generator.importFluids.getFluidInTank(0).getAmount() < fuel[0], "the generator should burn fuel again");
                    helper.assertTrue(empty.importFluids.getFluidInTank(0).getAmount() < 1000, "the refuelled generator should start");
                })
                .thenSucceed();
    }

    // The smallest power substation there is, facing north, with a hatch for energy out of it in the far corner.
    private record Substation(PowerSubstationMachine controller, NotifiableEnergyContainer hatch) {
        private static final long STORED = 10_000_000;

        static Substation build(GameTestHelper helper, BlockPos corner) {
            for (BlockPos offset : BlockPos.betweenClosed(0, 0, 0, 4, 3, 4)) {
                boolean inside = offset.getX() > 0 && offset.getX() < 4 && offset.getZ() > 0 && offset.getZ() < 4;
                helper.setBlock(corner.offset(offset), offset.getY() < 2 ? GTBlocks.CASING_PALLADIUM_SUBSTATION.get()
                        : inside && offset.getY() == 2 ? GTBlocks.BATTERY_LAPOTRONIC_EV.get() : GTBlocks.CASING_LAMINATED_GLASS.get());
            }
            place(helper, corner.offset(1, 0, 0), GTMachines.MAINTENANCE_HATCH.getBlock(), Direction.NORTH, MetaMachine.class);
            NotifiableEnergyContainer input = place(helper, corner.offset(3, 0, 0), GTMachines.ENERGY_INPUT_HATCH[GTValues.LV].getBlock(), Direction.NORTH,
                    EnergyHatchPartMachine.class).energyContainer;
            NotifiableEnergyContainer hatch = place(helper, corner.offset(4, 1, 4), GTMachines.ENERGY_OUTPUT_HATCH[GTValues.LV].getBlock(), Direction.SOUTH,
                    EnergyHatchPartMachine.class).energyContainer;
            PowerSubstationMachine controller = place(helper, corner.offset(2, 0, 0), GTMultiMachines.POWER_SUBSTATION.getBlock(), Direction.NORTH, PowerSubstationMachine.class);
            controller.checkAndFormStructure();
            helper.assertTrue(controller.isFormed(), "the power substation should form");
            controller.getEnergyBank().fill(STORED);
            // It starts to work when a cable brings the first energy.
            input.acceptEnergyFromNetwork(Direction.NORTH, GTValues.V[GTValues.LV], 1);
            return new Substation(controller, hatch);
        }

        // In the store and in the hatch.
        long energy() {
            return this.stored() + this.hatch.getEnergyStored();
        }

        long stored() {
            return this.controller.getEnergyBank().getStored().longValueExact();
        }
    }

    // A power substation keeps what it has, like an induction matrix. But nothing goes in or out, not even to armor that is
    // charged from it from afar.
    private static void empStopsPowerSubstation(GameTestHelper helper) {
        BlockPos corner = new BlockPos(3, 1, 3);
        Substation substation = Substation.build(helper, corner);
        long[] stored = new long[1];
        helper.startSequence()
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(substation.hatch.getEnergyStored() > 0, "the hatch should have energy before the EMP");
                    pulse(helper, corner.offset(2, 3, 2));
                    stored[0] = substation.stored();
                    helper.assertTrue(stored[0] > 0, "the substation should hold energy");
                })
                .thenExecuteFor(EmpGameTests.TICKS - 2, () -> {
                    helper.assertValueEqual(substation.hatch.getEnergyStored(), 0L, "EU in the hatch during the EMP");
                    helper.assertValueEqual(substation.controller.getEnergyBank().drain(1000), 0L, "EU that armor gets during the EMP");
                    helper.assertValueEqual(substation.stored(), stored[0], "EU in the substation during the EMP");
                })
                .thenExecuteAfter(10, () -> {
                    helper.assertTrue(substation.hatch.getEnergyStored() > 0, "the hatch should have energy again");
                    helper.assertValueEqual(substation.controller.getEnergyBank().drain(1000), 1000L, "EU that armor gets again");
                })
                .thenSucceed();
    }

    // An EMP that reaches a hatch, but not the substation: the energy the hatch doesn't take is still there afterwards.
    private static void empStopsHatchOnly(GameTestHelper helper) {
        BlockPos corner = new BlockPos(3, 1, 3);
        Substation substation = Substation.build(helper, corner);
        long[] stored = new long[1];
        helper.startSequence()
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(substation.hatch.getEnergyStored() > 0, "the hatch should have energy before the EMP");
                    pulse(helper, corner.offset(8, 1, 8));
                    helper.assertTrue(substation.controller.getEnergyBank().drain(1) == 1, "the substation should be out of reach");
                    helper.assertValueEqual(substation.hatch.getEnergyStored(), 0L, "EU in the hatch during the EMP");
                    stored[0] = substation.stored();
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertValueEqual(substation.hatch.getEnergyStored(), 0L, "EU in the hatch during the EMP");
                    long lost = stored[0] - substation.energy();
                    helper.assertTrue(lost <= 25 * substation.controller.getPassiveDrain(), "the substation lost " + lost + " EU to a hatch that takes none");
                })
                .thenSucceed();
    }

    // Armor with a battery installed and batteries lose a share of their charge, stacks of batteries as well, although
    // GregTech itself moves no energy in or out of them.
    private static void empDrainsGear(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack chestplate = GTItems.NANO_CHESTPLATE.asStack();
        install(helper, chestplate, GTItemModules.BATTERY.value(), charged(GTItems.BATTERY_EV_VANADIUM.asStack()));
        ItemStack batteries = charged(GTItems.BATTERY_LV_SODIUM.asStack());
        batteries.setCount(4);
        long armor = charge(chestplate);
        long battery = charge(batteries);
        helper.assertTrue(armor > 0 && battery > 0, "the gear should have energy before the EMP");
        player.setItemSlot(EquipmentSlot.CHEST, chestplate);
        player.getInventory().setItem(9, batteries);
        helper.assertTrue(EmpZone.drainGear(player, 25), "there was gear to drain");
        helper.assertValueEqual(charge(player.getItemBySlot(EquipmentSlot.CHEST)), armor - armor / 4, "EU in the armor");
        helper.assertValueEqual(charge(player.getInventory().getItem(9)), battery - battery / 4, "EU in each battery");
        helper.assertValueEqual(player.getInventory().getItem(9).getCount(), 4, "batteries");
        helper.assertTrue(EmpZone.drainGear(player, 100), "there still was gear to drain");
        helper.assertValueEqual(charge(player.getItemBySlot(EquipmentSlot.CHEST)), 0L, "EU in the armor");
        helper.assertFalse(EmpZone.drainGear(player, 100), "nothing is left to drain");
        helper.succeed();
    }

    // Installs a module in GregTech's armor.
    private static void install(GameTestHelper helper, ItemStack armor, ItemModule module, ItemStack item) {
        helper.assertTrue(GTCapabilityHelper.getModularItem(armor).attach(module, item, false) != null, "the armor should take " + module.getId());
    }

    // Several charged energy shields absorb most of a bullet, half of a rocket's blast and little of a missile's together
    // (D110), but everything else as usual.
    private static void shieldAbsorbsPart(GameTestHelper helper) {
        LivingEntity wearer = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, new BlockPos(2, 1, 2));
        wearer.setItemSlot(EquipmentSlot.CHEST, shield(helper, GTItems.QUANTUM_CHESTPLATE.asStack()));
        wearer.setItemSlot(EquipmentSlot.LEGS, shield(helper, GTItems.QUANTUM_LEGGINGS.asStack()));
        Map<ResourceKey<DamageType>, Float> left = Map.of(ModDamageTypes.BULLET, 5.0F, ModDamageTypes.ROCKET, 10.0F, ModDamageTypes.MISSILE, 18.0F, DamageTypes.CACTUS, 0.0F);
        left.forEach((type, expected) -> {
            LivingIncomingDamageEvent event = new LivingIncomingDamageEvent(wearer, new DamageContainer(helper.getLevel().damageSources().source(type), 20.0F));
            NeoForge.EVENT_BUS.post(event);
            helper.assertValueEqual(event.getAmount(), expected, "what the shields leave of 20 points of " + type.identifier() + " damage");
        });
        helper.succeed();
    }

    private static ItemStack shield(GameTestHelper helper, ItemStack armor) {
        install(helper, armor, GTItemModules.DAMAGE_BLOCK[GTValues.LuV].value(), ItemStack.EMPTY);
        install(helper, armor, GTItemModules.BATTERY.value(), charged(GTItems.ENERGY_LAPOTRONIC_ORB.asStack()));
        return armor;
    }

    private static LivingEntity wear(GameTestHelper helper, BlockPos pos, ItemStack head, ItemStack chest, ItemStack legs, ItemStack feet) {
        // What it wears only counts once it has ticked.
        TestServer.keepTicking(helper, pos);
        LivingEntity wearer = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, pos);
        wearer.setItemSlot(EquipmentSlot.HEAD, head);
        wearer.setItemSlot(EquipmentSlot.CHEST, chest);
        wearer.setItemSlot(EquipmentSlot.LEGS, legs);
        wearer.setItemSlot(EquipmentSlot.FEET, feet);
        return wearer;
    }

    // GregTech's best suit has more armor points than vanilla knows, but against our weapons it is no better than netherite
    // (D110). Everything else hurts its wearer less.
    private static void suitProtectsLikeNetherite(GameTestHelper helper) {
        LivingEntity suit = wear(helper, new BlockPos(1, 1, 2), GTItems.QUANTUM_HELMET.asStack(), GTItems.QUANTUM_CHESTPLATE.asStack(),
                GTItems.QUANTUM_LEGGINGS.asStack(), GTItems.QUANTUM_BOOTS.asStack());
        LivingEntity netherite = wear(helper, new BlockPos(3, 1, 2), new ItemStack(Items.NETHERITE_HELMET), new ItemStack(Items.NETHERITE_CHESTPLATE),
                new ItemStack(Items.NETHERITE_LEGGINGS), new ItemStack(Items.NETHERITE_BOOTS));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(suit.getArmorValue() > netherite.getArmorValue() && netherite.getArmorValue() == 20, "the armor should count"))
                .thenExecute(() -> {
                    for (ResourceKey<DamageType> type : List.of(ModDamageTypes.BULLET, ModDamageTypes.ROCKET, ModDamageTypes.MISSILE)) {
                        helper.assertValueEqual(hurt(helper, suit, type), hurt(helper, netherite, type), type.identifier() + " damage in the suit, compared to netherite");
                    }
                    helper.assertTrue(hurt(helper, suit, DamageTypes.MOB_ATTACK) < hurt(helper, netherite, DamageTypes.MOB_ATTACK), "a zombie should hurt less in the suit");
                })
                .thenSucceed();
    }

    // How much of 18 points of damage gets through.
    private static float hurt(GameTestHelper helper, LivingEntity wearer, ResourceKey<DamageType> type) {
        wearer.setHealth(wearer.getMaxHealth());
        wearer.damageCooldownTime = 0;
        wearer.hurtServer(helper.getLevel(), helper.getLevel().damageSources().source(type), 18.0F);
        helper.assertTrue(wearer.getHealth() < wearer.getMaxHealth(), type.identifier() + " damage should get through");
        return wearer.getMaxHealth() - wearer.getHealth();
    }

    // Even the smallest missile kills whoever it hits, also in GregTech's best suit with two charged shields (D90, D110).
    private static void suitDoesNotStopMissiles(GameTestHelper helper) {
        BlockPos pos = new BlockPos(8, 1, 8);
        helper.setBlock(pos.below(), Blocks.OBSIDIAN);
        LivingEntity wearer = wear(helper, pos, GTItems.QUANTUM_HELMET.asStack(), shield(helper, GTItems.QUANTUM_CHESTPLATE.asStack()),
                shield(helper, GTItems.QUANTUM_LEGGINGS.asStack()), GTItems.QUANTUM_BOOTS.asStack());
        MissileFlight flight = MissileManager.launch(helper.getLevel(), MissileType.EXPLOSIVE, 1, helper.absolutePos(BlockPos.ZERO), helper.absolutePos(pos), null);
        helper.succeedWhen(() -> {
            helper.assertTrue(MissileData.get(helper.getLevel().getServer()).find(flight.id()) == null, "the missile should have hit");
            helper.assertTrue(wearer.isDeadOrDying(), "the wearer should be dead, but has " + wearer.getHealth() + " health left");
        });
    }

    // A world accelerator speeds up our generator, but not the clock of a supply crate, which would open at once (D111).
    private static void acceleratorKeepsOff(GameTestHelper helper) {
        BlockPos pos = new BlockPos(4, 1, 4);
        WorldAcceleratorMachine accelerator = place(helper, pos, GTMachines.WORLD_ACCELERATOR[GTValues.EV].getBlock(), Direction.NORTH, WorldAcceleratorMachine.class);
        Player engineer = helper.makeMockPlayer(GameType.SURVIVAL);
        engineer.setItemInHand(InteractionHand.MAIN_HAND, ToolHelper.get(GTToolType.SCREWDRIVER, GTMaterials.Steel));
        accelerator.onToolClick(new ExtendedUseOnContext(engineer, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(accelerator.getBlockPos()), Direction.UP, accelerator.getBlockPos(), false)));
        helper.assertFalse(accelerator.isRandomTickMode(), "the screwdriver should set it to blocks");
        helper.setBlock(pos.east(), ModBlocks.COMBUSTION_GENERATOR.get());
        CombustionGeneratorBlockEntity generator = helper.getBlockEntity(pos.east(), CombustionGeneratorBlockEntity.class);
        generator.setItem(CombustionGeneratorBlockEntity.FUEL_SLOT, new ItemStack(Items.COAL, 4));
        helper.setBlock(pos.west(), SupplyCrateBlock.stateFor(CrateRarity.COMMON));
        SupplyCrateBlockEntity crate = helper.getBlockEntity(pos.west(), SupplyCrateBlockEntity.class);
        crate.fill(CrateRarity.COMMON, 1L, helper.getLevel().getGameTime() + 10_000);
        TestPlayer player = TestPlayers.joined(helper, "fast_player", pos.west(3));
        player.setNoGravity(true);
        int ticks = 60;
        helper.assertTrue(ServerConfig.HOLD_SECONDS.getAsInt() * 20 < ticks * 16, "this test should be long enough to open an accelerated crate");
        helper.startSequence()
                .thenExecuteFor(ticks, () -> accelerator.energyContainer.setEnergyStored(accelerator.energyContainer.getEnergyCapacity()))
                .thenExecute(() -> {
                    boolean open = crate.canOpen(player);
                    player.leave();
                    helper.assertFalse(open, "the crate shouldn't open earlier next to a world accelerator");
                    int usual = ticks * PowerConfig.generatorOutput();
                    helper.assertTrue(generator.energy().getAmountAsLong() > 5 * usual, "the generator should run faster, but made " + generator.energy().getAmountAsLong()
                            + " FE instead of " + usual);
                })
                .thenSucceed();
    }

    // GregTech's cables give FE to our blocks, 4 for each EU, straight or through our cables.
    private static void cablesPowerOurs(GameTestHelper helper) {
        BlockPos straight = new BlockPos(2, 1, 4);
        BlockPos through = new BlockPos(2, 1, 1);
        helper.setBlock(straight.east(2), ModBlocks.RADAR.get());
        helper.setBlock(through.east(2), ModBlocks.FE_CABLE.get());
        helper.setBlock(through.east(3), ModBlocks.CHARGING_STATION.get());
        List<BatteryBufferMachine> buffers = List.of(powerLine(helper, straight), powerLine(helper, through));
        EnergyBuffer radar = helper.getBlockEntity(straight.east(2), RadarBlockEntity.class).energy();
        EnergyBuffer station = helper.getBlockEntity(through.east(3), ChargingStationBlockEntity.class).energy();
        long full = charge(buffers.getFirst().getBatteryInventory().getStackInSlot(0));
        helper.startSequence()
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(radar.getAmountAsLong() > 0, "the radar should get FE");
                    helper.assertTrue(station.getAmountAsLong() > 0, "the charging station should get FE through our cable");
                    long spent = full - charge(buffers.getLast().getBatteryInventory().getStackInSlot(0));
                    helper.assertTrue(station.getAmountAsLong() <= 4 * spent, "it should get no more than 4 FE for each EU, not " + station.getAmountAsLong()
                            + " for " + spent);
                })
                .thenSucceed();
    }

    // A full battery in a buffer, with a cable to its east.
    private static BatteryBufferMachine powerLine(GameTestHelper helper, BlockPos pos) {
        BatteryBufferMachine buffer = place(helper, pos, GTMachines.BATTERY_BUFFER_4[GTValues.LV].getBlock(), Direction.EAST, BatteryBufferMachine.class);
        buffer.getBatteryInventory().setStackInSlot(0, charged(GTItems.BATTERY_LV_SODIUM.asStack()));
        helper.setBlock(pos.east(), GTMaterialBlocks.CABLE_BLOCKS.get(TagPrefix.cableGtSingle.value(), GTMaterials.Tin.value()).get());
        CableBlockEntity cable = helper.getBlockEntity(pos.east(), CableBlockEntity.class);
        cable.setConnection(Direction.WEST, true, false);
        cable.setConnection(Direction.EAST, true, false);
        return buffer;
    }

    // A missile between a line of cables and a power substation: what is broken is off the network, and the rest doesn't work
    // on as if nothing had happened.
    private static void blastCutsPower(GameTestHelper helper) {
        Substation substation = Substation.build(helper, StorageGameTests.CENTER.offset(2, -1, -2));
        BlockPos pos = StorageGameTests.CENTER.offset(-1, -1, 0);
        place(helper, pos.east(), GTMachines.MACERATOR[GTValues.LV].getBlock(), Direction.NORTH, TieredEnergyMachine.class);
        powerLine(helper, pos.west());
        LevelEnergyNet cables = LevelEnergyNet.getOrCreate(helper.getLevel());
        helper.startSequence()
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(cables.getNetFromPos(helper.absolutePos(pos)) != null, "the cable should be on a network");
                    StorageGameTests.blast(helper);
                })
                .thenExecuteAfter(40, () -> {
                    helper.assertBlockPresent(Blocks.AIR, pos);
                    helper.assertTrue(cables.getNetFromPos(helper.absolutePos(pos)) == null, "the cable should be off the network");
                    helper.assertFalse(substation.controller.isFormed(), "half a power substation shouldn't work");
                })
                .thenSucceed();
    }

    private GregTechGameTests() {
    }
}
