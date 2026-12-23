package com.cornspies.fusionfactions.gametest;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.ServerConfig;
import com.cornspies.fusionfactions.gametest.TestPlayers.TestPlayer;
import com.cornspies.fusionfactions.registry.ModBlocks;
import com.cornspies.fusionfactions.supplydrop.ActiveDrop;
import com.cornspies.fusionfactions.supplydrop.CrateHold;
import com.cornspies.fusionfactions.supplydrop.CrateRarity;
import com.cornspies.fusionfactions.supplydrop.SupplyCrateBlock;
import com.cornspies.fusionfactions.supplydrop.SupplyCrateBlockEntity;
import com.cornspies.fusionfactions.supplydrop.SupplyDropData;
import com.cornspies.fusionfactions.supplydrop.SupplyDropManager;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// The supply drop cycle (DESIGN.md §5.2). Registered by WeaponGameTests.
public final class SupplyDropGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    private static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> TESTS = List.of(
            TEST_FUNCTIONS.register("supply_drop_cycle", () -> SupplyDropGameTests::dropCycle),
            TEST_FUNCTIONS.register("crate_closed_to_hoppers", () -> SupplyDropGameTests::crateClosedToHoppers),
            TEST_FUNCTIONS.register("crate_hold_clock", () -> SupplyDropGameTests::holdClock),
            TEST_FUNCTIONS.register("crate_has_to_be_held", () -> SupplyDropGameTests::crateHasToBeHeld));

    // The crate alone falls for 500 ticks.
    private static final int MAX_TICKS = 900;
    private static final int PADDING = 8;

    static void register(RegisterGameTestsEvent event, Holder<TestEnvironmentDefinition<?>> environment) {
        for (var function : TESTS) {
            TestData<Holder<TestEnvironmentDefinition<?>>> data = new TestData<>(environment, Level.OVERWORLD, Identifier.withDefaultNamespace("empty"),
                    MAX_TICKS, 0, true, Rotation.NONE, false, 1, 1, false, PADDING);
            event.registerTest(function.getId(), new FunctionGameTestInstance(function.key(), data));
        }
    }

    // A drop is announced for the surface, falls, lands as a crate with loot in it, and is over once the crate is empty.
    private static void dropCycle(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        SupplyDropData data = SupplyDropData.get(server);
        BlockPos ground = new BlockPos(4, 0, 4);
        BlockPos landing = ground.above();
        helper.setBlock(ground, Blocks.STONE);
        // Read when the drop is announced, a moment later.
        int countdown = ServerConfig.COUNTDOWN_SECONDS.get();
        ServerConfig.COUNTDOWN_SECONDS.set(1);
        ActiveDrop[] drop = new ActiveDrop[1];
        BlockPos column = helper.absolutePos(ground);
        SupplyDropManager.startDrop(server, CrateRarity.LEGENDARY, new ColumnPos(column.getX(), column.getZ()), result -> {
            ServerConfig.COUNTDOWN_SECONDS.set(countdown);
            drop[0] = result.drop();
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(drop[0] != null, "the drop should have been announced"))
                .thenExecute(() -> {
                    helper.assertValueEqual(drop[0].target(), helper.absolutePos(landing), "landing spot");
                    helper.assertValueEqual(drop[0].phase(), ActiveDrop.Phase.COUNTDOWN, "phase after the announcement");
                    // Nobody teleports to it from then on (D100).
                    helper.assertFalse(MekanismGameTests.mayTeleport(helper, helper.makeMockPlayer(GameType.SURVIVAL), ground.east(40)), "a teleport to the drop");
                })
                .thenWaitUntil(() -> helper.assertValueEqual(drop[0].phase(), ActiveDrop.Phase.FALLING, "phase after the countdown"))
                .thenExecuteAfter(1, () -> helper.assertBlockNotPresent(ModBlocks.SUPPLY_CRATE.get(), landing))
                .thenWaitUntil(() -> helper.assertValueEqual(drop[0].phase(), ActiveDrop.Phase.LANDED, "phase after the fall"))
                .thenExecute(() -> {
                    helper.assertBlockPresent(ModBlocks.SUPPLY_CRATE.get(), landing);
                    SupplyCrateBlockEntity crate = helper.getBlockEntity(landing, SupplyCrateBlockEntity.class);
                    helper.assertFalse(crate.isOpened(), "nobody has opened the crate yet");
                    crate.unpackLootTable(null);
                    helper.assertFalse(crate.isEmpty(), "there should be loot in the crate");
                    crate.clearContent();
                })
                .thenWaitUntil(() -> {
                    helper.assertBlockNotPresent(ModBlocks.SUPPLY_CRATE.get(), landing);
                    helper.assertTrue(data.find(drop[0].id()) == null, "the drop should be over");
                })
                .thenSucceed();
    }

    // Hoppers neither empty a crate nor roll its loot, which would end the smoke column: it is opened by hand (D13).
    private static void crateClosedToHoppers(GameTestHelper helper) {
        BlockPos pos = new BlockPos(0, 2, 0);
        helper.setBlock(pos.below(), Blocks.HOPPER);
        helper.setBlock(pos, SupplyCrateBlock.stateFor(CrateRarity.COMMON));
        helper.setBlock(pos.above(), Blocks.HOPPER);
        SupplyCrateBlockEntity crate = helper.getBlockEntity(pos, SupplyCrateBlockEntity.class);
        crate.fill(CrateRarity.COMMON, 1L, helper.getLevel().getGameTime() + 1_000);
        HopperBlockEntity above = helper.getBlockEntity(pos.above(), HopperBlockEntity.class);
        above.setItem(0, new ItemStack(Items.STICK));
        helper.runAfterDelay(30, () -> {
            helper.assertFalse(crate.isOpened(), "a hopper shouldn't open the crate");
            helper.assertTrue(helper.getBlockEntity(pos.below(), HopperBlockEntity.class).isEmpty(), "the hopper below should stay empty");
            helper.assertFalse(above.isEmpty(), "the hopper above should keep its item");
            helper.succeed();
        });
    }

    // One side alone runs the clock, an enemy stops it, nobody lets it run back, and another side starts anew (D99).
    private static void holdClock(GameTestHelper helper) {
        CrateHold hold = new CrateHold();
        helper.assertFalse(hold.tick(Set.of("red"), 50, 100), "half the time isn't enough");
        helper.assertFalse(hold.tick(Set.of("red", "blue"), 50, 100), "an enemy stops the clock");
        helper.assertValueEqual(hold.ticks(), 50, "ticks after an enemy came");
        helper.assertValueEqual(hold.state(), CrateHold.State.CONTESTED, "state with two sides");
        hold.tick(Set.of(), 20, 100);
        helper.assertValueEqual(hold.ticks(), 30, "ticks after everybody left");
        hold.tick(Set.of("red"), 10, 100);
        helper.assertValueEqual(hold.ticks(), 40, "ticks after the same side is back");
        hold.tick(Set.of("blue"), 10, 100);
        helper.assertValueEqual(hold.ticks(), 10, "ticks after another side took over");
        helper.assertTrue(hold.tick(Set.of("blue"), 90, 100), "the whole time should be enough");
        helper.succeed();
    }

    // A landed crate stays closed until a player has stood next to it for long enough.
    private static void crateHasToBeHeld(GameTestHelper helper) {
        BlockPos pos = new BlockPos(0, 1, 0);
        helper.setBlock(pos, SupplyCrateBlock.stateFor(CrateRarity.COMMON));
        SupplyCrateBlockEntity crate = helper.getBlockEntity(pos, SupplyCrateBlockEntity.class);
        crate.fill(CrateRarity.COMMON, 1L, helper.getLevel().getGameTime() + 10_000);
        TestPlayer player = TestPlayers.joined(helper, "hold_player", new BlockPos(2, 1, 0));
        player.setNoGravity(true);
        helper.useBlock(pos, player);
        helper.assertFalse(crate.isOpened() || crate.canOpen(player), "the crate shouldn't open at once");
        int ticks = ServerConfig.HOLD_SECONDS.getAsInt() * 20;
        helper.runAfterDelay(ticks / 2, () -> helper.assertFalse(crate.canOpen(player), "the crate shouldn't open after half the time"));
        helper.runAfterDelay(ticks + 20, () -> {
            boolean open = crate.canOpen(player);
            boolean told = player.wasTold("hold_player");
            player.leave();
            helper.assertTrue(open, "the crate should open once it was held");
            helper.assertTrue(told, "everyone should be told who holds the crate");
            helper.succeed();
        });
    }

    private SupplyDropGameTests() {
    }
}
