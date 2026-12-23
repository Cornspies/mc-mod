package com.cornspies.fusionfactions.gametest;

import java.util.List;
import java.util.function.Consumer;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.gametest.TestPlayers.TestPlayer;
import com.cornspies.fusionfactions.missile.InterceptorBlockEntity;
import com.cornspies.fusionfactions.missile.MissileManager;
import com.cornspies.fusionfactions.missile.MissileType;
import com.cornspies.fusionfactions.missile.RadarBlockEntity;
import com.cornspies.fusionfactions.missile.Shooter;
import com.cornspies.fusionfactions.registry.ModBlocks;
import com.cornspies.fusionfactions.team.Teams;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// What the defenders of a base are told: air defense that can't fire (D97), intruders (D98) and battle reports (D94).
// Registered by MissileGameTests.
public final class DefenseGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> TESTS = List.of(
            TEST_FUNCTIONS.register("interceptor_asks_for_help", () -> DefenseGameTests::interceptorAsksForHelp),
            TEST_FUNCTIONS.register("radar_notices_intruders", () -> DefenseGameTests::radarNoticesIntruders),
            TEST_FUNCTIONS.register("battle_report", () -> DefenseGameTests::battleReport));

    // An interceptor without rockets tells the player who placed it before the missile is down, and only once.
    private static void interceptorAsksForHelp(GameTestHelper helper) {
        BlockPos top = MissileGameTests.platform(helper, 6, 6);
        TestPlayer owner = TestPlayers.joined(helper, "help_owner", new BlockPos(30, 1, 30));
        BlockPos pos = top.offset(0, 1, 3);
        place(helper, pos, ModBlocks.INTERCEPTOR.get(), owner);
        MissileGameTests.charge(helper.getBlockEntity(pos, InterceptorBlockEntity.class).energy(), 50_000);
        MissileManager.launch(helper.getLevel(), MissileType.INCENDIARY, 1, helper.absolutePos(BlockPos.ZERO), helper.absolutePos(top), null);
        MissileManager.launch(helper.getLevel(), MissileType.INCENDIARY, 1, helper.absolutePos(BlockPos.ZERO), helper.absolutePos(top), null);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(owner.wasTold("no rockets"), "the owner should hear that there are no rockets"))
                .thenExecuteAfter(5, () -> {
                    helper.assertValueEqual(owner.count("no rockets"), 1, "calls for help");
                    owner.leave();
                })
                .thenSucceed();
    }

    // A radar tells its owner about a stranger, but not about a team mate, somebody far away, or the same stranger again.
    private static void radarNoticesIntruders(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 0, 2);
        helper.setBlock(pos.below(), Blocks.STONE);
        TestPlayer owner = TestPlayers.joined(helper, "radar_owner", new BlockPos(3, 1, 3));
        TestPlayer mate = TestPlayers.joined(helper, "radar_mate", new BlockPos(3, 1, 4));
        helper.assertTrue(Teams.create(owner, "Radar", null) == null && Teams.invite(owner, mate) == null && Teams.join(mate, "Radar") == null, "setting up the team");
        TestPlayer[] stranger = new TestPlayer[1];
        place(helper, pos, ModBlocks.RADAR.get(), owner);
        MissileGameTests.charge(helper.getBlockEntity(pos, RadarBlockEntity.class).energy(), 50_000);
        helper.startSequence()
                .thenExecuteAfter(45, () -> {
                    helper.assertFalse(owner.wasTold("Intruder"), "a team mate is no intruder");
                    stranger[0] = TestPlayers.joined(helper, "radar_stranger", new BlockPos(2, 1, 32));
                })
                .thenExecuteAfter(45, () -> {
                    helper.assertValueEqual(owner.count("Intruder 30 blocks south"), 1, "alarms for the owner");
                    helper.assertValueEqual(mate.count("Intruder 30 blocks south"), 1, "alarms for the team mate");
                    helper.assertFalse(stranger[0].wasTold("Intruder"), "the stranger shouldn't hear it");
                    helper.assertFalse(owner.wasTold("radar_stranger blocks"), "the alarm shouldn't say who it is");
                    stranger[0].leave();
                    mate.leave();
                    Teams.disband(owner);
                    owner.leave();
                })
                .thenSucceed();
    }

    // Two missiles of one player are one report, for the attacker, the owner of the radar and, once they join, a member of
    // the owner's team who wasn't there. The radar's owner also hears about the missiles of the tests around this one.
    private static void battleReport(GameTestHelper helper) {
        BlockPos top = MissileGameTests.platform(helper, 6, 6);
        helper.setBlock(top.above(), Blocks.CHEST);
        TestPlayer attacker = TestPlayers.joined(helper, "war_attacker", new BlockPos(40, 1, 40));
        TestPlayer owner = TestPlayers.joined(helper, "war_owner", new BlockPos(40, 1, 36));
        TestPlayer away = TestPlayers.offline(helper, "war_away");
        helper.assertTrue(Teams.create(owner, "War", null) == null && Teams.invite(owner, away) == null && Teams.join(away, "War") == null, "setting up the team");
        place(helper, top.offset(20, 3, 0), ModBlocks.RADAR.get(), owner);
        Shooter shooter = Shooter.of(attacker);
        for (int i = 0; i < 2; i++) {
            MissileManager.launch(helper.getLevel(), MissileType.EXPLOSIVE, 1, helper.absolutePos(BlockPos.ZERO), helper.absolutePos(top), shooter);
        }
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(owner.wasTold("war_attacker attacked"), "the owner should get a report"))
                .thenExecute(() -> {
                    String report = owner.messages.stream().filter(message -> message.contains("war_attacker attacked")).findFirst().orElseThrow();
                    helper.assertTrue(report.contains("2x Explosive Missile I"), "it should say what was fired: " + report);
                    helper.assertTrue(report.contains("Hits: 2, shot down: 0"), "it should count the hits: " + report);
                    helper.assertTrue(report.contains("among them 1x Chest"), "it should name the chest: " + report);
                    helper.assertValueEqual(attacker.count("war_attacker attacked"), 1, "reports for the attacker");
                    TestPlayer back = TestPlayers.joined(helper, "war_away", new BlockPos(40, 1, 38));
                    helper.assertTrue(back.wasTold("While you were away") && back.count("war_attacker attacked") == 1, "the member who was away should get it now");
                    back.leave();
                    attacker.leave();
                    Teams.disband(owner);
                    owner.leave();
                })
                .thenSucceed();
    }

    private static void place(GameTestHelper helper, BlockPos pos, Block block, Player player) {
        helper.setBlock(pos, block);
        // As in creative mode, without the start-up time (D86).
        player.getAbilities().instabuild = true;
        block.setPlacedBy(helper.getLevel(), helper.absolutePos(pos), helper.getBlockState(pos), player, new ItemStack(block));
        player.getAbilities().instabuild = false;
    }

    private DefenseGameTests() {
    }
}
