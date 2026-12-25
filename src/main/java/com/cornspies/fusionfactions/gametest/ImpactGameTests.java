package com.cornspies.fusionfactions.gametest;

import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.industry.Machine;
import com.cornspies.fusionfactions.industry.ProcessingMachineBlockEntity;
import com.cornspies.fusionfactions.missile.MissileData;
import com.cornspies.fusionfactions.missile.MissileEntity;
import com.cornspies.fusionfactions.missile.MissileFlight;
import com.cornspies.fusionfactions.missile.MissileLauncherBlockEntity;
import com.cornspies.fusionfactions.missile.MissileManager;
import com.cornspies.fusionfactions.missile.MissileType;
import com.cornspies.fusionfactions.power.ChargingStationBlockEntity;
import com.cornspies.fusionfactions.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// What missiles do where they come down (DESIGN.md §6.5, §6.6): whom a blast hurts, what stops it, what an EMP drains.
// Whole flights, like MissileGameTests, which registers these.
public final class ImpactGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> TESTS = List.of(
            TEST_FUNCTIONS.register("blast_hurts_around_target", () -> ImpactGameTests::blastHurtsAroundTarget),
            TEST_FUNCTIONS.register("breaching_goes_through_water", () -> ImpactGameTests::breachingGoesThroughWater),
            TEST_FUNCTIONS.register("emp_drains_machines", () -> ImpactGameTests::empDrainsMachines),
            TEST_FUNCTIONS.register("claims_stop_missiles", () -> ImpactGameTests::claimsStopMissiles),
            TEST_FUNCTIONS.register("missiles_arrive_together", () -> ImpactGameTests::missilesArriveTogether),
            TEST_FUNCTIONS.register("descent_starts_above_roof", () -> ImpactGameTests::descentStartsAboveRoof));

    // A floor of obsidian, which only breaching missiles break. Returns its middle.
    private static BlockPos floor(GameTestHelper helper, int radius) {
        BlockPos middle = new BlockPos(8, -3, 8);
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                helper.setBlock(middle.offset(x, 0, z), Blocks.OBSIDIAN);
            }
        }
        return middle;
    }

    private static Pig toughPig(GameTestHelper helper, BlockPos pos) {
        Pig pig = helper.spawn(EntityTypes.PIG, pos);
        pig.setNoAi(true);
        pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000.0);
        pig.setHealth(1000.0F);
        return pig;
    }

    // A missile falls two blocks per tick. Marked one block lower, it reaches the floor in the middle of a step instead of
    // at the end of one, and its blast is right on the surface.
    private static MissileFlight launchBetweenSteps(GameTestHelper helper, MissileType type, int tier, BlockPos target) {
        return launchAt(helper, type, tier, target.below());
    }

    private static MissileFlight launchAt(GameTestHelper helper, MissileType type, int tier, BlockPos target) {
        return MissileManager.launch(helper.getLevel(), type, tier, helper.absolutePos(BlockPos.ZERO), helper.absolutePos(target), null);
    }

    private static void assertLanded(GameTestHelper helper, MissileFlight flight) {
        helper.assertTrue(MissileData.get(helper.getLevel().getServer()).find(flight.id()) == null, "the missile should have hit");
    }

    // An explosive missile hurts those around the block it hits, the more the closer they are, but nobody behind a wall
    // it doesn't break.
    private static void blastHurtsAroundTarget(GameTestHelper helper) {
        BlockPos target = floor(helper, 6);
        Pig near = toughPig(helper, target.offset(2, 1, 0));
        Pig far = toughPig(helper, target.offset(5, 1, 0));
        Pig hidden = toughPig(helper, target.offset(-4, 1, 0));
        for (int z = -2; z <= 2; z++) {
            for (int y = 1; y <= 3; y++) {
                helper.setBlock(target.offset(-3, y, z), Blocks.OBSIDIAN);
            }
        }
        MissileFlight flight = launchAt(helper, MissileType.EXPLOSIVE, 1, target);
        helper.succeedWhen(() -> {
            assertLanded(helper, flight);
            float nearDamage = 1000.0F - near.getHealth();
            float farDamage = 1000.0F - far.getHealth();
            float hiddenDamage = 1000.0F - hidden.getHealth();
            helper.assertTrue(nearDamage >= 30.0F, "2 blocks from the impact the damage should be deadly, not " + nearDamage);
            helper.assertTrue(farDamage >= 10.0F && farDamage < nearDamage, "5 blocks away it should be less, but not " + farDamage);
            helper.assertTrue(hiddenDamage <= 1.0F, "behind a wall there should be next to none, not " + hiddenDamage);
        });
    }

    // Water stops ordinary blasts, but doesn't save obsidian from a breaching missile.
    private static void breachingGoesThroughWater(GameTestHelper helper) {
        BlockPos target = floor(helper, 3);
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                boolean rim = Math.max(Math.abs(x), Math.abs(z)) == 3;
                helper.setBlock(target.offset(x, 1, z), rim ? Blocks.OBSIDIAN : Blocks.WATER);
            }
        }
        MissileFlight flight = launchBetweenSteps(helper, MissileType.BREACHING, 1, target);
        helper.succeedWhen(() -> {
            assertLanded(helper, flight);
            helper.assertBlockNotPresent(Blocks.OBSIDIAN, target);
        });
    }

    // An EMP takes all FE from machines and chargers too, although they give none away.
    private static void empDrainsMachines(GameTestHelper helper) {
        BlockPos target = floor(helper, 3);
        BlockPos assemblerPos = target.offset(2, 1, 0);
        BlockPos stationPos = target.offset(-2, 1, 0);
        helper.setBlock(assemblerPos, ModBlocks.machine(Machine.ASSEMBLER));
        helper.setBlock(stationPos, ModBlocks.CHARGING_STATION.get());
        ProcessingMachineBlockEntity assembler = helper.getBlockEntity(assemblerPos, ProcessingMachineBlockEntity.class);
        ChargingStationBlockEntity station = helper.getBlockEntity(stationPos, ChargingStationBlockEntity.class);
        MissileGameTests.charge(assembler.energy(), 40_000);
        MissileGameTests.charge(station.energy(), 40_000);
        MissileFlight flight = launchAt(helper, MissileType.EMP, 1, target);
        helper.succeedWhen(() -> {
            assertLanded(helper, flight);
            helper.assertValueEqual(assembler.energy().getAmountAsLong(), 0L, "FE left in the assembler");
            helper.assertValueEqual(station.energy().getAmountAsLong(), 0L, "FE left in the charging station");
        });
    }

    // A claim mod that cancels explosions keeps out every type of missile.
    private static void claimsStopMissiles(GameTestHelper helper) {
        BlockPos target = floor(helper, 3);
        BlockPos launcherPos = target.offset(2, 1, 0);
        BlockPos planks = target.offset(-1, 1, 0);
        helper.setBlock(launcherPos, ModBlocks.MISSILE_LAUNCHER.get());
        helper.setBlock(planks, Blocks.OAK_PLANKS);
        MissileLauncherBlockEntity launcher = helper.getBlockEntity(launcherPos, MissileLauncherBlockEntity.class);
        MissileGameTests.charge(launcher.energy(), 40_000);
        long before = launcher.energy().getAmountAsLong();
        Vec3 middle = Vec3.atCenterOf(helper.absolutePos(target));
        Consumer<ExplosionEvent.Start> claim = event -> {
            if (event.getExplosion().center().closerThan(middle, 16.0)) {
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(ExplosionEvent.Start.class, claim);
        List<MissileFlight> flights = List.of(launchAt(helper, MissileType.EXPLOSIVE, 1, target), launchAt(helper, MissileType.BREACHING, 1, target),
                launchAt(helper, MissileType.INCENDIARY, 1, target), launchAt(helper, MissileType.EMP, 1, target));
        helper.startSequence()
                .thenWaitUntil(() -> flights.forEach(flight -> assertLanded(helper, flight)))
                .thenExecuteAfter(2, () -> {
                    NeoForge.EVENT_BUS.unregister(claim);
                    helper.assertBlockPresent(Blocks.OBSIDIAN, target);
                    helper.assertBlockPresent(Blocks.OAK_PLANKS, planks);
                    helper.assertValueEqual(launcher.energy().getAmountAsLong(), before, "FE in the claimed launcher");
                })
                .thenSucceed();
    }

    // Missiles that come down at the same moment all go off, instead of destroying each other.
    private static void missilesArriveTogether(GameTestHelper helper) {
        BlockPos target = floor(helper, 3);
        Vec3 middle = Vec3.atCenterOf(helper.absolutePos(target));
        int[] blasts = new int[1];
        Consumer<ExplosionEvent.Detonate> counter = event -> {
            if (event.getExplosion().center().closerThan(middle, 4.0)) {
                blasts[0]++;
            }
        };
        NeoForge.EVENT_BUS.addListener(ExplosionEvent.Detonate.class, counter);
        List<MissileFlight> flights = Stream.generate(() -> launchBetweenSteps(helper, MissileType.EXPLOSIVE, 1, target)).limit(4).toList();
        helper.startSequence()
                .thenWaitUntil(() -> flights.forEach(flight -> assertLanded(helper, flight)))
                .thenExecuteAfter(2, () -> {
                    NeoForge.EVENT_BUS.unregister(counter);
                    helper.assertValueEqual(blasts[0], flights.size(), "missiles that went off at the target");
                })
                .thenSucceed();
    }

    // The marked block can lie deep under a base. The missile still comes down from high above the roof, so there is time
    // to see it and to shoot at it.
    private static void descentStartsAboveRoof(GameTestHelper helper) {
        BlockPos target = floor(helper, 1);
        int roof = 60;
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                helper.setBlock(target.offset(x, roof, z), Blocks.OBSIDIAN);
            }
        }
        ServerLevel level = helper.getLevel();
        BlockPos absolute = helper.absolutePos(target);
        AABB column = new AABB(absolute).inflate(2.0, 400.0, 2.0);
        double[] highest = { 0.0 };
        helper.onEachTick(() -> {
            for (MissileEntity missile : level.getEntitiesOfClass(MissileEntity.class, column, MissileEntity::isDescending)) {
                highest[0] = Math.max(highest[0], missile.getY() - absolute.getY() - roof);
            }
        });
        MissileFlight flight = launchAt(helper, MissileType.EXPLOSIVE, 1, target);
        helper.succeedWhen(() -> {
            assertLanded(helper, flight);
            helper.assertTrue(highest[0] >= MissileFlight.DESCENT_HEIGHT - 5, "the missile should appear about " + MissileFlight.DESCENT_HEIGHT
                    + " blocks above the roof, not " + highest[0]);
        });
    }

    private ImpactGameTests() {
    }
}
