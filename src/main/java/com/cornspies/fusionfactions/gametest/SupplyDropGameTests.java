package com.cornspies.fusionfactions.gametest;

import java.util.List;
import java.util.function.Consumer;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.ServerConfig;
import com.cornspies.fusionfactions.registry.ModBlocks;
import com.cornspies.fusionfactions.supplydrop.ActiveDrop;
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
            TEST_FUNCTIONS.register("crate_closed_to_hoppers", () -> SupplyDropGameTests::crateClosedToHoppers));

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

    private SupplyDropGameTests() {
    }
}
