package com.cornspies.fusionfactions.team;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.config.TeamConfig;
import com.cornspies.fusionfactions.util.PlayerNames;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.TeamColor;

// Teams that players make themselves (D93, DESIGN.md §6c.1). They are vanilla scoreboard teams, which everything else already
// goes by (radar alerts, friendly fire, kill reports); we only add who leads them. Every action returns why it isn't possible,
// or null if it is done.
public final class Teams {
    public static final int MAX_NAME_LENGTH = 16;
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_-]{3," + MAX_NAME_LENGTH + "}");
    // An invitation is open for five minutes.
    private static final int INVITATION_TICKS = 5 * 60 * 20;

    public static @Nullable PlayerTeam of(ServerPlayer player) {
        return player.level().getServer().getScoreboard().getPlayersTeam(player.getScoreboardName());
    }

    // Null if the team has none, or if they aren't in it any more.
    public static @Nullable NameAndId leader(MinecraftServer server, PlayerTeam team) {
        NameAndId leader = TeamData.get(server).leader(team);
        return leader != null && team.getPlayers().contains(PlayerNames.current(server, leader.id(), leader.name())) ? leader : null;
    }

    private static boolean isLeader(ServerPlayer player, PlayerTeam team) {
        NameAndId leader = leader(player.level().getServer(), team);
        return leader != null && leader.id().equals(player.getUUID());
    }

    public static List<ServerPlayer> online(MinecraftServer server, PlayerTeam team) {
        return server.getPlayerList().getPlayers().stream().filter(player -> team.getPlayers().contains(player.getScoreboardName())).toList();
    }

    public static void tell(MinecraftServer server, PlayerTeam team, Component message) {
        online(server, team).forEach(player -> player.sendSystemMessage(message));
    }

    // Without a color, the team gets one that no other team has, as long as there are any.
    public static @Nullable Component create(ServerPlayer player, String name, @Nullable TeamColor color) {
        MinecraftServer server = player.level().getServer();
        Scoreboard scoreboard = server.getScoreboard();
        if (of(player) != null) {
            return error("in_team");
        }
        if (!NAME.matcher(name).matches()) {
            return error("bad_name", MAX_NAME_LENGTH);
        }
        if (scoreboard.getTeamNames().stream().anyMatch(name::equalsIgnoreCase)) {
            return error("name_taken", name);
        }
        PlayerTeam team = scoreboard.addPlayerTeam(name);
        team.setAllowFriendlyFire(false);
        team.setSeeFriendlyInvisibles(true);
        team.setColor(Optional.of(color != null ? color : freeColor(player, scoreboard)));
        scoreboard.addPlayerToTeam(player.getScoreboardName(), team);
        TeamData data = TeamData.get(server);
        data.setLeader(team, player.nameAndId());
        // From an older team of the same name.
        data.invitations.values().forEach(invitations -> invitations.remove(name));
        return null;
    }

    private static TeamColor freeColor(ServerPlayer player, Scoreboard scoreboard) {
        // Black and the dark gray are hard to read in the chat.
        List<TeamColor> readable = TeamColor.VALUES.stream().filter(color -> color != TeamColor.BLACK && color != TeamColor.DARK_GRAY).toList();
        List<TeamColor> free = new ArrayList<>(readable);
        scoreboard.getPlayerTeams().forEach(team -> team.getColor().ifPresent(free::remove));
        List<TeamColor> choice = free.isEmpty() ? readable : free;
        return choice.get(player.getRandom().nextInt(choice.size()));
    }

    // Lets a player join for the next minutes.
    public static @Nullable Component invite(ServerPlayer player, ServerPlayer invited) {
        PlayerTeam team = of(player);
        if (team == null) {
            return error("no_team");
        }
        if (!isLeader(player, team)) {
            return error("not_leader");
        }
        if (of(invited) == team) {
            return error("already_member", invited.getScoreboardName());
        }
        if (isFull(team)) {
            return error("full", TeamConfig.maxMembers());
        }
        Map<String, Long> invitations = TeamData.get(player.level().getServer()).invitations.computeIfAbsent(invited.getUUID(), id -> new HashMap<>());
        long now = now(player);
        // Otherwise invitations would be a way to flood somebody's chat.
        if (invitations.getOrDefault(team.getName(), 0L) > now) {
            return error("already_invited", invited.getScoreboardName());
        }
        invitations.put(team.getName(), now + INVITATION_TICKS);
        return null;
    }

    // The teams a player can join.
    public static List<String> invitations(ServerPlayer player) {
        long now = now(player);
        return TeamData.get(player.level().getServer()).invitations.getOrDefault(player.getUUID(), Map.of()).entrySet().stream()
                .filter(invitation -> invitation.getValue() > now).map(Map.Entry::getKey).sorted().toList();
    }

    public static @Nullable Component join(ServerPlayer player, String name) {
        MinecraftServer server = player.level().getServer();
        PlayerTeam team = server.getScoreboard().getPlayerTeam(name);
        if (team == null || !invitations(player).contains(name)) {
            return error("not_invited", name);
        }
        if (of(player) != null) {
            return error("in_team");
        }
        if (isFull(team)) {
            return error("full", TeamConfig.maxMembers());
        }
        TeamData.get(server).invitations.remove(player.getUUID());
        server.getScoreboard().addPlayerToTeam(player.getScoreboardName(), team);
        return null;
    }

    // The leader's place goes to another member, one who is online if there is any. A team that a player made is gone with its
    // last member.
    public static @Nullable Component leave(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        PlayerTeam team = of(player);
        if (team == null) {
            return error("no_team");
        }
        boolean led = isLeader(player, team);
        server.getScoreboard().removePlayerFromTeam(player.getScoreboardName(), team);
        if (!led) {
            return null;
        }
        NameAndId next = online(server, team).stream().filter(member -> member != player).map(ServerPlayer::nameAndId).findFirst()
                .or(() -> team.getPlayers().stream().flatMap(member -> server.services().nameToIdCache().get(member).stream()).findFirst())
                .orElse(null);
        TeamData.get(server).setLeader(team, next);
        if (team.getPlayers().isEmpty()) {
            server.getScoreboard().removePlayerTeam(team);
        } else if (next != null) {
            tell(server, team, Component.translatable("fusionfactions.team.new_leader", next.name()));
        }
        return null;
    }

    public static @Nullable Component kick(ServerPlayer player, String member) {
        MinecraftServer server = player.level().getServer();
        PlayerTeam team = of(player);
        if (team == null) {
            return error("no_team");
        }
        if (!isLeader(player, team)) {
            return error("not_leader");
        }
        if (member.equals(player.getScoreboardName())) {
            return error("kick_self");
        }
        if (!team.getPlayers().contains(member)) {
            return error("not_member", member);
        }
        server.getScoreboard().removePlayerFromTeam(member, team);
        return null;
    }

    public static @Nullable Component handOver(ServerPlayer player, ServerPlayer member) {
        PlayerTeam team = of(player);
        if (team == null) {
            return error("no_team");
        }
        if (!isLeader(player, team)) {
            return error("not_leader");
        }
        return appoint(player.level().getServer(), team, member);
    }

    // Also for a team that an operator made, which has no leader yet.
    public static @Nullable Component appoint(MinecraftServer server, PlayerTeam team, ServerPlayer member) {
        if (of(member) != team) {
            return error("not_member", member.getScoreboardName());
        }
        TeamData.get(server).setLeader(team, member.nameAndId());
        return null;
    }

    public static @Nullable Component setColor(ServerPlayer player, TeamColor color) {
        PlayerTeam team = of(player);
        if (team == null) {
            return error("no_team");
        }
        if (!isLeader(player, team)) {
            return error("not_leader");
        }
        team.setColor(Optional.of(color));
        return null;
    }

    public static @Nullable Component disband(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        PlayerTeam team = of(player);
        if (team == null) {
            return error("no_team");
        }
        if (!isLeader(player, team)) {
            return error("not_leader");
        }
        TeamData.get(server).setLeader(team, null);
        server.getScoreboard().removePlayerTeam(team);
        return null;
    }

    private static boolean isFull(PlayerTeam team) {
        int max = TeamConfig.maxMembers();
        return max > 0 && team.getPlayers().size() >= max;
    }

    private static long now(ServerPlayer player) {
        return player.level().getServer().overworld().getGameTime();
    }

    private static Component error(String key, Object... arguments) {
        return Component.translatable("commands.fusionfactions.team.error." + key, arguments);
    }

    private Teams() {
    }
}
