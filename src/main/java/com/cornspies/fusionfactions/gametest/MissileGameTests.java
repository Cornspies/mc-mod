package com.cornspies.fusionfactions.gametest;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.MissileConfig;
import com.cornspies.fusionfactions.config.ServerConfig;
import com.cornspies.fusionfactions.missile.AbstractLauncherBlockEntity;
import com.cornspies.fusionfactions.missile.AirDefenseData;
import com.cornspies.fusionfactions.missile.InterceptorBlockEntity;
import com.cornspies.fusionfactions.missile.LaunchStatus;
import com.cornspies.fusionfactions.missile.MissileData;
import com.cornspies.fusionfactions.missile.MissileEntity;
import com.cornspies.fusionfactions.missile.MissileFlight;
import com.cornspies.fusionfactions.missile.MissileLauncherBlockEntity;
import com.cornspies.fusionfactions.missile.MissileManager;
import com.cornspies.fusionfactions.missile.MissileType;
import com.cornspies.fusionfactions.missile.RadarBlock;
import com.cornspies.fusionfactions.missile.RadarBlockEntity;
import com.cornspies.fusionfactions.missile.RaidWindows;
import com.cornspies.fusionfactions.missile.SiloControllerBlockEntity;
import com.cornspies.fusionfactions.missile.SiloHatchBlock;
import com.cornspies.fusionfactions.missile.SiloStructure;
import com.cornspies.fusionfactions.registry.ModBlocks;
import com.cornspies.fusionfactions.registry.ModDataComponents;
import com.cornspies.fusionfactions.registry.ModItems;
import com.cornspies.fusionfactions.weapon.ModDamageTypes;
import com.mojang.datafixers.util.Pair;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

// Missiles (DESIGN.md §6): whole flights onto small targets for each missile type, the launcher's checks, the
// silo structure, raid windows.
// Registered by WeaponGameTests, with more time: a flight takes at least 7 seconds.
public final class MissileGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> MISSILE_HITS_TARGET =
            TEST_FUNCTIONS.register("missile_hits_target", () -> MissileGameTests::missileHitsTarget);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> LAUNCHER_CHECKS =
            TEST_FUNCTIONS.register("launcher_checks", () -> MissileGameTests::launcherChecks);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> RAID_WINDOWS =
            TEST_FUNCTIONS.register("raid_windows", () -> MissileGameTests::raidWindows);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> BREACHING_BREAKS_OBSIDIAN =
            TEST_FUNCTIONS.register("breaching_breaks_obsidian", () -> MissileGameTests::breachingBreaksObsidian);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> EMP_SHUTS_DOWN_LAUNCHER =
            TEST_FUNCTIONS.register("emp_shuts_down_launcher", () -> MissileGameTests::empShutsDownLauncher);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> INCENDIARY_SETS_FIRE =
            TEST_FUNCTIONS.register("incendiary_sets_fire", () -> MissileGameTests::incendiarySetsFire);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SILO_STRUCTURE =
            TEST_FUNCTIONS.register("silo_structure", () -> MissileGameTests::siloStructure);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SILO_FORMS =
            TEST_FUNCTIONS.register("silo_forms", () -> MissileGameTests::siloForms);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> MISSILE_SHOT_DOWN =
            TEST_FUNCTIONS.register("missile_shot_down", () -> MissileGameTests::missileShotDown);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> INTERCEPTOR_STOPS_MISSILE =
            TEST_FUNCTIONS.register("interceptor_stops_missile", () -> MissileGameTests::interceptorStopsMissile);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> INTERCEPTOR_NEEDS_ROCKETS =
            TEST_FUNCTIONS.register("interceptor_needs_rockets", () -> MissileGameTests::interceptorNeedsRockets);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> INTERCEPTOR_MISSES =
            TEST_FUNCTIONS.register("interceptor_misses", () -> MissileGameTests::interceptorMisses);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> INTERCEPTOR_HIT_CHANCE =
            TEST_FUNCTIONS.register("interceptor_hit_chance", () -> MissileGameTests::interceptorHitChance);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> INTERCEPTOR_NEEDS_SKY =
            TEST_FUNCTIONS.register("interceptor_needs_sky", () -> MissileGameTests::interceptorNeedsSky);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> RADAR_TRACKS_MISSILE =
            TEST_FUNCTIONS.register("radar_tracks_missile", () -> MissileGameTests::radarTracksMissile);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> AIR_DEFENSE_IS_LISTED =
            TEST_FUNCTIONS.register("air_defense_is_listed", () -> MissileGameTests::airDefenseIsListed);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SILO_FIRES_SALVO =
            TEST_FUNCTIONS.register("silo_fires_salvo", () -> MissileGameTests::siloFiresSalvo);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SILO_LAUNCH_ABORTS =
            TEST_FUNCTIONS.register("silo_launch_aborts", () -> MissileGameTests::siloLaunchAborts);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SILO_WITHSTANDS_BLASTS =
            TEST_FUNCTIONS.register("silo_withstands_blasts", () -> MissileGameTests::siloWithstandsBlasts);

    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SILO_FIRES_ONCE =
            TEST_FUNCTIONS.register("silo_fires_once", () -> MissileGameTests::siloFiresOnce);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SILO_SLOTS_HOLD_ONE =
            TEST_FUNCTIONS.register("silo_slots_hold_one", () -> MissileGameTests::siloSlotsHoldOne);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SILOS_SHARE_WALL =
            TEST_FUNCTIONS.register("silos_share_wall", () -> MissileGameTests::silosShareWall);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> SHORT_CONFIG_LISTS =
            TEST_FUNCTIONS.register("short_config_lists", () -> MissileGameTests::shortConfigLists);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> RADAR_WAKES_UP =
            TEST_FUNCTIONS.register("radar_wakes_up", () -> MissileGameTests::radarWakesUp);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> COPIED_LAUNCHER_WORKS =
            TEST_FUNCTIONS.register("copied_launcher_works", () -> MissileGameTests::copiedLauncherWorks);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> PLACED_BLOCKS_WAIT =
            TEST_FUNCTIONS.register("placed_blocks_wait", () -> MissileGameTests::placedBlocksWait);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> HELD_ITEMS_KEEP_SECRETS =
            TEST_FUNCTIONS.register("held_items_keep_secrets", () -> MissileGameTests::heldItemsKeepSecrets);

    private static final int MAX_TICKS = 600;
    // An interceptor reaches further than the usual padding; keep other tests' missiles out of its range (128 is the most
    // a test may ask for).
    private static final int INTERCEPTOR_PADDING = 128;
    // Keeps other tests out of the blast.
    private static final int PADDING = 48;

    static void register(RegisterGameTestsEvent event, Holder<TestEnvironmentDefinition<?>> environment) {
        // Interceptors hit every time in the other tests, but not in these two, which therefore don't run together with any.
        Holder<TestEnvironmentDefinition<?>> misses = event.registerEnvironment(FusionFactions.id("interceptor_misses"));
        Holder<TestEnvironmentDefinition<?>> hitChance = event.registerEnvironment(FusionFactions.id("interceptor_hit_chance"));
        List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> functions = new ArrayList<>(List.of(MISSILE_HITS_TARGET, LAUNCHER_CHECKS,
                RAID_WINDOWS, BREACHING_BREAKS_OBSIDIAN, EMP_SHUTS_DOWN_LAUNCHER, INCENDIARY_SETS_FIRE, SILO_STRUCTURE, SILO_FORMS, SILO_FIRES_SALVO,
                SILO_LAUNCH_ABORTS, SILO_WITHSTANDS_BLASTS, SILO_FIRES_ONCE, SILO_SLOTS_HOLD_ONE, SILOS_SHARE_WALL, SHORT_CONFIG_LISTS, COPIED_LAUNCHER_WORKS,
                PLACED_BLOCKS_WAIT, MISSILE_SHOT_DOWN, INTERCEPTOR_STOPS_MISSILE, INTERCEPTOR_NEEDS_ROCKETS, INTERCEPTOR_NEEDS_SKY, INTERCEPTOR_MISSES,
                INTERCEPTOR_HIT_CHANCE, RADAR_TRACKS_MISSILE, RADAR_WAKES_UP, AIR_DEFENSE_IS_LISTED, HELD_ITEMS_KEEP_SECRETS));
        functions.addAll(ImpactGameTests.TESTS);
        functions.addAll(EmpGameTests.TESTS);
        functions.addAll(StorageGameTests.TESTS);
        functions.addAll(DefenseGameTests.TESTS);
        functions.addAll(MekanismGameTests.MISSILE_TESTS);
        functions.addAll(GregTechGameTests.MISSILE_TESTS);
        for (var function : functions) {
            int padding = function == INTERCEPTOR_STOPS_MISSILE || function == INTERCEPTOR_NEEDS_ROCKETS || function == INTERCEPTOR_MISSES
                    || function == INTERCEPTOR_HIT_CHANCE || DefenseGameTests.TESTS.contains(function) ? INTERCEPTOR_PADDING : PADDING;
            Holder<TestEnvironmentDefinition<?>> ownEnvironment = function == INTERCEPTOR_MISSES ? misses
                    : function == INTERCEPTOR_HIT_CHANCE ? hitChance : environment;
            TestData<Holder<TestEnvironmentDefinition<?>>> data = new TestData<>(ownEnvironment, Level.OVERWORLD, Identifier.withDefaultNamespace("empty"), MAX_TICKS, 0, true, Rotation.NONE, false, 1, 1, false, padding);
            event.registerTest(function.getId(), new FunctionGameTestInstance(function.key(), data));
        }
    }

    // Sets how likely interceptor rockets are to hit, in percent.
    private static void setHitChance(int percent) {
        hitChance().set(percent);
    }

    private static ModConfigSpec.IntValue hitChance() {
        return ServerConfig.SPEC.getValues().get(List.of("missiles", "interceptor", "hitChancePercent"));
    }

    // An explosive missile I, launched from the test's position, comes down on a stone platform next to it (not
    // above the test's own block, which the framework keeps). The blast breaks stone and a chest without
    // dropping them, the chest spills its contents, obsidian and bedrock survive, and a pig on the platform is hurt.
    private static void missileHitsTarget(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos center = new BlockPos(6, -2, 6);
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                for (int y = -6; y <= -3; y++) {
                    helper.setBlock(center.offset(x, y + 2, z), Blocks.STONE);
                }
            }
        }
        BlockPos chest = center.offset(2, 0, 0);
        BlockPos obsidian = center.offset(-2, 0, 0);
        BlockPos bedrock = center.offset(0, 0, 2);
        helper.setBlock(chest, Blocks.CHEST);
        helper.setBlock(obsidian, Blocks.OBSIDIAN);
        helper.setBlock(bedrock, Blocks.BEDROCK);
        if (level.getBlockEntity(helper.absolutePos(chest)) instanceof ChestBlockEntity box) {
            box.setItem(0, new ItemStack(Items.DIAMOND, 5));
        }
        Pig pig = helper.spawn(EntityTypes.PIG, center.offset(0, 1, -2));
        pig.setNoAi(true);

        BlockPos target = helper.absolutePos(center.below());
        MissileFlight flight = MissileManager.launch(level, MissileType.EXPLOSIVE, 1, helper.absolutePos(BlockPos.ZERO), target, null);
        AABB area = new AABB(helper.absoluteVec(new Vec3(-2, -10, -2)), helper.absoluteVec(new Vec3(15, 6, 15)));

        helper.succeedWhen(() -> {
            helper.assertTrue(MissileData.get(level.getServer()).find(flight.id()) == null, "the missile should have hit");
            helper.assertBlockNotPresent(Blocks.STONE, center.below());
            helper.assertBlockNotPresent(Blocks.CHEST, chest);
            helper.assertBlockPresent(Blocks.OBSIDIAN, obsidian);
            helper.assertBlockPresent(Blocks.BEDROCK, bedrock);
            List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, area);
            helper.assertTrue(drops.stream().anyMatch(item -> item.getItem().is(Items.DIAMOND)), "the chest should spill its diamonds");
            helper.assertTrue(drops.stream().noneMatch(item -> item.getItem().is(Items.STONE) || item.getItem().is(Items.COBBLESTONE)
                    || item.getItem().is(Items.CHEST)), "broken blocks should drop nothing, not " + drops.stream().map(ItemEntity::getItem).toList());
            helper.assertTrue(pig.isDeadOrDying() || pig.getHealth() < pig.getMaxHealth(), "the pig should be hurt");
        });
    }

    // The launcher refuses until it has a missile and a target in range, fires once, then cools down.
    // The launched missile is cancelled straight away, so it doesn't land anywhere.
    private static void launcherChecks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(0, 1, 0);
        helper.setBlock(pos, ModBlocks.MISSILE_LAUNCHER.get());
        MissileLauncherBlockEntity launcher = (MissileLauncherBlockEntity) level.getBlockEntity(helper.absolutePos(pos));
        helper.assertTrue(launcher != null, "the launcher should have a block entity");
        assertStatus(helper, launcher, LaunchStatus.Check.NO_MISSILE);

        launcher.setItem(MissileLauncherBlockEntity.MISSILE_SLOT, new ItemStack(ModItems.missile(MissileType.EXPLOSIVE, 1).get(), 2));
        assertStatus(helper, launcher, LaunchStatus.Check.NO_TARGET);

        ItemStack designator = new ItemStack(ModItems.TARGET_DESIGNATOR.get());
        launcher.setItem(MissileLauncherBlockEntity.DESIGNATOR_SLOT, designator);
        BlockPos origin = helper.absolutePos(pos);
        aim(launcher, level, origin.offset(10, 0, 0));
        assertStatus(helper, launcher, LaunchStatus.Check.TOO_CLOSE);
        aim(launcher, level, origin.offset(MissileConfig.range(1) + 10, 0, 0));
        assertStatus(helper, launcher, LaunchStatus.Check.TOO_FAR);
        aim(launcher, level, origin.offset(200, 0, 0));
        launcher.setItem(MissileLauncherBlockEntity.MISSILE_SLOT, new ItemStack(ModItems.missile(MissileType.EXPLOSIVE, 3).get()));
        assertStatus(helper, launcher, LaunchStatus.Check.NEEDS_SILO);
        launcher.setItem(MissileLauncherBlockEntity.MISSILE_SLOT, new ItemStack(ModItems.missile(MissileType.EXPLOSIVE, 1).get(), 2));

        if (MissileConfig.requirePower()) {
            assertStatus(helper, launcher, LaunchStatus.Check.NO_POWER);
            charge(launcher.energy(), MissileConfig.launchEnergy(1));
        }
        if (RaidWindows.isOpen(RaidWindows.configured(), RaidWindows.now())) {
            assertStatus(helper, launcher, LaunchStatus.Check.READY);
            int before = MissileData.get(level.getServer()).flights().size();
            helper.assertTrue(launcher.launch(level, null).isReady(), "the launch should go through");
            List<MissileFlight> flights = MissileData.get(level.getServer()).flights();
            helper.assertValueEqual(flights.size(), before + 1, "missiles in flight");
            MissileFlight flight = flights.getLast();
            MissileManager.cancel(level.getServer(), flight.id());
            helper.assertValueEqual(launcher.getItem(MissileLauncherBlockEntity.MISSILE_SLOT).getCount(), 1, "missiles left in the launcher");
            assertStatus(helper, launcher, LaunchStatus.Check.COOLDOWN);
        }

        // The light takes a moment to notice the roof.
        helper.setBlock(pos.above(), Blocks.STONE);
        helper.startSequence()
                .thenExecuteAfter(5, () -> assertStatus(helper, launcher, LaunchStatus.Check.SKY_BLOCKED))
                .thenSucceed();
    }

    // A launcher copied with its data from a world with a later game time isn't blocked for days, but an EMP still counts.
    private static void copiedLauncherWorks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(0, 1, 0);
        helper.setBlock(pos, ModBlocks.MISSILE_LAUNCHER.get());
        MissileLauncherBlockEntity launcher = helper.getBlockEntity(pos, MissileLauncherBlockEntity.class);
        long now = level.getGameTime();
        CompoundTag tag = launcher.saveCustomOnly(level.registryAccess());
        tag.putLong("CooldownUntil", now + 10_000_000L);
        tag.putLong("DisabledUntil", now + 10_000_000L);
        launcher.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
        launcher.setItem(MissileLauncherBlockEntity.MISSILE_SLOT, new ItemStack(ModItems.missile(MissileType.EXPLOSIVE, 1).get()));
        launcher.setItem(MissileLauncherBlockEntity.DESIGNATOR_SLOT, new ItemStack(ModItems.TARGET_DESIGNATOR.get()));
        aim(launcher, level, helper.absolutePos(pos).offset(200, 0, 0));
        charge(launcher.energy(), MissileConfig.launchEnergy(1));
        if (RaidWindows.isOpen(RaidWindows.configured(), RaidWindows.now())) {
            assertStatus(helper, launcher, LaunchStatus.Check.READY);
        }
        launcher.energy().shutDown(now + MissileConfig.empDisableTicks(1));
        assertStatus(helper, launcher, LaunchStatus.Check.DISABLED);
        helper.succeed();
    }

    // A launcher that was just placed waits for its cooldown, and a radar and an interceptor have to start up, so breaking
    // and placing one again clears nothing (D86). For players in creative mode they work right away.
    private static void placedBlocksWait(GameTestHelper helper) {
        ModConfigSpec.IntValue startup = ServerConfig.SPEC.getValues().get(List.of("missiles", "startupSeconds"));
        startup.set(2);
        BlockPos survival = new BlockPos(2, 0, 2);
        BlockPos creative = new BlockPos(2, 0, 4);
        helper.startSequence()
                .thenExecute(() -> {
                    placeMissileBlocks(helper, survival, GameType.SURVIVAL);
                    placeMissileBlocks(helper, creative, GameType.CREATIVE);
                    if (RaidWindows.isOpen(RaidWindows.configured(), RaidWindows.now())) {
                        assertStatus(helper, helper.getBlockEntity(survival, MissileLauncherBlockEntity.class), LaunchStatus.Check.COOLDOWN);
                        assertStatus(helper, helper.getBlockEntity(creative, MissileLauncherBlockEntity.class), LaunchStatus.Check.READY);
                    }
                })
                .thenExecuteAfter(25, () -> {
                    helper.assertValueEqual(helper.getBlockEntity(survival.east(2), InterceptorBlockEntity.class).status(),
                            InterceptorBlockEntity.Status.STARTING, "status of a new interceptor");
                    helper.assertFalse(helper.getBlockState(survival.east(4)).getValue(RadarBlock.ENABLED), "a new radar should be starting up");
                    helper.assertValueEqual(helper.getBlockEntity(creative.east(2), InterceptorBlockEntity.class).status(),
                            InterceptorBlockEntity.Status.READY, "status of an interceptor placed in creative mode");
                    helper.assertTrue(helper.getBlockState(creative.east(4)).getValue(RadarBlock.ENABLED), "a radar placed in creative mode should work");
                })
                .thenExecuteAfter(40, () -> {
                    startup.set(startup.getDefault());
                    helper.assertValueEqual(helper.getBlockEntity(survival.east(2), InterceptorBlockEntity.class).status(),
                            InterceptorBlockEntity.Status.READY, "status after the start-up");
                    helper.assertTrue(helper.getBlockState(survival.east(4)).getValue(RadarBlock.ENABLED), "the radar should have started up");
                })
                .thenSucceed();
    }

    // A loaded launcher, an interceptor and a radar in a row, two blocks apart, with power, as placed by a player.
    private static void placeMissileBlocks(GameTestHelper helper, BlockPos pos, GameType gameType) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(gameType);
        gameType.updatePlayerAbilities(player.getAbilities());
        Block[] blocks = { ModBlocks.MISSILE_LAUNCHER.get(), ModBlocks.INTERCEPTOR.get(), ModBlocks.RADAR.get() };
        for (int i = 0; i < blocks.length; i++) {
            helper.setBlock(pos.east(2 * i), blocks[i]);
            blocks[i].setPlacedBy(level, helper.absolutePos(pos.east(2 * i)), helper.getBlockState(pos.east(2 * i)), player, new ItemStack(blocks[i]));
        }
        MissileLauncherBlockEntity launcher = helper.getBlockEntity(pos, MissileLauncherBlockEntity.class);
        launcher.setItem(MissileLauncherBlockEntity.MISSILE_SLOT, new ItemStack(ModItems.missile(MissileType.EXPLOSIVE, 1).get()));
        launcher.setItem(MissileLauncherBlockEntity.DESIGNATOR_SLOT, new ItemStack(ModItems.TARGET_DESIGNATOR.get()));
        aim(launcher, level, helper.absolutePos(pos).offset(200, 0, 0));
        charge(launcher.energy(), MissileConfig.launchEnergy(1));
        InterceptorBlockEntity interceptor = helper.getBlockEntity(pos.east(2), InterceptorBlockEntity.class);
        charge(interceptor.energy(), 50_000);
        interceptor.setItem(InterceptorBlockEntity.SLOT, new ItemStack(ModItems.INTERCEPTOR_ROCKET.get(), 4));
        charge(helper.getBlockEntity(pos.east(4), RadarBlockEntity.class).energy(), 50_000);
    }

    private static void aim(MissileLauncherBlockEntity launcher, ServerLevel level, BlockPos target) {
        launcher.getItem(MissileLauncherBlockEntity.DESIGNATOR_SLOT).set(ModDataComponents.TARGET.get(), GlobalPos.of(level.dimension(), target));
    }

    private static void assertStatus(GameTestHelper helper, MissileLauncherBlockEntity launcher, LaunchStatus.Check expected) {
        helper.assertValueEqual(launcher.status(helper.getLevel()).check(), expected, "launcher status");
    }

    // Parsing and matching of raid window entries (D46), including windows that run past midnight.
    private static void raidWindows(GameTestHelper helper) {
        ZonedDateTime saturdayEvening = LocalDateTime.of(2026, 10, 10, 19, 30).atZone(ZoneOffset.UTC);
        helper.assertValueEqual(saturdayEvening.getDayOfWeek(), DayOfWeek.SATURDAY, "test date");
        List<RaidWindows.Window> saturday = List.of(RaidWindows.parse("SAT 18:00-23:00"));
        helper.assertTrue(RaidWindows.isOpen(saturday, saturdayEvening), "Saturday 19:30 is in SAT 18:00-23:00");
        helper.assertFalse(RaidWindows.isOpen(saturday, saturdayEvening.plusHours(4)), "23:30 is after the window");
        helper.assertFalse(RaidWindows.isOpen(saturday, saturdayEvening.plusDays(1)), "Sunday is not in the window");
        helper.assertValueEqual(RaidWindows.untilOpen(saturday, saturdayEvening.minusHours(3)), Optional.of(Duration.ofMinutes(90)),
                "time until the window opens at 16:30");

        List<RaidWindows.Window> overnight = List.of(RaidWindows.parse("fri 22:00-02:00"));
        helper.assertTrue(RaidWindows.isOpen(overnight, saturdayEvening.withHour(1)), "Saturday 01:30 is in FRI 22:00-02:00");
        helper.assertFalse(RaidWindows.isOpen(overnight, saturdayEvening.withHour(3)), "Saturday 03:30 is not");

        List<RaidWindows.Window> weekdays = List.of(RaidWindows.parse("MON-FRI 20:00-22:00"));
        helper.assertFalse(RaidWindows.isOpen(weekdays, saturdayEvening.withHour(21)), "Saturday is not a weekday");
        helper.assertTrue(RaidWindows.isOpen(weekdays, saturdayEvening.minusDays(1).withHour(21)), "Friday 21:30 is");

        // How long a window stays open, also past midnight, and several that follow each other.
        helper.assertValueEqual(RaidWindows.untilClose(saturday, saturdayEvening), Optional.of(Duration.ofMinutes(210)), "time until SAT 18:00-23:00 closes");
        helper.assertValueEqual(RaidWindows.untilClose(overnight, saturdayEvening.minusDays(1).withHour(23)), Optional.of(Duration.ofMinutes(150)),
                "time until FRI 22:00-02:00 closes, on Friday at 23:30");
        helper.assertValueEqual(RaidWindows.untilClose(overnight, saturdayEvening.withHour(1)), Optional.of(Duration.ofMinutes(30)),
                "time until it closes on Saturday at 01:30");
        List<RaidWindows.Window> chain = List.of(RaidWindows.parse("SAT 18:00-20:00"), RaidWindows.parse("SAT 20:00-24:00"), RaidWindows.parse("SUN 00:00-01:00"));
        helper.assertValueEqual(RaidWindows.untilClose(chain, saturdayEvening), Optional.of(Duration.ofMinutes(330)), "time until the last of three closes");
        helper.assertValueEqual(RaidWindows.untilClose(List.of(RaidWindows.parse("DAILY 00:00-24:00")), saturdayEvening), Optional.<Duration>empty(),
                "windows without a gap never close");

        helper.assertTrue(RaidWindows.isOpen(List.of(), saturdayEvening), "no windows means always open");
        helper.assertTrue(RaidWindows.parse("SAT 18-23") == null, "times need minutes");
        helper.assertTrue(RaidWindows.parse("XYZ 18:00-23:00") == null, "unknown day");
        helper.assertTrue(RaidWindows.parse("SAT,SUN 14:00-02:00") != null, "day lists");
        helper.assertValueEqual(RaidWindows.parse("fri - sun  9:00 - 24:00"), RaidWindows.parse("FRI-SUN 09:00-00:00"), "spaces, one-digit hours and 24:00");
        for (String mistake : List.of("", "-", "- 20:00-22:00", "SAT", "SAT 18:00", "SATURDAY 6pm-11pm", "SAT 25:00-26:00", "SAT 18:00-23:00 SUN")) {
            helper.assertTrue(RaidWindows.parse(mistake) == null, "\"" + mistake + "\" is not a valid entry");
            // Not the same as no entry at all.
            List<RaidWindows.Window> never = List.of(RaidWindows.parseOrNever(mistake));
            helper.assertFalse(RaidWindows.isOpen(never, saturdayEvening), "\"" + mistake + "\" should never open");
            helper.assertValueEqual(RaidWindows.untilOpen(never, saturdayEvening), Optional.of(Duration.ZERO), "time until \"" + mistake + "\" opens");
        }
        helper.succeed();
    }

    // A stone platform 7x7, 4 deep, with its top at y -3 next to the test's position (not above the test's own
    // block). Returns the top center.
    static BlockPos platform(GameTestHelper helper, int x, int z) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int y = -6; y <= -3; y++) {
                    helper.setBlock(new BlockPos(x + dx, y, z + dz), Blocks.STONE);
                }
            }
        }
        return new BlockPos(x, -3, z);
    }

    private static MissileFlight launchAt(GameTestHelper helper, MissileType type, int tier, BlockPos relativeTarget) {
        return MissileManager.launch(helper.getLevel(), type, tier, helper.absolutePos(BlockPos.ZERO), helper.absolutePos(relativeTarget), null);
    }

    private static boolean landed(GameTestHelper helper, MissileFlight flight) {
        return MissileData.get(helper.getLevel().getServer()).find(flight.id()) == null;
    }

    // A breaching missile I breaks obsidian next to its impact; bedrock still survives (D51).
    private static void breachingBreaksObsidian(GameTestHelper helper) {
        BlockPos top = platform(helper, 6, 6);
        BlockPos obsidian = top.offset(-1, 1, 0);
        BlockPos bedrock = top.offset(1, 1, 0);
        helper.setBlock(obsidian, Blocks.OBSIDIAN);
        helper.setBlock(bedrock, Blocks.BEDROCK);
        MissileFlight flight = launchAt(helper, MissileType.BREACHING, 1, top);
        helper.succeedWhen(() -> {
            helper.assertTrue(landed(helper, flight), "the missile should have hit");
            helper.assertBlockNotPresent(Blocks.OBSIDIAN, obsidian);
            helper.assertBlockPresent(Blocks.BEDROCK, bedrock);
        });
    }

    // An EMP missile I next to a powered launcher drains it and shuts it down, and breaks no blocks.
    private static void empShutsDownLauncher(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos top = platform(helper, 6, 6);
        BlockPos launcherPos = top.offset(2, 1, 2);
        helper.setBlock(launcherPos, ModBlocks.MISSILE_LAUNCHER.get());
        MissileLauncherBlockEntity launcher = (MissileLauncherBlockEntity) level.getBlockEntity(helper.absolutePos(launcherPos));
        try (Transaction transaction = Transaction.openRoot()) {
            launcher.energy().insert(10_000, transaction);
            transaction.commit();
        }
        launcher.setItem(MissileLauncherBlockEntity.MISSILE_SLOT, new ItemStack(ModItems.missile(MissileType.EXPLOSIVE, 1).get()));
        ItemStack designator = new ItemStack(ModItems.TARGET_DESIGNATOR.get());
        designator.set(ModDataComponents.TARGET.get(), GlobalPos.of(level.dimension(), helper.absolutePos(launcherPos).offset(200, 0, 0)));
        launcher.setItem(MissileLauncherBlockEntity.DESIGNATOR_SLOT, designator);
        helper.assertTrue(launcher.energy().getAmountAsLong() > 0, "the launcher should hold FE before the EMP");

        MissileFlight flight = launchAt(helper, MissileType.EMP, 1, top);
        helper.succeedWhen(() -> {
            helper.assertTrue(landed(helper, flight), "the missile should have hit");
            helper.assertValueEqual(launcher.energy().getAmountAsLong(), 0L, "FE left in the launcher");
            helper.assertBlockPresent(Blocks.STONE, top);
            LaunchStatus status = launcher.status(level);
            if (RaidWindows.isOpen(RaidWindows.configured(), RaidWindows.now())) {
                helper.assertValueEqual(status.check(), LaunchStatus.Check.DISABLED, "launcher status after the EMP");
            }
        });
    }

    // An incendiary missile I sets fire around its impact once its blast is done.
    private static void incendiarySetsFire(GameTestHelper helper) {
        BlockPos top = platform(helper, 6, 6);
        MissileFlight flight = launchAt(helper, MissileType.INCENDIARY, 1, top);
        helper.succeedWhen(() -> {
            helper.assertTrue(landed(helper, flight), "the missile should have hit");
            boolean fire = false;
            for (BlockPos pos : BlockPos.betweenClosed(helper.absolutePos(top.offset(-6, -3, -6)), helper.absolutePos(top.offset(6, 4, 6)))) {
                if (helper.getLevel().getBlockState(pos).is(Blocks.FIRE)) {
                    fire = true;
                    break;
                }
            }
            helper.assertTrue(fire, "there should be fire around the impact");
        });
    }

    // Missiles of a silo start at the bottom of its shaft; without one of its casings it reports the missing block (D55,
    // DESIGN.md §6.8).
    private static void siloStructure(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos hatch = new BlockPos(5, 0, 5);
        SiloControllerBlockEntity controller = buildSilo(helper, hatch);
        load(helper, controller, hatch, 3);
        helper.assertValueEqual(controller.menuPos(), helper.absolutePos(hatch.below(SiloStructure.DEPTH)), "where silo missiles start");
        helper.setBlock(hatch.offset(1, -SiloStructure.DEPTH, 1), Blocks.STONE);
        LaunchStatus incomplete = controller.status(level);
        helper.assertValueEqual(incomplete.check(), LaunchStatus.Check.SILO_INCOMPLETE, "status without a casing");
        helper.assertValueEqual(incomplete.value(), 1, "missing blocks");
        helper.succeed();
    }

    // Puts missiles of the given tiers into a silo, with power and a target 300 blocks away.
    private static void load(GameTestHelper helper, SiloControllerBlockEntity controller, BlockPos hatch, int... tiers) {
        int slot = AbstractLauncherBlockEntity.MISSILE_SLOT;
        for (int tier : tiers) {
            controller.setItem(slot, new ItemStack(ModItems.missile(MissileType.EXPLOSIVE, tier).get()));
            slot = Math.max(slot, AbstractLauncherBlockEntity.DESIGNATOR_SLOT) + 1;
            charge(controller.energy(), (int) controller.energy().getAmountAsLong() + MissileConfig.launchEnergy(tier));
        }
        ItemStack designator = new ItemStack(ModItems.TARGET_DESIGNATOR.get());
        designator.set(ModDataComponents.TARGET.get(), GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(hatch).offset(300, 0, 0)));
        controller.setItem(AbstractLauncherBlockEntity.DESIGNATOR_SLOT, designator);
    }

    private static List<MissileFlight> flightsFrom(GameTestHelper helper, BlockPos hatch) {
        BlockPos launchPos = helper.absolutePos(hatch.below(SiloStructure.DEPTH));
        return MissileData.get(helper.getLevel().getServer()).flights().stream().filter(flight -> flight.launchPos().equals(launchPos)).toList();
    }

    private static void assertFormed(GameTestHelper helper, BlockPos hatch) {
        helper.assertTrue(helper.getBlockState(hatch).getValue(SiloStructure.FORMED), "the silo should be formed");
    }

    // A silo counts down with its doors open and then fires everything in its magazine, one missile after another, in
    // the order of its slots (D79).
    private static void siloFiresSalvo(GameTestHelper helper) {
        if (!RaidWindows.isOpen(RaidWindows.configured(), RaidWindows.now())) {
            helper.succeed();
            return;
        }
        BlockPos hatch = new BlockPos(5, 0, 5);
        SiloControllerBlockEntity controller = buildSilo(helper, hatch);
        load(helper, controller, hatch, 3, 1, 2);
        helper.startSequence()
                .thenWaitUntil(() -> assertFormed(helper, hatch))
                .thenExecute(() -> {
                    assertSiloStatus(helper, controller, LaunchStatus.Check.READY);
                    helper.assertTrue(controller.launch(helper.getLevel(), null).isReady(), "the launch should start");
                    assertSiloStatus(helper, controller, LaunchStatus.Check.COUNTDOWN);
                })
                .thenExecuteAfter(2, () -> {
                    helper.assertTrue(helper.getBlockState(hatch).getValue(SiloHatchBlock.OPEN), "the doors should open");
                    helper.assertTrue(flightsFrom(helper, hatch).isEmpty(), "nothing should leave during the countdown");
                })
                .thenWaitUntil(() -> helper.assertValueEqual(flightsFrom(helper, hatch).size(), 3, "missiles launched"))
                .thenExecute(() -> {
                    List<MissileFlight> flights = flightsFrom(helper, hatch);
                    helper.assertValueEqual(flights.stream().map(MissileFlight::tier).toList(), List.of(3, 1, 2), "tiers in launch order");
                    helper.assertValueEqual(flights.get(1).launchTime() - flights.get(0).launchTime(), (long) MissileConfig.siloSalvoTicks(),
                            "ticks between two missiles");
                    flights.forEach(flight -> MissileManager.cancel(helper.getLevel().getServer(), flight.id()));
                    load(helper, controller, hatch, 1);
                    assertSiloStatus(helper, controller, LaunchStatus.Check.COOLDOWN);
                })
                .thenWaitUntil(() -> helper.assertFalse(helper.getBlockState(hatch).getValue(SiloHatchBlock.OPEN), "the doors should close again"))
                .thenSucceed();
    }

    // Pressing the launch button again during the countdown stops the launch; so does breaking the silo (D79).
    private static void siloLaunchAborts(GameTestHelper helper) {
        if (!RaidWindows.isOpen(RaidWindows.configured(), RaidWindows.now())) {
            helper.succeed();
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos hatch = new BlockPos(5, 0, 5);
        SiloControllerBlockEntity controller = buildSilo(helper, hatch);
        load(helper, controller, hatch, 1);
        helper.startSequence()
                .thenWaitUntil(() -> assertFormed(helper, hatch))
                .thenExecute(() -> {
                    controller.launch(level, null);
                    helper.assertFalse(controller.launch(level, null).isReady(), "the second press should not launch");
                    assertSiloStatus(helper, controller, LaunchStatus.Check.READY);
                    helper.assertTrue(controller.launch(level, null).isReady(), "the third press should start again");
                })
                .thenExecuteAfter(10, () -> helper.setBlock(hatch.offset(1, 0, 1), Blocks.STONE))
                .thenExecuteAfter(5, () -> assertSiloStatus(helper, controller, LaunchStatus.Check.SILO_INCOMPLETE))
                .thenExecuteAfter(MissileConfig.siloCountdownTicks(), () -> {
                    helper.assertTrue(flightsFrom(helper, hatch).isEmpty(), "nothing should have been launched");
                    helper.assertFalse(controller.getItem(AbstractLauncherBlockEntity.MISSILE_SLOT).isEmpty(), "the missile should still be there");
                })
                .thenSucceed();
    }

    // One press fires what is in the magazine and no more, however fast it is filled again meanwhile.
    private static void siloFiresOnce(GameTestHelper helper) {
        if (!RaidWindows.isOpen(RaidWindows.configured(), RaidWindows.now())) {
            helper.succeed();
            return;
        }
        BlockPos hatch = new BlockPos(5, 0, 5);
        SiloControllerBlockEntity controller = buildSilo(helper, hatch);
        load(helper, controller, hatch, 1, 1);
        // Enough FE for many more.
        charge(controller.energy(), 1_000_000);
        ItemStack missile = new ItemStack(ModItems.missile(MissileType.EXPLOSIVE, 1).get());
        int second = AbstractLauncherBlockEntity.DESIGNATOR_SLOT + 1;
        int salvoTicks = MissileConfig.siloCountdownTicks() + 5 * MissileConfig.siloSalvoTicks();
        helper.startSequence()
                .thenWaitUntil(() -> assertFormed(helper, hatch))
                .thenExecute(() -> helper.assertTrue(controller.launch(helper.getLevel(), null).isReady(), "the launch should start"))
                .thenExecuteFor(salvoTicks, () -> {
                    for (int slot : new int[] { AbstractLauncherBlockEntity.MISSILE_SLOT, second }) {
                        if (controller.getItem(slot).isEmpty()) {
                            controller.setItem(slot, missile.copy());
                        }
                    }
                })
                .thenExecute(() -> {
                    List<MissileFlight> flights = flightsFrom(helper, hatch);
                    flights.forEach(flight -> MissileManager.cancel(helper.getLevel().getServer(), flight.id()));
                    helper.assertValueEqual(flights.size(), 2, "missiles launched by one press");
                    assertSiloStatus(helper, controller, LaunchStatus.Check.COOLDOWN);
                })
                .thenSucceed();
    }

    // A hopper fills a silo with one missile per slot.
    private static void siloSlotsHoldOne(GameTestHelper helper) {
        BlockPos hatch = new BlockPos(5, 0, 5);
        SiloControllerBlockEntity controller = buildSilo(helper, hatch);
        BlockPos hopperPos = hatch.offset(-2, -1, 0);
        helper.setBlock(hopperPos, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST));
        HopperBlockEntity hopper = helper.getBlockEntity(hopperPos, HopperBlockEntity.class);
        ItemStack missiles = new ItemStack(ModItems.missile(MissileType.EXPLOSIVE, 1).get(), 4);
        hopper.setItem(0, missiles.copy());
        hopper.setItem(1, missiles.copy());
        helper.startSequence()
                .thenExecuteAfter(HopperBlockEntity.MOVE_ITEM_SPEED * 10, () -> {
                    int inSilo = 0;
                    for (int slot = 0; slot < controller.getContainerSize(); slot++) {
                        int count = controller.getItem(slot).getCount();
                        helper.assertTrue(count <= 1, "slot " + slot + " should hold one missile at most, not " + count);
                        inSilo += count;
                    }
                    helper.assertValueEqual(inSilo, SiloControllerBlockEntity.MAGAZINE, "missiles in the silo");
                    helper.assertValueEqual(hopper.countItem(missiles.getItem()), 8 - SiloControllerBlockEntity.MAGAZINE, "missiles left in the hopper");
                })
                .thenSucceed();
    }

    // Two silos with a wall in common: when one falls apart, the wall stays part of the other, blast resistance included.
    private static void silosShareWall(GameTestHelper helper) {
        BlockPos west = new BlockPos(5, 0, 5);
        BlockPos east = west.offset(2, 0, 0);
        buildSilo(helper, west);
        buildSilo(helper, east);
        // Not in the shared wall, where buildSilo puts it.
        helper.setBlock(east.offset(-1, -1, 0), ModBlocks.SILO_CASING.get());
        helper.setBlock(east.offset(1, -1, 0), ModBlocks.SILO_CONTROLLER.get());
        BlockPos wall = west.offset(1, -2, 0);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    assertFormed(helper, west);
                    assertFormed(helper, east);
                })
                .thenExecute(() -> helper.setBlock(east.offset(1, -SiloStructure.DEPTH, 1), Blocks.STONE))
                .thenWaitUntil(() -> helper.assertFalse(helper.getBlockState(east).getValue(SiloStructure.FORMED), "the broken silo should fall apart"))
                .thenExecuteAfter(15, () -> {
                    assertFormed(helper, west);
                    BlockState state = helper.getBlockState(wall);
                    helper.assertTrue(state.getValue(SiloStructure.PART) != 0, "the wall should still be part of the other silo");
                    helper.assertValueEqual(state.getExplosionResistance(helper.getLevel(), helper.absolutePos(wall), null), SiloStructure.FORMED_RESISTANCE,
                            "blast resistance of the wall");
                })
                .thenSucceed();
    }

    // A list per tier with too few values in the config file: the missing tiers have their defaults.
    private static void shortConfigLists(GameTestHelper helper) {
        ModConfigSpec.ConfigValue<List<? extends Number>> health = ServerConfig.SPEC.getValues().get(List.of("missiles", "missileHealth"));
        List<? extends Number> before = health.get();
        try {
            health.set(List.of(15, 25));
            helper.assertValueEqual(MissileConfig.missileHealth(1), 15.0F, "tier I health");
            helper.assertValueEqual(MissileConfig.missileHealth(3), health.getDefault().get(2).floatValue(), "tier III health");
        } finally {
            health.set(before);
        }
        helper.succeed();
    }

    // An explosive missile doesn't scratch a complete silo; a breaching one gets through (D79).
    private static void siloWithstandsBlasts(GameTestHelper helper) {
        BlockPos hatch = new BlockPos(6, 0, 6);
        buildSilo(helper, hatch);
        BlockPos controller = helper.absolutePos(hatch.offset(-1, -1, 0));
        MissileFlight[] flight = new MissileFlight[1];
        helper.startSequence()
                .thenWaitUntil(() -> assertFormed(helper, hatch))
                .thenExecute(() -> flight[0] = launchAt(helper, MissileType.EXPLOSIVE, 2, hatch))
                .thenWaitUntil(() -> helper.assertTrue(landed(helper, flight[0]), "the explosive missile should have hit"))
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(SiloStructure.needs(helper.getLevel(), controller).isEmpty(), "the silo should be unharmed");
                    flight[0] = launchAt(helper, MissileType.BREACHING, 1, hatch);
                })
                .thenWaitUntil(() -> helper.assertTrue(landed(helper, flight[0]), "the breaching missile should have hit"))
                .thenExecuteAfter(5, () -> helper.assertFalse(SiloStructure.needs(helper.getLevel(), controller).isEmpty(), "the silo should be broken"))
                .thenSucceed();
    }

    // A complete silo forms, layer by layer, into its connected look: every casing and the controller get their
    // part and the hatch is formed. Without a casing it turns back to plain blocks.
    private static void siloForms(GameTestHelper helper) {
        BlockPos hatch = new BlockPos(5, 0, 5);
        buildSilo(helper, hatch);
        BlockPos casing = hatch.offset(1, -SiloStructure.DEPTH, 1);
        BlockPos controller = hatch.offset(-1, -1, 0);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertTrue(helper.getBlockState(hatch).getValue(SiloStructure.FORMED), "the hatch should be formed");
                    helper.assertValueEqual(helper.getBlockState(casing).getValue(SiloStructure.PART),
                            SiloStructure.part(helper.absolutePos(hatch), helper.absolutePos(casing)), "a floor casing's part");
                    helper.assertValueEqual(helper.getBlockState(controller).getValue(SiloStructure.PART),
                            SiloStructure.part(helper.absolutePos(hatch), helper.absolutePos(controller)), "the controller's part");
                })
                .thenExecute(() -> helper.setBlock(casing, Blocks.STONE))
                .thenWaitUntil(() -> {
                    helper.assertFalse(helper.getBlockState(hatch).getValue(SiloStructure.FORMED), "the hatch should be plain again");
                    helper.assertValueEqual(helper.getBlockState(controller).getValue(SiloStructure.PART), 0, "the controller's part");
                })
                .thenSucceed();
    }

    // A silo with its hatch at the given position and the controller in the ring below it, on the west side.
    private static SiloControllerBlockEntity buildSilo(GameTestHelper helper, BlockPos hatch) {
        for (int layer = 0; layer <= SiloStructure.DEPTH; layer++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos pos = hatch.offset(dx, -layer, dz);
                    boolean middle = dx == 0 && dz == 0;
                    if (!middle || layer == SiloStructure.DEPTH) {
                        helper.setBlock(pos, ModBlocks.SILO_CASING.get());
                    } else if (layer == 0) {
                        helper.setBlock(pos, ModBlocks.SILO_HATCH.get());
                    } else {
                        helper.setBlock(pos, Blocks.AIR);
                    }
                }
            }
        }
        helper.setBlock(hatch.offset(-1, -1, 0), ModBlocks.SILO_CONTROLLER.get());
        return helper.getBlockEntity(hatch.offset(-1, -1, 0), SiloControllerBlockEntity.class);
    }

    // A missile on its way down can be hit; enough damage bursts it in the air, and nothing below is harmed.
    private static void missileShotDown(GameTestHelper helper) {
        BlockPos top = platform(helper, 6, 6);
        MissileFlight flight = launchAt(helper, MissileType.EXPLOSIVE, 1, top);
        AABB column = new AABB(helper.absoluteVec(new Vec3(4, -4, 4)), helper.absoluteVec(new Vec3(9, 200, 9)));
        MissileEntity[] missile = new MissileEntity[1];
        helper.startSequence()
                .thenWaitUntil(() -> {
                    List<MissileEntity> missiles = helper.getLevel().getEntitiesOfClass(MissileEntity.class, column, MissileEntity::isDescending);
                    helper.assertFalse(missiles.isEmpty(), "the missile should be coming down");
                    missile[0] = missiles.getFirst();
                })
                .thenExecute(() -> {
                    helper.assertTrue(missile[0].canBeHitByProjectile(), "bullets should be able to hit the missile");
                    helper.assertTrue(missile[0].hurtServer(helper.getLevel(), helper.getLevel().damageSources().source(ModDamageTypes.BULLET),
                            MissileConfig.missileHealth(1) + 1.0F), "the missile should take the hit");
                    helper.assertTrue(landed(helper, flight), "the flight should end when the missile is shot down");
                })
                .thenExecuteAfter(100, () -> helper.assertBlockPresent(Blocks.STONE, top))
                .thenSucceed();
    }

    // An interceptor next to the target shoots the missile down before it lands, using one of its rockets.
    private static void interceptorStopsMissile(GameTestHelper helper) {
        setHitChance(100);
        BlockPos top = platform(helper, 6, 6);
        helper.setBlock(top.offset(0, 1, 3), ModBlocks.INTERCEPTOR.get());
        InterceptorBlockEntity interceptor = helper.getBlockEntity(top.offset(0, 1, 3), InterceptorBlockEntity.class);
        charge(interceptor.energy(), 50_000);
        interceptor.setItem(InterceptorBlockEntity.SLOT, new ItemStack(ModItems.INTERCEPTOR_ROCKET.get(), 4));
        MissileFlight flight = launchAt(helper, MissileType.EXPLOSIVE, 1, top);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(landed(helper, flight), "the missile should be gone"))
                .thenExecuteAfter(20, () -> {
                    helper.assertBlockPresent(Blocks.STONE, top);
                    helper.assertBlockPresent(ModBlocks.INTERCEPTOR.get(), top.offset(0, 1, 3));
                    helper.assertValueEqual(interceptor.getItem(InterceptorBlockEntity.SLOT).getCount(), 3, "interceptor rockets left");
                })
                .thenSucceed();
    }

    // Without rockets an interceptor stays quiet, however much FE it has (D66), and says why.
    private static void interceptorNeedsRockets(GameTestHelper helper) {
        BlockPos top = platform(helper, 6, 6);
        helper.setBlock(top.offset(0, 1, 3), ModBlocks.INTERCEPTOR.get());
        InterceptorBlockEntity interceptor = helper.getBlockEntity(top.offset(0, 1, 3), InterceptorBlockEntity.class);
        charge(interceptor.energy(), 50_000);
        helper.assertTrue(!interceptor.canPlaceItem(InterceptorBlockEntity.SLOT, new ItemStack(ModItems.AMMO.get())),
                "the slot should only take interceptor rockets");
        MissileFlight flight = launchAt(helper, MissileType.EXPLOSIVE, 1, top);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(landed(helper, flight), "the missile should land"))
                .thenExecute(() -> helper.assertTrue(interceptor.status() == InterceptorBlockEntity.Status.NO_ROCKETS,
                        "the interceptor should say it has no rockets"))
                .thenExecuteAfter(5, () -> helper.assertBlockNotPresent(Blocks.STONE, top))
                .thenSucceed();
    }

    // Rockets can miss (D80): an interceptor whose rockets all do fires several, and the missile lands.
    private static void interceptorMisses(GameTestHelper helper) {
        setHitChance(0);
        BlockPos top = platform(helper, 6, 6);
        BlockPos interceptorPos = top.offset(0, 1, 14);
        helper.setBlock(interceptorPos.below(), Blocks.STONE);
        helper.setBlock(interceptorPos, ModBlocks.INTERCEPTOR.get());
        InterceptorBlockEntity interceptor = helper.getBlockEntity(interceptorPos, InterceptorBlockEntity.class);
        charge(interceptor.energy(), 50_000);
        interceptor.setItem(InterceptorBlockEntity.SLOT, new ItemStack(ModItems.INTERCEPTOR_ROCKET.get(), 8));
        MissileFlight flight = launchAt(helper, MissileType.EXPLOSIVE, 1, top);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(landed(helper, flight), "the missile should land"))
                .thenExecuteAfter(5, () -> {
                    helper.assertBlockNotPresent(Blocks.STONE, top);
                    int left = interceptor.getItem(InterceptorBlockEntity.SLOT).getCount();
                    helper.assertTrue(left <= 6, "the interceptor should have fired several rockets, but has " + left + " of 8 left");
                    setHitChance(100);
                })
                .thenSucceed();
    }

    // With the default chance some rockets hit and some don't (D80). Ten interceptors fire about 40 rockets at a missile too
    // tough to be shot down, so fewer than a tenth or more than nine tenths of hits don't happen by chance.
    private static void interceptorHitChance(GameTestHelper helper) {
        setHitChance(hitChance().getDefault());
        ModConfigSpec.ConfigValue<List<? extends Number>> healthConfig = ServerConfig.SPEC.getValues().get(List.of("missiles", "missileHealth"));
        List<? extends Number> usualHealth = healthConfig.get();
        healthConfig.set(List.of(10_000, 10_000, 10_000));
        float health = MissileConfig.missileHealth(1);
        BlockPos top = platform(helper, 6, 6);
        int rockets = 16;
        List<InterceptorBlockEntity> interceptors = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            BlockPos pos = top.offset(i * 2 - 9, 1, 14);
            helper.setBlock(pos.below(), Blocks.STONE);
            helper.setBlock(pos, ModBlocks.INTERCEPTOR.get());
            InterceptorBlockEntity interceptor = helper.getBlockEntity(pos, InterceptorBlockEntity.class);
            charge(interceptor.energy(), 100_000);
            interceptor.setItem(InterceptorBlockEntity.SLOT, new ItemStack(ModItems.INTERCEPTOR_ROCKET.get(), rockets));
            interceptors.add(interceptor);
        }
        MissileFlight flight = launchAt(helper, MissileType.EXPLOSIVE, 1, top);
        AABB column = new AABB(helper.absoluteVec(new Vec3(4, -10, 4)), helper.absoluteVec(new Vec3(9, 200, 9)));
        float[] lowest = { health };
        helper.onEachTick(() -> helper.getLevel().getEntitiesOfClass(MissileEntity.class, column, MissileEntity::isDescending)
                .forEach(missile -> lowest[0] = Math.min(lowest[0], missile.health())));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(landed(helper, flight), "the missile should land"))
                .thenExecute(() -> {
                    healthConfig.set(usualHealth);
                    setHitChance(100);
                    int fired = interceptors.stream().mapToInt(interceptor -> rockets - interceptor.getItem(InterceptorBlockEntity.SLOT).getCount()).sum();
                    int hits = Math.round((health - lowest[0]) / MissileConfig.interceptorRocketDamage());
                    helper.assertTrue(fired >= 30, "the interceptors should have fired at least 30 rockets, not " + fired);
                    helper.assertTrue(hits > fired / 10 && hits < fired * 9 / 10, "about half of the " + fired + " rockets should hit, not " + hits);
                })
                .thenSucceed();
    }

    // An interceptor with something above it says so instead of claiming to be ready.
    private static void interceptorNeedsSky(GameTestHelper helper) {
        BlockPos pos = new BlockPos(0, 1, 0);
        helper.setBlock(pos, ModBlocks.INTERCEPTOR.get());
        InterceptorBlockEntity interceptor = helper.getBlockEntity(pos, InterceptorBlockEntity.class);
        charge(interceptor.energy(), 50_000);
        interceptor.setItem(InterceptorBlockEntity.SLOT, new ItemStack(ModItems.INTERCEPTOR_ROCKET.get(), 4));
        helper.startSequence()
                .thenExecuteAfter(5, () -> helper.assertValueEqual(interceptor.status(), InterceptorBlockEntity.Status.READY, "status in the open"))
                .thenExecute(() -> helper.setBlock(pos.above(3), Blocks.GLASS))
                .thenExecuteAfter(25, () -> helper.assertValueEqual(interceptor.status(), InterceptorBlockEntity.Status.SKY_BLOCKED, "status under glass"))
                .thenSucceed();
    }

    // What others are told about the items in somebody's hands doesn't say where a designator points, or how many rounds are
    // left. The items themselves keep it.
    private static void heldItemsKeepSecrets(GameTestHelper helper) {
        ItemStack designator = new ItemStack(ModItems.TARGET_DESIGNATOR.get());
        designator.set(ModDataComponents.TARGET.get(), GlobalPos.of(Level.OVERWORLD, helper.absolutePos(BlockPos.ZERO)));
        ItemStack pistol = new ItemStack(ModItems.PISTOL.get());
        pistol.set(ModDataComponents.AMMO.get(), 3);
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        List<ItemStack> shown = new ClientboundSetEquipmentPacket(1, List.of(Pair.of(EquipmentSlot.MAINHAND, designator),
                Pair.of(EquipmentSlot.OFFHAND, pistol), Pair.of(EquipmentSlot.HEAD, sword))).getSlots().stream().map(Pair::getSecond).toList();
        helper.assertTrue(shown.get(0).is(designator.getItem()) && !shown.get(0).has(ModDataComponents.TARGET.get()), "the target shouldn't be shown");
        helper.assertTrue(shown.get(1).is(pistol.getItem()) && !shown.get(1).has(ModDataComponents.AMMO.get()), "the rounds left shouldn't be shown");
        helper.assertTrue(ItemStack.matches(shown.get(2), sword), "other items should be shown as they are");
        helper.assertTrue(designator.has(ModDataComponents.TARGET.get()), "the designator itself should keep its target");
        helper.assertValueEqual(pistol.get(ModDataComponents.AMMO.get()), 3, "rounds in the pistol itself");
        helper.succeed();
    }

    // Missiles know where the radars and interceptors are, to wake them (D78): from when they are placed until they are
    // broken.
    private static void airDefenseIsListed(GameTestHelper helper) {
        BlockPos radar = new BlockPos(0, 1, 0);
        BlockPos interceptor = new BlockPos(0, 2, 0);
        helper.setBlock(radar, ModBlocks.RADAR.get());
        helper.setBlock(interceptor, ModBlocks.INTERCEPTOR.get());
        ServerLevel level = helper.getLevel();
        AirDefenseData defenses = AirDefenseData.get(level.getServer());
        helper.startSequence()
                .thenExecuteAfter(3, () -> {
                    helper.assertTrue(defenses.radars(level).contains(helper.absolutePos(radar)), "the radar should be listed");
                    helper.assertTrue(defenses.interceptors(level).contains(helper.absolutePos(interceptor)), "the interceptor should be listed");
                    helper.setBlock(radar, Blocks.AIR);
                    helper.setBlock(interceptor, Blocks.AIR);
                })
                .thenExecuteAfter(1, () -> {
                    helper.assertFalse(defenses.radars(level).contains(helper.absolutePos(radar)), "the radar should be gone from the list");
                    helper.assertFalse(defenses.interceptors(level).contains(helper.absolutePos(interceptor)), "so should the interceptor");
                })
                .thenSucceed();
    }

    // A radar sees a missile coming down in its range, gives a redstone signal, and loses the contact once the
    // missile is gone. The launch area it reports contains the launch spot.
    private static void radarTracksMissile(GameTestHelper helper) {
        BlockPos top = platform(helper, 6, 6);
        BlockPos radarPos = top.offset(-2, 1, -2);
        helper.setBlock(radarPos, ModBlocks.RADAR.get());
        RadarBlockEntity radar = (RadarBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(radarPos));
        charge(radar.energy(), 50_000);
        MissileFlight flight = launchAt(helper, MissileType.EXPLOSIVE, 1, top);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertFalse(radar.contacts().isEmpty(), "the radar should see the missile");
                    helper.assertTrue(radar.contacts().getFirst().impactSeconds() > 0, "the missile comes down in range");
                    helper.assertTrue(helper.getBlockState(radarPos).getValue(RadarBlock.POWERED), "the radar should give a signal");
                })
                .thenExecute(() -> {
                    int[] area = RadarBlockEntity.launchArea(flight);
                    BlockPos launch = flight.launchPos();
                    helper.assertTrue(area[0] <= launch.getX() && launch.getX() <= area[1] && area[2] <= launch.getZ() && launch.getZ() <= area[3],
                            "the launch area should contain the launch spot");
                    helper.assertValueEqual(area[1] - area[0], 2 * MissileConfig.radarAreaSize(), "launch area width");
                    // The next missile from there tells no more than the first.
                    MissileFlight next = launchAt(helper, MissileType.EXPLOSIVE, 1, top);
                    helper.assertTrue(Arrays.equals(RadarBlockEntity.launchArea(next), area), "every missile from there should have the same launch area");
                    MissileManager.cancel(helper.getLevel().getServer(), next.id());
                    MissileManager.cancel(helper.getLevel().getServer(), flight.id());
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(radar.contacts().isEmpty(), "the contact should be gone");
                    helper.assertFalse(helper.getBlockState(radarPos).getValue(RadarBlock.POWERED), "the signal should stop");
                })
                .thenSucceed();
    }

    // A radar in a chunk nobody keeps loaded is woken by a missile that comes into its range (D78).
    private static void radarWakesUp(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // Far from every other test.
        BlockPos radarPos = helper.absolutePos(BlockPos.ZERO).offset(-5000, 0, -5000);
        level.getChunk(radarPos);
        level.setBlockAndUpdate(radarPos, ModBlocks.RADAR.get().defaultBlockState());
        charge(((RadarBlockEntity) level.getBlockEntity(radarPos)).energy(), 50_000);
        MissileFlight[] flight = new MissileFlight[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertFalse(level.isLoaded(radarPos), "the radar's chunk should unload"))
                .thenExecute(() -> flight[0] = MissileManager.launch(level, MissileType.EXPLOSIVE, 1, radarPos.offset(MissileConfig.radarRange() + 50, 0, 0),
                        radarPos.offset(-100, 0, 0), null))
                .thenWaitUntil(() -> {
                    helper.assertTrue(level.isLoaded(radarPos), "the missile should load the radar");
                    helper.assertTrue(level.getBlockEntity(radarPos) instanceof RadarBlockEntity radar && !radar.contacts().isEmpty(),
                            "the radar should see the missile");
                })
                .thenExecute(() -> {
                    MissileManager.cancel(level.getServer(), flight[0].id());
                    level.removeBlock(radarPos, false);
                })
                .thenSucceed();
    }

    private static void assertSiloStatus(GameTestHelper helper, SiloControllerBlockEntity controller, LaunchStatus.Check expected) {
        helper.assertValueEqual(controller.status(helper.getLevel()).check(), expected, "silo status");
    }

    private MissileGameTests() {
    }

    // Fills a block's FE buffer with at least amount FE, in steps as large as it takes.
    static void charge(EnergyHandler energy, int amount) {
        for (int i = 0; i < 1000 && energy.getAmountAsLong() < amount; i++) {
            try (Transaction transaction = Transaction.openRoot()) {
                energy.insert(amount, transaction);
                transaction.commit();
            }
        }
    }
}
