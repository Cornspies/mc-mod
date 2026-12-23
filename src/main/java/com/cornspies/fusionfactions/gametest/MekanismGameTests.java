package com.cornspies.fusionfactions.gametest;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.industry.Machine;
import com.cornspies.fusionfactions.missile.MissileData;
import com.cornspies.fusionfactions.missile.MissileFlight;
import com.cornspies.fusionfactions.missile.MissileManager;
import com.cornspies.fusionfactions.missile.MissileType;
import com.cornspies.fusionfactions.registry.ModBlocks;
import com.cornspies.fusionfactions.registry.ModEntityTypes;
import com.cornspies.fusionfactions.weapon.ModDamageTypes;

import mekanism.api.chemical.ChemicalIds;
import mekanism.api.chemical.ChemicalStack;
import mekanism.common.item.gear.ItemMekaSuitArmor;
import mekanism.common.recipe.MekanismRecipeType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.machine.TileEntityDigitalMiner;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceKey;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// What our game asks of Mekanism (D81): its gear and machines keep to our rules. These tests use Mekanism's own code, so
// they notice when an update of it changes something we count on.
public final class MekanismGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> TESTS = List.of(
            TEST_FUNCTIONS.register("suit_absorbs_part", () -> MekanismGameTests::suitAbsorbsPart),
            TEST_FUNCTIONS.register("digital_miner_keeps_off", () -> MekanismGameTests::digitalMinerKeepsOff),
            TEST_FUNCTIONS.register("cardboard_box_keeps_off", () -> MekanismGameTests::cardboardBoxKeepsOff),
            TEST_FUNCTIONS.register("teleporters_keep_off", () -> MekanismGameTests::teleportersKeepOff),
            TEST_FUNCTIONS.register("lithium_comes_from_ore", () -> MekanismGameTests::lithiumComesFromOre));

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
        helper.assertTrue(TileEntityDigitalMiner.canBreakBlock(helper.getLevel(), pos, Blocks.IRON_ORE.defaultBlockState()), "it should still dig ores");
        helper.succeed();
    }

    // A cardboard box picks up a machine with everything in it, but no missile block and no part of a multiblock (D91).
    private static void cardboardBoxKeepsOff(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        List<Block> kept = List.of(ModBlocks.MISSILE_LAUNCHER.get(), ModBlocks.SILO_CASING.get(), ModBlocks.SILO_HATCH.get(), ModBlocks.SILO_CONTROLLER.get(),
                ModBlocks.RADAR.get(), ModBlocks.INTERCEPTOR.get(), ModBlocks.SUPPLY_CRATE.get(), MekanismBlocks.DYNAMIC_TANK.value());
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

    // There is one lithium dust, Mekanism's, and it comes from the ore of the deserts only (D92): lithium from salt water stays
    // a gas, for fusion reactors.
    private static void lithiumComesFromOre(GameTestHelper helper) {
        CompoundTag saved = new CompoundTag();
        saved.putString("id", "fusionfactions:lithium_dust");
        saved.putInt("count", 5);
        ItemStack loaded = ItemStack.CODEC.parse(helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE), saved).getOrThrow();
        helper.assertTrue(loaded.is(MekanismItems.LITHIUM_DUST.get()) && loaded.getCount() == 5,
                "our lithium dust in a world of 0.3.1 should turn into Mekanism's, not " + loaded);
        ChemicalStack lithium = new ChemicalStack(helper.getLevel().registryAccess().getOrThrow(ChemicalIds.LITHIUM), 1_000);
        helper.assertTrue(MekanismRecipeType.CRYSTALLIZING.getInputCache().findFirstRecipe(helper.getLevel(), lithium) == null,
                "a crystallizer should make nothing from lithium");
        helper.succeed();
    }

    private MekanismGameTests() {
    }
}
