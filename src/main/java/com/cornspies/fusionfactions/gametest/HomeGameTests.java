package com.cornspies.fusionfactions.gametest;

import java.util.List;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.ServerConfig;
import com.cornspies.fusionfactions.gametest.TestPlayers.TestPlayer;
import com.cornspies.fusionfactions.home.HomeTrip;
import com.cornspies.fusionfactions.home.Homes;
import com.cornspies.fusionfactions.home.PlayerHomes;
import com.cornspies.fusionfactions.registry.ModBlocks;
import com.cornspies.fusionfactions.team.TeamData;
import com.cornspies.fusionfactions.team.TeamHomes;
import com.cornspies.fusionfactions.team.Teams;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.serialization.Codec;

import net.minecraft.commands.ServerPlayerSuggestionContext;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// Homes of teams (D106) and of single players (D107), which follow the same rules (home.Homes). Registered by WeaponGameTests. All
// of them are far from the other tests, whose supply drops and radars would get in the way.
public final class HomeGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> TESTS = List.of(
            TEST_FUNCTIONS.register("home_rules", () -> HomeGameTests::rules),
            TEST_FUNCTIONS.register("home_goes_with_its_team", () -> HomeGameTests::goesWithItsTeam),
            TEST_FUNCTIONS.register("home_not_near_enemy_radar", () -> HomeGameTests::notNearEnemyRadar),
            TEST_FUNCTIONS.register("home_trip", () -> HomeGameTests::trip),
            TEST_FUNCTIONS.register("home_trip_interrupted", () -> HomeGameTests::interrupted),
            TEST_FUNCTIONS.register("home_blocked", () -> HomeGameTests::blocked),
            TEST_FUNCTIONS.register("own_home_rules", () -> HomeGameTests::ownRules),
            TEST_FUNCTIONS.register("own_home_commands", () -> HomeGameTests::commands),
            TEST_FUNCTIONS.register("own_home_stays_with_player", () -> HomeGameTests::staysWithPlayer));

    // Only the leader sets a home, and only on safe ground. There is one, which moves if it is set again, unless the settings
    // allow more.
    private static void rules(GameTestHelper helper) {
        BlockPos pos = new BlockPos(6000, 1, 0);
        TestPlayer leader = TestPlayers.offline(helper, "rules_leader");
        TestPlayer member = TestPlayers.offline(helper, "rules_member");
        stand(helper, leader, pos, Blocks.STONE);
        stand(helper, member, pos, Blocks.STONE);
        assertRefused(helper, new TeamHomes(leader).set(null), "not in a team");
        found(helper, leader, member, "Rules");
        assertRefused(helper, new TeamHomes(member).go(null), "no home yet");
        assertRefused(helper, new TeamHomes(member).set(null), "Only the team's leader");
        for (Block ground : List.of(Blocks.AIR, Blocks.MAGMA_BLOCK, Blocks.LAVA)) {
            stand(helper, leader, pos.east(3), ground);
            assertRefused(helper, new TeamHomes(leader).set(null), "solid, safe ground");
        }
        stand(helper, leader, pos.east(3), Blocks.STONE);
        assertDone(helper, new TeamHomes(leader).set(null), "setting a home");
        assertRefused(helper, new TeamHomes(leader).set("no spaces"), "letters, digits");
        assertDone(helper, new TeamHomes(leader).set("Castle"), "setting it again under another name");
        helper.assertValueEqual(names(new TeamHomes(member)), List.of("castle"), "homes, of which there can be one");

        ModConfigSpec.IntValue max = ServerConfig.SPEC.getValues().get(List.of("teams", "maxHomes"));
        int before = max.get();
        try {
            max.set(2);
            assertDone(helper, new TeamHomes(leader).set(null), "setting a second home");
            helper.assertValueEqual(names(new TeamHomes(member)), List.of("base", "castle"), "homes, of which there can be two");
            assertRefused(helper, new TeamHomes(leader).set("mine"), "more than 2 homes");
            assertDone(helper, new TeamHomes(leader).set("castle"), "moving one of two homes");
            assertRefused(helper, new TeamHomes(member).go("mine"), "It has: base, castle");
            assertDone(helper, new TeamHomes(member).go("castle"), "going to a home by its name");
            // Lowered again: the leader decides which one goes.
            max.set(1);
            assertRefused(helper, new TeamHomes(member).go("castle"), "limit is 1");
            assertRefused(helper, new TeamHomes(member).remove("base"), "Only the team's leader");
            assertDone(helper, new TeamHomes(leader).remove("base"), "removing a home");
            assertDone(helper, new TeamHomes(member).go(null), "going to the only home without its name");
            max.set(0);
            assertRefused(helper, new TeamHomes(member).go(null), "can't have a home");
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
        assertDone(helper, new TeamHomes(leader).set(null), "setting a home");
        Codec<TeamData> codec = TeamData.TYPE.codec();
        Tag saved = codec.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        helper.assertTrue(((CompoundTag) saved).getCompoundOrEmpty("homes").contains("Gone"), "the home should be saved: " + saved);
        helper.assertValueEqual(codec.encodeStart(NbtOps.INSTANCE, codec.parse(NbtOps.INSTANCE, saved).getOrThrow()).getOrThrow(), saved, "data after loading it");
        CompoundTag older = ((CompoundTag) saved).copy();
        older.remove("homes");
        helper.assertTrue(codec.parse(NbtOps.INSTANCE, older).isSuccess(), "data from before there were homes should load");

        helper.assertTrue(Teams.disband(leader) == null && Teams.create(leader, "Gone", null) == null, "founding it again");
        helper.assertTrue(new TeamHomes(leader).all().isEmpty(), "a new team of the same name shouldn't get the old one's home");
        assertDone(helper, new TeamHomes(leader).set(null), "setting a home again");
        // As with /team remove and /team add.
        scoreboard.removePlayerTeam(scoreboard.getPlayerTeam("Gone"));
        scoreboard.addPlayerToTeam("gone_leader", scoreboard.addPlayerTeam("Gone"));
        helper.assertTrue(new TeamHomes(leader).all().isEmpty(), "nor should a team that an operator made");
        scoreboard.removePlayerTeam(scoreboard.getPlayerTeam("Gone"));
        helper.succeed();
    }

    // Raiders can't set a home in somebody else's base, as far as its radar notices them (D98).
    private static void notNearEnemyRadar(GameTestHelper helper) {
        BlockPos radar = new BlockPos(6000, 1, 300);
        TestPlayer defender = TestPlayers.offline(helper, "base_defender");
        TestPlayer raider = TestPlayers.offline(helper, "base_raider");
        TestPlayer loner = TestPlayers.offline(helper, "base_loner");
        helper.assertTrue(Teams.create(defender, "Defenders", null) == null && Teams.create(raider, "Raiders", null) == null, "setting up the teams");
        helper.setBlock(radar.below(), Blocks.STONE);
        DefenseGameTests.place(helper, radar, ModBlocks.RADAR.get(), defender);
        // A new radar is known from the next tick on.
        helper.runAfterDelay(2, () -> {
            stand(helper, raider, radar.east(60), Blocks.STONE);
            assertRefused(helper, new TeamHomes(raider).set(null), "another team's radar");
            stand(helper, defender, radar.east(60), Blocks.STONE);
            assertDone(helper, new TeamHomes(defender).set(null), "the defenders' own home");
            stand(helper, raider, radar.east(70), Blocks.STONE);
            assertDone(helper, new TeamHomes(raider).set(null), "a home further away");
            // The same goes for homes of their own, whether they have a team or not.
            for (TestPlayer intruder : List.of(raider, loner)) {
                stand(helper, intruder, radar.east(60), Blocks.STONE);
                assertRefused(helper, new PlayerHomes(intruder).set(null), "another team's radar");
                stand(helper, intruder, radar.east(70), Blocks.STONE);
                assertDone(helper, new PlayerHomes(intruder).set(null), "a home of their own further away");
            }
            assertDone(helper, new PlayerHomes(defender).set(null), "a defender's own home");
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
        assertDone(helper, new TeamHomes(leader).set(null), "setting a home");
        assertDone(helper, go(new TeamHomes(member), 2), "going home");
        helper.onEachTick(() -> HomeTrip.tick(member));
        helper.startSequence()
                .thenExecuteAfter(30, () -> {
                    helper.assertTrue(member.wasTold("Going home in 2s") && member.wasTold("Going home in 1s"), "the countdown should show");
                    helper.assertTrue(isAt(helper, member, start, 0.0), "the member should still be waiting");
                })
                .thenWaitUntil(() -> helper.assertTrue(isAt(helper, member, home, 0.5), "the member should be home, not at " + member.position()))
                .thenExecute(() -> {
                    helper.assertValueEqual(member.getYRot(), 90.0F, "direction in which they look");
                    helper.assertTrue(member.wasTold("You are home"), "they should be told");
                    assertRefused(helper, go(new TeamHomes(member), 2), "again in 1m 0s");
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
        assertDone(helper, new TeamHomes(leader).set(null), "setting a home");
        // Nobody can hurt them before that, see MekanismGameTests.
        helper.runAfterDelay(70, () -> {
            DamageSources sources = helper.getLevel().damageSources();
            stand(helper, member, start, Blocks.STONE);
            assertDone(helper, go(new TeamHomes(member), 5), "going home");
            member.setPos(member.position().add(0.6, 0.0, 0.0));
            HomeTrip.tick(member);
            helper.assertFalse(member.wasTold("You moved"), "a little push shouldn't matter");
            member.setPos(member.position().add(0.6, 0.0, 0.0));
            HomeTrip.tick(member);
            helper.assertValueEqual(member.count("You moved"), 1, "messages about moving");
            HomeTrip.tick(member);
            helper.assertValueEqual(member.count("You moved"), 1, "messages about moving, once it is over");

            assertDone(helper, go(new TeamHomes(member), 5), "going home after moving");
            helper.assertTrue(member.hurtServer(helper.getLevel(), sources.fall(), 1.0F), "the fall should hurt");
            helper.assertTrue(member.wasTold("You were hurt"), "being hurt should interrupt it");

            assertDone(helper, go(new TeamHomes(member), 5), "going home after a fall");
            stand(helper, leader, home.east(5), Blocks.STONE);
            assertDone(helper, new TeamHomes(leader).set(null), "moving the home");
            HomeTrip.tick(member);
            helper.assertTrue(member.wasTold("isn't there any more"), "a home that has moved should interrupt it");

            helper.assertTrue(member.hurtServer(helper.getLevel(), sources.playerAttack(enemy), 3.0F), "the hit should hurt");
            assertRefused(helper, go(new TeamHomes(member), 5), "out of a fight. Wait 15s");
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
        assertDone(helper, new TeamHomes(leader).set(null), "setting a home");
        helper.onEachTick(() -> HomeTrip.tick(member));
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
                assertDone(helper, go(new TeamHomes(member), 0), "going home without a countdown");
            }).thenWaitUntil(() -> helper.assertValueEqual(member.count("The home is blocked"), tries[0], "messages about a blocked home"));
        }
        sequence.thenExecute(() -> {
            helper.assertTrue(isAt(helper, member, start, 0.0), "the member should have stayed where they were");
            member.leave();
            Teams.disband(leader);
        }).thenSucceed();
    }

    // Players need no team for a home of their own, and nobody else has it. The settings decide how many they can have.
    private static void ownRules(GameTestHelper helper) {
        BlockPos pos = new BlockPos(6000, 1, 1700);
        TestPlayer leader = TestPlayers.offline(helper, "own_leader");
        TestPlayer member = TestPlayers.offline(helper, "own_member");
        PlayerHomes homes = new PlayerHomes(member);
        stand(helper, leader, pos, Blocks.STONE);
        stand(helper, member, pos, Blocks.STONE);
        helper.assertValueEqual(homes.go(null).getString(), "You have no home of your own yet. Set one with /ff sethome.", "answer without any home");
        found(helper, leader, member, "Own");
        assertDone(helper, new TeamHomes(leader).set(null), "setting the team's home");
        assertRefused(helper, homes.go(null), "Your team's home is /ff team home.");

        stand(helper, member, pos.east(3), Blocks.LAVA);
        assertRefused(helper, homes.set(null), "solid, safe ground");
        stand(helper, member, pos.east(3), Blocks.STONE);
        assertDone(helper, homes.set(null), "setting a home");
        assertDone(helper, homes.set("Castle"), "setting it again under another name");
        helper.assertValueEqual(names(homes), List.of("castle"), "homes, of which there can be one");
        helper.assertValueEqual(homes.all().get("castle").place().pos(), helper.absolutePos(pos.east(3)), "place of the home");
        helper.assertTrue(new PlayerHomes(leader).all().isEmpty(), "nobody else should have it");
        helper.assertValueEqual(names(new TeamHomes(member)), List.of("base"), "homes of the team");

        ModConfigSpec.IntValue max = ServerConfig.SPEC.getValues().get(List.of("playerHomes", "maxHomes"));
        int before = max.get();
        try {
            max.set(2);
            assertDone(helper, homes.set(null), "setting a second home");
            assertRefused(helper, homes.set("mine"), "more than 2 homes. You have: base, castle");
            assertRefused(helper, homes.go("mine"), "no home called mine. You have: base, castle");
            assertDone(helper, homes.go("castle"), "going to a home by its name");
            max.set(1);
            assertRefused(helper, homes.go("castle"), "limit is 1");
            assertDone(helper, homes.remove("base"), "removing a home");
            assertDone(helper, homes.go(null), "going to the only home without its name");
            max.set(0);
            assertRefused(helper, homes.go(null), "can't have a home of their own");
            assertRefused(helper, homes.set(null), "can't have a home of their own");
        } finally {
            max.set(before);
        }
        Teams.disband(leader);
        helper.assertValueEqual(names(homes), List.of("castle"), "homes without the team");
        helper.succeed();
    }

    // /ff home is a player's own, /ff team home or /ff t home their team's.
    private static void commands(GameTestHelper helper) {
        BlockPos pos = new BlockPos(6000, 1, 1800);
        TestPlayer player = TestPlayers.offline(helper, "typing");
        helper.assertTrue(Teams.create(player, "Typing", null) == null, "setting up the team");
        stand(helper, player, pos, Blocks.STONE);
        run(player, "ff sethome");
        helper.assertTrue(player.wasTold("Your home is at") && player.wasTold("Go there with /ff home."), "they should be told: " + player.messages);
        stand(helper, player, pos.east(3), Blocks.STONE);
        run(player, "fusionfactions team sethome");
        helper.assertValueEqual(new PlayerHomes(player).all().get("base").place().pos(), helper.absolutePos(pos), "their own home");
        helper.assertValueEqual(new TeamHomes(player).all().get("base").place().pos(), helper.absolutePos(pos.east(3)), "their team's home");
        run(player, "ff sethome Hut");
        helper.assertValueEqual(suggestions(player, "ff home "), List.of("hut"), "names of their own home, as the game completes them");
        helper.assertValueEqual(suggestions(player, "ff team delhome "), List.of("base"), "names of their team's home, as the game completes them");
        run(player, "ff delhome hut");
        helper.assertTrue(new PlayerHomes(player).all().isEmpty() && !new TeamHomes(player).all().isEmpty(), "only their own home should be gone");
        run(player, "ff home");
        helper.assertTrue(player.wasTold("You have no home of your own yet"), "they should be told: " + player.messages);
        run(player, "ff t delhome");
        helper.assertTrue(new TeamHomes(player).all().isEmpty(), "the team's home should be gone, too");
        run(player, "ff t home");
        helper.assertTrue(player.wasTold("Your team has no home yet"), "they should be told: " + player.messages);
        Teams.disband(player);
        helper.succeed();
    }

    // The way home is the same as for a team's home, but each kind has its own waiting time. A player's own homes and their waiting
    // time are saved with them and survive their death.
    private static void staysWithPlayer(GameTestHelper helper) {
        BlockPos home = new BlockPos(6000, 1, 2000);
        BlockPos teamHome = home.east(200);
        BlockPos start = home.east(400);
        TestPlayer player = TestPlayers.joined(helper, "settler", start);
        helper.assertTrue(Teams.create(player, "Settlers", null) == null, "setting up the team");
        stand(helper, player, teamHome, Blocks.STONE);
        assertDone(helper, new TeamHomes(player).set(null), "setting the team's home");
        stand(helper, player, home, Blocks.STONE);
        assertDone(helper, new PlayerHomes(player).set("hut"), "setting a home");
        stand(helper, player, start, Blocks.STONE);
        assertDone(helper, go(new PlayerHomes(player), 1), "going home");
        helper.onEachTick(() -> HomeTrip.tick(player));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(isAt(helper, player, home, 0.5), "the player should be home, not at " + player.position()))
                .thenExecute(() -> {
                    assertRefused(helper, new PlayerHomes(player).go(null), "again in 1m 0s");
                    assertDone(helper, go(new TeamHomes(player), 0), "going to the team's home right after");
                })
                .thenWaitUntil(() -> helper.assertTrue(isAt(helper, player, teamHome, 0.5), "the player should be at the team's home, not at " + player.position()))
                .thenExecute(() -> {
                    HolderLookup.Provider registries = helper.getLevel().registryAccess();
                    TagValueOutput saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
                    player.saveWithoutId(saved);
                    TestPlayer loaded = TestPlayers.offline(helper, "settler");
                    loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, registries, saved.buildResult()));
                    PlayerList players = helper.getLevel().getServer().getPlayerList();
                    ServerPlayer respawned = players.respawn(player, false, Entity.RemovalReason.KILLED);
                    for (ServerPlayer later : List.of(loaded, respawned)) {
                        helper.assertValueEqual(new PlayerHomes(later).all(), new PlayerHomes(player).all(), "homes of " + later);
                        assertRefused(helper, new PlayerHomes(later).go("hut"), "again in");
                    }
                    players.remove(respawned);
                    Teams.disband(player);
                })
                .thenSucceed();
    }

    // Puts a player on a block.
    private static void stand(GameTestHelper helper, TestPlayer player, BlockPos pos, Block ground) {
        helper.setBlock(pos.below(), ground);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(pos)));
    }

    private static void found(GameTestHelper helper, TestPlayer leader, TestPlayer member, String name) {
        helper.assertTrue(Teams.create(leader, name, null) == null && Teams.invite(leader, member) == null && Teams.join(member, name) == null, "setting up the team");
    }

    private static void run(TestPlayer player, String command) {
        player.level().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
    }

    // What the server answers when a client asks how a command goes on.
    private static List<String> suggestions(TestPlayer player, String command) {
        SuggestionBox commands = player.level().getServer().getCommands().suggestionBox();
        return commands.parse(command, new ServerPlayerSuggestionContext(player)).computeSuggestions().join().getList().stream().map(Suggestion::getText).toList();
    }

    private static List<String> names(Homes homes) {
        return List.copyOf(homes.all().keySet());
    }

    // With this countdown instead of the configured one, which other tests don't notice.
    private static @Nullable Component go(Homes homes, int seconds) {
        ModConfigSpec.IntValue warmup = ServerConfig.SPEC.getValues().get(List.of(homes instanceof TeamHomes ? "teams" : "playerHomes", "homeWarmupSeconds"));
        int before = warmup.get();
        try {
            warmup.set(seconds);
            return homes.go(null);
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
