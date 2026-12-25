package com.cornspies.fusionfactions.gametest;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.Set;

import com.cornspies.fusionfactions.compat.mekanism.MekaSuitModules;
import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.gametest.TestPlayers.TestPlayer;
import com.cornspies.fusionfactions.industry.Machine;
import com.cornspies.fusionfactions.missile.MissileData;
import com.cornspies.fusionfactions.missile.MissileFlight;
import com.cornspies.fusionfactions.missile.MissileManager;
import com.cornspies.fusionfactions.missile.MissileType;
import com.cornspies.fusionfactions.registry.ModBlocks;
import com.cornspies.fusionfactions.registry.ModEntityTypes;
import com.cornspies.fusionfactions.weapon.LockWarning;
import com.cornspies.fusionfactions.weapon.ModDamageTypes;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.machines.GTMultiMachines;
import com.gregtechceu.gtceu.common.machine.electric.BatteryBufferMachine;

import mekanism.api.event.MekanismTeleportEvent;
import mekanism.api.gear.IModuleHelper;
import mekanism.common.content.gear.ModuleContainer;
import mekanism.common.item.gear.ItemMekaSuitArmor;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.machine.TileEntityDigitalMiner;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.transaction.Transaction;

// What our game asks of Mekanism (D81): its gear and machines keep to our rules. These tests use Mekanism's own code, so
// they notice when an update of it changes something we count on.
public final class MekanismGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    // Whose machines the others shouldn't carry away.
    private static final List<String> MODS = List.of(FusionFactions.MODID, "mekanism", "gtceu");

    static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> TESTS = List.of(
            TEST_FUNCTIONS.register("suit_absorbs_part", () -> MekanismGameTests::suitAbsorbsPart),
            TEST_FUNCTIONS.register("digital_miner_keeps_off", () -> MekanismGameTests::digitalMinerKeepsOff),
            TEST_FUNCTIONS.register("cardboard_box_keeps_off", () -> MekanismGameTests::cardboardBoxKeepsOff),
            TEST_FUNCTIONS.register("cardboard_box_keeps_contents", () -> MekanismGameTests::cardboardBoxKeepsContents),
            TEST_FUNCTIONS.register("teleporters_keep_off", () -> MekanismGameTests::teleportersKeepOff),
            TEST_FUNCTIONS.register("no_teleport_out_of_a_fight", () -> MekanismGameTests::noTeleportOutOfFight),
            TEST_FUNCTIONS.register("threat_warning_unit", () -> MekanismGameTests::threatWarningUnit));

    // Need open sky and room for a blast.
    static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> MISSILE_TESTS = List.of(
            TEST_FUNCTIONS.register("suit_does_not_stop_missiles", () -> MekanismGameTests::suitDoesNotStopMissiles));

    // Puts on a complete, charged MekaSuit without any modules.
    private static LivingEntity wearSuit(LivingEntity entity) {
        Map<EquipmentSlot, Item> suit = Map.of(EquipmentSlot.HEAD, MekanismItems.MEKASUIT_HELMET.get(), EquipmentSlot.CHEST, MekanismItems.MEKASUIT_BODYARMOR.get(),
                EquipmentSlot.LEGS, MekanismItems.MEKASUIT_PANTS.get(), EquipmentSlot.FEET, MekanismItems.MEKASUIT_BOOTS.get());
        suit.forEach((slot, item) -> {
            ItemStack stack = new ItemStack(item);
            stack.set(MekanismDataComponents.ATTACHED_ENERGY, 400L);
            entity.setItemSlot(slot, stack);
        });
        return entity;
    }

    // A charged MekaSuit takes most of a bullet, half of a rocket's blast and little of a missile's (D90), not everything.
    private static void suitAbsorbsPart(GameTestHelper helper) {
        LivingEntity wearer = wearSuit(helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, new BlockPos(2, 1, 2)));
        Map<ResourceKey<DamageType>, Integer> percent = Map.of(ModDamageTypes.BULLET, 75, ModDamageTypes.ROCKET, 50, ModDamageTypes.MISSILE, 15);
        percent.forEach((type, expected) -> {
            float absorbed = ItemMekaSuitArmor.getDamageAbsorbed(wearer, helper.getLevel().damageSources().source(type), 4.0F);
            helper.assertValueEqual(Math.round(absorbed * 100.0F), expected, "percent of " + type.identifier() + " damage that the suit absorbs");
        });
        helper.succeed();
    }

    // Even the smallest missile kills whoever it hits, MekaSuit or not.
    private static void suitDoesNotStopMissiles(GameTestHelper helper) {
        BlockPos pos = new BlockPos(8, 1, 8);
        helper.setBlock(pos.below(), Blocks.OBSIDIAN);
        LivingEntity wearer = wearSuit(helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, pos));
        MissileFlight flight = MissileManager.launch(helper.getLevel(), MissileType.EXPLOSIVE, 1, helper.absolutePos(BlockPos.ZERO), helper.absolutePos(pos), null);
        helper.succeedWhen(() -> {
            helper.assertTrue(MissileData.get(helper.getLevel().getServer()).find(flight.id()) == null, "the missile should have hit");
            helper.assertTrue(wearer.isDeadOrDying(), "the wearer should be dead, but has " + wearer.getHealth() + " health left");
        });
    }

    // A Digital Miner digs our ores, but leaves our blocks, walls of obsidian and storage alone (D91): it reaches them from
    // 32 blocks away, through walls and with nobody there.
    private static void digitalMinerKeepsOff(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        for (DeferredHolder<Block, ? extends Block> block : ModBlocks.BLOCKS.getEntries()) {
            boolean ore = block.get() instanceof DropExperienceBlock;
            helper.assertValueEqual(TileEntityDigitalMiner.canBreakBlock(helper.getLevel(), pos, block.get().defaultBlockState()), ore,
                    "whether a digital miner takes " + block.getId());
        }
        for (Block block : List.of(Blocks.OBSIDIAN, Blocks.CRYING_OBSIDIAN, Blocks.CHEST, Blocks.BARREL, Blocks.SHULKER_BOX,
                MekanismBlocks.REFINED_OBSIDIAN_BLOCK.value(), MekanismBlocks.PERSONAL_CHEST.value())) {
            helper.assertFalse(TileEntityDigitalMiner.canBreakBlock(helper.getLevel(), pos, block.defaultBlockState()),
                    "a digital miner should leave " + block + " alone");
        }
        // Nor the machines, cables and storage of the mods we need, whatever they add.
        List<Block> taken = BuiltInRegistries.BLOCK.stream().filter(block -> block.defaultBlockState().hasBlockEntity() && !(block instanceof SignBlock))
                .filter(block -> MODS.contains(BuiltInRegistries.BLOCK.getKey(block).getNamespace()))
                .filter(block -> TileEntityDigitalMiner.canBreakBlock(helper.getLevel(), pos, block.defaultBlockState())).toList();
        helper.assertTrue(taken.isEmpty(), "a digital miner should leave these alone, too: " + taken);
        helper.assertTrue(TileEntityDigitalMiner.canBreakBlock(helper.getLevel(), pos, Blocks.IRON_ORE.defaultBlockState()), "it should still dig ores");
        helper.succeed();
    }

    // A cardboard box picks up a machine with everything in it, but no missile block and no part of a multiblock (D91).
    private static void cardboardBoxKeepsOff(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        List<Block> kept = List.of(ModBlocks.MISSILE_LAUNCHER.get(), ModBlocks.SILO_CASING.get(), ModBlocks.SILO_HATCH.get(), ModBlocks.SILO_CONTROLLER.get(),
                ModBlocks.RADAR.get(), ModBlocks.INTERCEPTOR.get(), ModBlocks.SUPPLY_CRATE.get(), MekanismBlocks.DYNAMIC_TANK.value(),
                GTMultiMachines.POWER_SUBSTATION.getBlock());
        for (Block block : kept) {
            helper.setBlock(pos, block);
            box(helper, player, pos);
            helper.assertBlockPresent(block, pos);
        }
        helper.setBlock(pos, ModBlocks.machine(Machine.ASSEMBLER));
        helper.assertTrue(box(helper, player, pos).consumesAction(), "the box should take an assembler");
        helper.assertBlockPresent(MekanismBlocks.CARDBOARD_BOX.value(), pos);
        helper.succeed();
    }

    // A machine of GregTech's goes into a cardboard box with what is in its slots, and comes out with it, once.
    private static void cardboardBoxKeepsContents(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        GregTechGameTests.place(helper, pos, GTMachines.BATTERY_BUFFER_4[GTValues.LV].getBlock(), Direction.EAST, BatteryBufferMachine.class).getBatteryInventory()
                .setStackInSlot(0, GTItems.BATTERY_LV_SODIUM.asStack());
        TestPlayer player = TestPlayers.joined(helper, "box_player", pos.south(2));
        box(helper, player, pos);
        BlockState box = helper.getBlockState(pos);
        player.setShiftKeyDown(true);
        BlockPos at = helper.absolutePos(pos);
        box.useWithoutItem(helper.getLevel(), player, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
        player.leave();
        helper.assertTrue(box.is(MekanismBlocks.CARDBOARD_BOX), "the box should take the battery buffer");
        ItemStack battery = helper.getBlockEntity(pos, BatteryBufferMachine.class).getBatteryInventory().getStackInSlot(0);
        helper.assertTrue(battery.is(GTItems.BATTERY_LV_SODIUM.asItem()), "the battery should still be in the buffer, but there is " + battery);
        helper.assertItemEntityNotPresent(battery.getItem(), pos, 4);
        helper.succeed();
    }

    // Uses an empty cardboard box on a block.
    static InteractionResult box(GameTestHelper helper, Player player, BlockPos pos) {
        ItemStack box = new ItemStack(MekanismBlocks.CARDBOARD_BOX);
        player.setItemInHand(InteractionHand.MAIN_HAND, box);
        BlockPos at = helper.absolutePos(pos);
        return box.onItemUseFirst(new UseOnContext(helper.getLevel(), player, InteractionHand.MAIN_HAND, box,
                new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
    }

    // Nothing of ours that flies or falls goes through a teleporter (D91).
    private static void teleportersKeepOff(GameTestHelper helper) {
        for (DeferredHolder<EntityType<?>, ? extends EntityType<?>> type : ModEntityTypes.ENTITY_TYPES.getEntries()) {
            helper.assertTrue(type.is(Tags.EntityTypes.TELEPORTING_NOT_SUPPORTED), type.getId() + " should not be teleported");
        }
        helper.succeed();
    }

    // Whoever hurt another player, or was hurt by one, can't use a teleporter for a while, nor can what they ride on (D100).
    private static void noTeleportOutOfFight(GameTestHelper helper) {
        // Far from every supply drop of the other tests.
        BlockPos start = new BlockPos(4000, 1, 4000);
        TestPlayer attacker = TestPlayers.joined(helper, "fight_attacker", start);
        TestPlayer victim = TestPlayers.joined(helper, "fight_victim", start.east(3));
        TestPlayer bystander = TestPlayers.joined(helper, "fight_bystander", start.east(6));
        helper.assertTrue(mayTeleport(helper, attacker, start.east(500)), "before the fight");
        // Players can't be hurt until their client has loaded the world, which these never say, so the server waits for three seconds.
        helper.runAfterDelay(70, () -> {
            helper.assertTrue(victim.hurtServer(helper.getLevel(), helper.getLevel().damageSources().playerAttack(attacker), 1.0F), "the hit should hurt");
            helper.assertFalse(mayTeleport(helper, attacker, start.east(500)), "the attacker shouldn't get away");
            helper.assertFalse(mayTeleport(helper, victim, start.east(500)), "nor the victim");
            helper.assertTrue(victim.wasTold("out of a fight"), "they should hear why");
            helper.assertTrue(mayTeleport(helper, bystander, start.east(500)), "the bystander isn't in the fight");
            victim.getAbilities().instabuild = true;
            helper.assertTrue(mayTeleport(helper, victim, start.east(500)), "in creative mode it doesn't matter");
            for (TestPlayer player : List.of(attacker, victim, bystander)) {
                player.leave();
            }
            helper.succeed();
        });
    }

    // Whether our mod lets one of Mekanism's teleporters take an entity to a position of the test.
    static boolean mayTeleport(GameTestHelper helper, Entity entity, BlockPos target) {
        return !NeoForge.EVENT_BUS.post(new MekanismTeleportEvent.Teleporter(entity, helper.absolutePos(target), helper.getLevel(), 0)).isCanceled();
    }

    // Only the MekaSuit's helmet takes our unit, and it warns as long as there is charge (D101).
    private static void threatWarningUnit(GameTestHelper helper) {
        helper.assertTrue(IModuleHelper.INSTANCE.getSupportedItems(MekaSuitModules.THREAT_WARNING_UNIT).equals(Set.of(MekanismItems.MEKASUIT_HELMET.get())),
                "gear that takes the unit");
        ItemStack helmet = new ItemStack(MekanismItems.MEKASUIT_HELMET.get());
        helmet.set(MekanismDataComponents.ATTACHED_ENERGY, 400L);
        helper.assertFalse(MekaSuitModules.warnsOfThreats(helmet), "a helmet without the unit shouldn't warn");
        ItemAccess access = ItemAccess.forStack(helmet);
        try (Transaction transaction = Transaction.openRoot()) {
            int installed = ((ModuleContainer) IModuleHelper.INSTANCE.getModuleContainer(helmet)).addModule(helper.getLevel().registryAccess(), access,
                    MekaSuitModules.THREAT_WARNING_UNIT, 1, transaction);
            helper.assertValueEqual(installed, 1, "installed units");
            transaction.commit();
        }
        ItemStack equipped = access.getResource().toStack();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemSlot(EquipmentSlot.HEAD, equipped);
        helper.assertTrue(LockWarning.hasGear(player), "the helmet should warn with the unit");
        equipped.set(MekanismDataComponents.ATTACHED_ENERGY, 0L);
        helper.assertFalse(LockWarning.hasGear(player), "but not without any charge");
        helper.succeed();
    }

    private MekanismGameTests() {
    }
}
