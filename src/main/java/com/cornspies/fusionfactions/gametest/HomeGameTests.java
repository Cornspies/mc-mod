package com.cornspies.fusionfactions.gametest;

import java.util.List;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.ServerConfig;
import com.cornspies.fusionfactions.gametest.TestPlayers.TestPlayer;
import com.cornspies.fusionfactions.registry.ModBlocks;
import com.cornspies.fusionfactions.team.TeamData;
import com.cornspies.fusionfactions.team.TeamHomes;
import com.cornspies.fusionfactions.team.Teams;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// Homes of teams (D106). Registered by WeaponGameTests. All of them are far from the other tests, whose supply drops and radars
// would get in the way.
public final class HomeGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> TESTS = List.of(
            TEST_FUNCTIONS.register("home_rules", () -> HomeGameTests::rules),
            TEST_FUNCTIONS.register("home_goes_with_its_team", () -> HomeGameTests::goesWithItsTeam),
            TEST_FUNCTIONS.register("home_not_near_enemy_radar", () -> HomeGameTests::notNearEnemyRadar),
            TEST_FUNCTIONS.register("home_trip", () -> HomeGameTests::trip),
            TEST_FUNCTIONS.register("home_trip_interrupted", () -> HomeGameTests::interrupted),
            TEST_FUNCTIONS.register("home_blocked", () -> HomeGameTests::blocked));

    // Only the leader sets a home, and only on safe ground. There is one, which moves if it is set again, unless the settings
    // allow more.
    private static void rules(GameTestHelper helper) {
        BlockPos pos = new BlockPos(6000, 1, 0);
        TestPlayer leader = TestPlayers.offline(helper, "rules_leader");
        TestPlayer member = TestPlayers.offline(helper, "rules_member");
        stand(helper, leader, pos, Blocks.STONE);
        stand(helper, member, pos, Blocks.STONE);
        assertRefused(helper, TeamHomes.set(leader, null), "not in a team");
        found(helper, leader, member, "Rules");
        assertRefused(helper, TeamHomes.go(member, null), "no home yet");
        assertRefused(helper, TeamHomes.set(member, null), "Only the team's leader");
        for (Block ground : List.of(Blocks.AIR, Blocks.MAGMA_BLOCK, Blocks.LAVA)) {
            stand(helper, leader, pos.east(3), ground);
            assertRefused(helper, TeamHomes.set(leader, null), "solid, safe ground");
        }
        stand(helper, leader, pos.east(3), Blocks.STONE);
        assertDone(helper, TeamHomes.set(leader, null), "setting a home");
        assertRefused(helper, TeamHomes.set(leader, "no spaces"), "letters, digits");
        assertDone(helper, TeamHomes.set(leader, "Castle"), "setting it again under another name");
        helper.assertValueEqual(TeamHomes.names(member), List.of("castle"), "homes, of which there can be one");

        ModConfigSpec.IntValue max = ServerConfig.SPEC.getValues().get(List.of("teams", "maxHomes"));
        int before = max.get();
        try {
            max.set(2);
            assertDone(helper, TeamHomes.set(leader, null), "setting a second home");
            helper.assertValueEqual(TeamHomes.names(member), List.of("base", "castle"), "homes, of which there can be two");
            assertRefused(helper, TeamHomes.set(leader, "mine"), "more than 2 homes");
            assertDone(helper, TeamHomes.set(leader, "castle"), "moving one of two homes");
            assertRefused(helper, TeamHomes.go(member, "mine"), "It has: base, castle");
            assertDone(helper, TeamHomes.go(member, "castle"), "going to a home by its name");
            // Lowered again: the leader decides which one goes.
            max.set(1);
            assertRefused(helper, TeamHomes.go(member, "castle"), "limit is 1");
            assertRefused(helper, TeamHomes.remove(member, "base"), "Only the team's leader");
            assertDone(helper, TeamHomes.remove(leader, "base"), "removing a home");
            assertDone(helper, TeamHomes.go(member, null), "going to the only home without its name");
            max.set(0);
            assertRefused(helper, TeamHomes.go(member, null), "can't have a home");
        } finally {
            max.set(before);
        }
        Teams.disband(leader);
        helper.succeed();
    }

    // Homes are saved with the team, and gone with it, however it goes: the next team of that name has none.
    private static void goesWithItsTeam(GameTestHelper helper) {
        Scoreboard scoreboard = helper.getLevel().getServer().getScoreboard();
        TeamData data = TeamData.get(helper.getLevel().getServer());
        TestPlayer leader = TestPlayers.offline(helper, "gone_leader");
        stand(helper, leader, new BlockPos(6000, 1, 100), Blocks.STONE);
        helper.assertTrue(Teams.create(leader, "Gone", null) == null, "setting up the team");
        assertDone(helper, TeamHomes.set(leader, null), "setting a home");
        Codec<TeamData> codec = TeamData.TYPE.codec();
        Tag saved = codec.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        helper.assertTrue(((CompoundTag) saved).getCompoundOrEmpty("homes").contains("Gone"), "the home should be saved: " + saved);
        helper.assertValueEqual(codec.encodeStart(NbtOps.INSTANCE, codec.parse(NbtOps.INSTANCE, saved).getOrThrow()).getOrThrow(), saved, "data after loading it");
        CompoundTag older = ((CompoundTag) saved).copy();
        older.remove("homes");
        helper.assertTrue(codec.parse(NbtOps.INSTANCE, older).isSuccess(), "data from before there were homes should load");

        helper.assertTrue(Teams.disband(leader) == null && Teams.create(leader, "Gone", null) == null, "founding it again");
        helper.assertTrue(TeamHomes.names(leader).isEmpty(), "a new team of the same name shouldn't get the old one's home");
        assertDone(helper, TeamHomes.set(leader, null), "setting a home again");
        // As with /team remove and /team add.
        scoreboard.removePlayerTeam(scoreboard.getPlayerTeam("Gone"));
        scoreboard.addPlayerToTeam("gone_leader", scoreboard.addPlayerTeam("Gone"));
        helper.assertTrue(TeamHomes.names(leader).isEmpty(), "nor should a team that an operator made");
        scoreboard.removePlayerTeam(scoreboard.getPlayerTeam("Gone"));
        helper.succeed();
    }

    // Raiders can't set a home in somebody else's base, as far as its radar notices them (D98).
    private static void notNearEnemyRadar(GameTestHelper helper) {
        BlockPos radar = new BlockPos(6000, 1, 300);
        TestPlayer defender = TestPlayers.offline(helper, "base_defender");
        TestPlayer raider = TestPlayers.offline(helper, "base_raider");
        helper.assertTrue(Teams.create(defender, "Defenders", null) == null && Teams.create(raider, "Raiders", null) == null, "setting up the teams");
        helper.setBlock(radar.below(), Blocks.STONE);
        DefenseGameTests.place(helper, radar, ModBlocks.RADAR.get(), defender);
        // A new radar is known from the next tick on.
        helper.runAfterDelay(2, () -> {
            stand(helper, raider, radar.east(60), Blocks.STONE);
            assertRefused(helper, TeamHomes.set(raider, null), "another team's radar");
            stand(helper, defender, radar.east(60), Blocks.STONE);
            assertDone(helper, TeamHomes.set(defender, null), "the defenders' own home");
            stand(helper, raider, radar.east(70), Blocks.STONE);
            assertDone(helper, TeamHomes.set(raider, null), "a home further away");
            helper.setBlock(radar, Blocks.AIR);
            Teams.disband(defender);
            Teams.disband(raider);
            helper.succeed();
        });
    }

    // A member who stands still is home after the countdown, looking where the leader looked, and has to wait before the next time.
    private static void trip(GameTestHelper helper) {
        BlockPos home = new BlockPos(6000, 1, 500);
        BlockPos start = home.east(300);
        TestPlayer leader = TestPlayers.offline(helper, "trip_leader");
        TestPlayer member = TestPlayers.joined(helper, "trip_member", start);
        found(helper, leader, member, "Trip");
        stand(helper, member, start, Blocks.STONE);
        // On a slab the feet are in the middle of the block.
        helper.setBlock(home, Blocks.SMOOTH_STONE_SLAB);
        leader.setPos(Vec3.atCenterOf(helper.absolutePos(home)));
        leader.setYRot(90.0F);
        assertDone(helper, TeamHomes.set(leader, null), "setting a home");
        assertDone(helper, go(member, 2), "going home");
        helper.onEachTick(() -> TeamHomes.tick(member));
        helper.startSequence()
                .thenExecuteAfter(30, () -> {
                    helper.assertTrue(member.wasTold("Going home in 2s") && member.wasTold("Going home in 1s"), "the countdown should show");
                    helper.assertTrue(isAt(helper, member, start, 0.0), "the member should still be waiting");
                })
                .thenWaitUntil(() -> helper.assertTrue(isAt(helper, member, home, 0.5), "the member should be home, not at " + member.position()))
                .thenExecute(() -> {
                    helper.assertValueEqual(member.getYRot(), 90.0F, "direction in which they look");
                    helper.assertTrue(member.wasTold("You are home"), "they should be told");
                    assertRefused(helper, go(member, 2), "again in 1m 0s");
                    member.leave();
                    Teams.disband(leader);
                })
                .thenSucceed();
    }

    // Moving, being hurt and a home that is gone all interrupt it, and nobody goes home out of a fight (D100).
    private static void interrupted(GameTestHelper helper) {
        BlockPos home = new BlockPos(6000, 1, 1000);
        BlockPos start = home.east(300);
        TestPlayer leader = TestPlayers.offline(helper, "stay_leader");
        TestPlayer member = TestPlayers.joined(helper, "stay_member", start);
        TestPlayer enemy = TestPlayers.joined(helper, "stay_enemy", start.east(3));
        found(helper, leader, member, "Stay");
        stand(helper, leader, home, Blocks.STONE);
        assertDone(helper, TeamHomes.set(leader, null), "setting a home");
        // Nobody can hurt them before that, see MekanismGameTests.
        helper.runAfterDelay(70, () -> {
            DamageSources sources = helper.getLevel().damageSources();
            stand(helper, member, start, Blocks.STONE);
            assertDone(helper, go(member, 5), "going home");
            member.setPos(member.position().add(0.6, 0.0, 0.0));
            TeamHomes.tick(member);
            helper.assertFalse(member.wasTold("You moved"), "a little push shouldn't matter");
            member.setPos(member.position().add(0.6, 0.0, 0.0));
            TeamHomes.tick(member);
            helper.assertValueEqual(member.count("You moved"), 1, "messages about moving");
            TeamHomes.tick(member);
            helper.assertValueEqual(member.count("You moved"), 1, "messages about moving, once it is over");

            assertDone(helper, go(member, 5), "going home after moving");
            helper.assertTrue(member.hurtServer(helper.getLevel(), sources.fall(), 1.0F), "the fall should hurt");
            helper.assertTrue(member.wasTold("You were hurt"), "being hurt should interrupt it");

            assertDone(helper, go(member, 5), "going home after a fall");
            stand(helper, leader, home.east(5), Blocks.STONE);
            assertDone(helper, TeamHomes.set(leader, null), "moving the home");
            TeamHomes.tick(member);
            helper.assertTrue(member.wasTold("isn't there any more"), "a home that has moved should interrupt it");

            helper.assertTrue(member.hurtServer(helper.getLevel(), sources.playerAttack(enemy), 3.0F), "the hit should hurt");
            assertRefused(helper, go(member, 5), "out of a fight. Wait 15s");
            helper.assertTrue(isAt(helper, member, start, 1.5), "after all that they should still be there");
            member.leave();
            enemy.leave();
            Teams.disband(leader);
            helper.succeed();
        });
    }

    // Nobody ends up in a wall, in a crater or in lava.
    private static void blocked(GameTestHelper helper) {
        BlockPos home = new BlockPos(6000, 1, 1500);
        BlockPos start = home.east(300);
        TestPlayer leader = TestPlayers.offline(helper, "wall_leader");
        TestPlayer member = TestPlayers.joined(helper, "wall_member", start);
        found(helper, leader, member, "Wall");
        stand(helper, leader, home, Blocks.STONE);
        stand(helper, member, start, Blocks.STONE);
        assertDone(helper, TeamHomes.set(leader, null), "setting a home");
        helper.onEachTick(() -> TeamHomes.tick(member));
        var sequence = helper.startSequence();
        int[] tries = new int[1];
        for (Runnable obstacle : List.<Runnable>of(
                () -> helper.setBlock(home.above(), Blocks.STONE),
                () -> helper.setBlock(home.below(), Blocks.AIR),
                () -> helper.setBlock(home, Blocks.LAVA))) {
            sequence = sequence.thenExecute(() -> {
                helper.setBlock(home.below(), Blocks.STONE);
                helper.setBlock(home, Blocks.AIR);
                helper.setBlock(home.above(), Blocks.AIR);
                obstacle.run();
                tries[0]++;
                assertDone(helper, go(member, 0), "going home without a countdown");
            }).thenWaitUntil(() -> helper.assertValueEqual(member.count("The home is blocked"), tries[0], "messages about a blocked home"));
        }
        sequence.thenExecute(() -> {
            helper.assertTrue(isAt(helper, member, start, 0.0), "the member should have stayed where they were");
            member.leave();
            Teams.disband(leader);
        }).thenSucceed();
    }

    // Puts a player on a block.
    private static void stand(GameTestHelper helper, TestPlayer player, BlockPos pos, Block ground) {
        helper.setBlock(pos.below(), ground);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(pos)));
    }

    private static void found(GameTestHelper helper, TestPlayer leader, TestPlayer member, String name) {
        helper.assertTrue(Teams.create(leader, name, null) == null && Teams.invite(leader, member) == null && Teams.join(member, name) == null, "setting up the team");
    }

    // With this countdown instead of the configured one, which other tests don't notice.
    private static @Nullable Component go(TestPlayer player, int seconds) {
        ModConfigSpec.IntValue warmup = ServerConfig.SPEC.getValues().get(List.of("teams", "homeWarmupSeconds"));
        int before = warmup.get();
        try {
            warmup.set(seconds);
            return TeamHomes.go(player, null);
        } finally {
            warmup.set(before);
        }
    }

    private static boolean isAt(GameTestHelper helper, TestPlayer player, BlockPos pos, double tolerance) {
        return player.position().distanceTo(Vec3.atBottomCenterOf(helper.absolutePos(pos))) <= tolerance;
    }

    private static void assertDone(GameTestHelper helper, @Nullable Component error, String what) {
        helper.assertTrue(error == null, what + " should work: " + (error == null ? "" : error.getString()));
    }

    private static void assertRefused(GameTestHelper helper, @Nullable Component error, String reason) {
        String text = error == null ? "nothing" : error.getString();
        helper.assertTrue(text.contains(reason), "it should be refused because of \"" + reason + "\", not " + text);
    }

    private HomeGameTests() {
    }
}
