package com.cornspies.fusionfactions.gametest;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.function.Consumer;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.command.ModCommands;
import com.cornspies.fusionfactions.command.ModeratorData;
import com.cornspies.fusionfactions.gametest.TestPlayers.TestPlayer;
import com.cornspies.fusionfactions.missile.RaidData;
import com.cornspies.fusionfactions.missile.Raids;
import com.cornspies.fusionfactions.missile.RaidWindows;
import com.cornspies.fusionfactions.team.Teams;
import com.mojang.brigadier.tree.LiteralCommandNode;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// Teams that players make themselves (D93) and the moderators' commands (D96). Registered by WeaponGameTests.
public final class TeamGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> TESTS = List.of(
            TEST_FUNCTIONS.register("team_life", () -> TeamGameTests::teamLife),
            TEST_FUNCTIONS.register("team_leader_only", () -> TeamGameTests::leaderOnly),
            TEST_FUNCTIONS.register("team_commands_without_op", () -> TeamGameTests::commandsWithoutOp),
            TEST_FUNCTIONS.register("raid_switch", () -> TeamGameTests::raidSwitch));

    // From founding it to the last member leaving: only with an invitation, one team at a time, and the leader's place is handed on.
    private static void teamLife(GameTestHelper helper) {
        Scoreboard scoreboard = helper.getLevel().getServer().getScoreboard();
        TestPlayer anna = TestPlayers.offline(helper, "life_anna");
        TestPlayer ben = TestPlayers.offline(helper, "life_ben");
        helper.assertTrue(Teams.create(anna, "no spaces", null) != null, "a name with a space shouldn't be allowed");
        helper.assertTrue(Teams.create(anna, "Life", null) == null, "a new team should be possible");
        PlayerTeam team = Teams.of(anna);
        helper.assertTrue(team != null && !team.isAllowFriendlyFire(), "the new team should have friendly fire off");
        helper.assertTrue(Teams.create(ben, "LIFE", null) != null, "the name is taken, whatever the case");
        helper.assertTrue(Teams.join(ben, "Life") != null, "nobody should join without an invitation");
        helper.assertTrue(Teams.invite(anna, ben) == null, "the leader should be able to invite");
        helper.assertTrue(Teams.invite(anna, ben) != null, "a second invitation while one is open shouldn't go out");
        helper.assertValueEqual(Teams.invitations(ben), List.of("Life"), "open invitations");
        helper.assertTrue(Teams.join(ben, "Life") == null, "an invited player should be able to join");
        helper.assertTrue(Teams.of(ben) == team, "they should be in the team now");
        helper.assertTrue(Teams.invitations(ben).isEmpty(), "an invitation counts once");
        // Vanilla only knows names, and nobody but the leader is known by ID here: the team stays, without a leader.
        helper.assertTrue(Teams.leave(anna) == null, "the leader should be able to leave");
        helper.assertTrue(scoreboard.getPlayerTeam("Life") == team, "the team should live on with its other member");
        helper.assertTrue(Teams.appoint(anna.level().getServer(), team, ben) == null, "a moderator should be able to appoint a member");
        helper.assertTrue(Teams.leave(ben) == null, "the last member should be able to leave");
        helper.assertTrue(scoreboard.getPlayerTeam("Life") == null, "the team should be gone with its last member");
        helper.succeed();
    }

    // What only the leader may do, and that a team made by an operator has none.
    private static void leaderOnly(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        TestPlayer lea = TestPlayers.offline(helper, "lead_lea");
        TestPlayer max = TestPlayers.offline(helper, "lead_max");
        TestPlayer eve = TestPlayers.offline(helper, "lead_eve");
        helper.assertTrue(Teams.create(lea, "Lead", null) == null && Teams.invite(lea, max) == null && Teams.join(max, "Lead") == null, "setting up the team");
        helper.assertTrue(Teams.invite(max, eve) != null, "a member shouldn't invite");
        helper.assertTrue(Teams.kick(max, "lead_lea") != null, "a member shouldn't kick");
        helper.assertTrue(Teams.disband(max) != null, "a member shouldn't disband the team");
        helper.assertTrue(Teams.kick(lea, "lead_lea") != null, "the leader shouldn't kick themselves");
        helper.assertTrue(Teams.handOver(lea, eve) != null, "only a member can become the leader");
        helper.assertTrue(Teams.handOver(lea, max) == null, "the leader should be able to hand over");
        helper.assertTrue(Teams.kick(max, "lead_lea") == null, "the new leader should be able to kick");
        helper.assertTrue(Teams.of(lea) == null, "the kicked player should be out");

        PlayerTeam operators = server.getScoreboard().addPlayerTeam("lead_operators");
        server.getScoreboard().addPlayerToTeam("lead_lea", operators);
        helper.assertTrue(Teams.leader(server, operators) == null && Teams.disband(lea) != null, "a team made by an operator should have no leader");
        helper.assertTrue(Teams.leave(lea) == null, "but its members can leave");
        helper.assertTrue(server.getScoreboard().getPlayerTeam("lead_operators") == operators, "and it stays, empty as it is");
        server.getScoreboard().removePlayerTeam(operators);
        helper.assertTrue(Teams.disband(max) == null, "the leader should be able to disband the team");
        helper.assertTrue(server.getScoreboard().getPlayerTeam("Lead") == null, "the team should be gone");
        helper.succeed();
    }

    // A player without any permissions can use the team commands, under both names, but the moderators' commands only once they
    // are on the list.
    private static void commandsWithoutOp(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        TestPlayer player = TestPlayers.joined(helper, "cmd_player", new BlockPos(0, 1, 0));
        try {
            CommandSourceStack source = player.createCommandSourceStack();
            server.getCommands().performPrefixedCommand(source, "/ff team create Cmds red");
            helper.assertTrue(Teams.of(player) != null && Teams.of(player).getName().equals("Cmds"), "/ff team create should work without op");
            server.getCommands().performPrefixedCommand(source, "/fusionfactions team leave");
            helper.assertTrue(Teams.of(player) == null, "/fusionfactions team leave should work without op");
            LiteralCommandNode<CommandSourceStack> commands = ModCommands.tree("ff").build();
            for (String command : List.of("drop", "missile", "goto", "moderator")) {
                helper.assertFalse(commands.getChild(command).canUse(source), "/ff " + command + " shouldn't be for everyone");
            }
            ModeratorData.get(server).add(player.nameAndId());
            for (String command : List.of("drop", "missile", "goto")) {
                helper.assertTrue(commands.getChild(command).canUse(source), "/ff " + command + " should be for moderators");
            }
            helper.assertFalse(commands.getChild("moderator").canUse(source), "moderators shouldn't make others moderators");
        } finally {
            ModeratorData.get(server).remove(player.getUUID());
            player.leave();
        }
        helper.succeed();
    }

    // A moderator can open or stop raids, for a while or for good, whatever the raid windows say (D96).
    private static void raidSwitch(GameTestHelper helper) {
        ZonedDateTime saturdayEvening = LocalDateTime.of(2026, 10, 10, 19, 30).atZone(ZoneOffset.UTC);
        List<RaidWindows.Window> windows = List.of(RaidWindows.parse("SAT 18:00-23:00"));
        RaidData data = RaidData.TYPE.constructor().get();
        assertRaids(helper, data, windows, saturdayEvening, true, 210);
        Raids.set(data, RaidData.Mode.CLOSED, 0, saturdayEvening);
        assertRaids(helper, data, windows, saturdayEvening, false, 0);
        Raids.set(data, RaidData.Mode.CLOSED, 60, saturdayEvening);
        assertRaids(helper, data, windows, saturdayEvening, false, 60);
        assertRaids(helper, data, windows, saturdayEvening.plusHours(1), true, 150);
        // Opened by hand into the window: open until the window closes.
        ZonedDateTime afternoon = saturdayEvening.withHour(17);
        Raids.set(data, RaidData.Mode.OPEN, 60, afternoon);
        assertRaids(helper, data, windows, afternoon, true, 330);
        Raids.set(data, RaidData.Mode.AUTO, 0, afternoon);
        assertRaids(helper, data, windows, afternoon, false, 30);
        helper.succeed();
    }

    // Minutes until it changes, 0 for never.
    private static void assertRaids(GameTestHelper helper, RaidData data, List<RaidWindows.Window> windows, ZonedDateTime time, boolean open, int minutes) {
        Raids.State state = Raids.state(data, windows, time);
        helper.assertValueEqual(state.open(), open, "raids open at " + time);
        helper.assertValueEqual((int) state.changeMinutes(), minutes, "minutes until that changes at " + time);
    }

    private TeamGameTests() {
    }
}
