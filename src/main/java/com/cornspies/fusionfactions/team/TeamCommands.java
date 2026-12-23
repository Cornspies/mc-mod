package com.cornspies.fusionfactions.team;

import java.util.Collection;
import java.util.List;
import java.util.function.BiFunction;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.command.GotoCommand;
import com.cornspies.fusionfactions.command.Moderation;
import com.cornspies.fusionfactions.config.TeamConfig;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.arguments.TeamArgument;
import net.minecraft.commands.arguments.TeamColorArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.TeamColor;

// For every player (D93):
//   /ff team create <name> [<color>] | invite <player> | join <team> | leave
//   /ff team kick <member> | leader <player> | color <color> | disband     (the team's leader)
//   /ff team home [<name>], or just /ff home (D106)
//   /ff team sethome [<name>] | delhome [<name>]                            (the team's leader)
//   /ff team info [<team>] | list
// For moderators:
//   /ff team appoint <team> <player>
public final class TeamCommands {
    private static final SuggestionProvider<CommandSourceStack> SUGGEST_INVITATIONS = SuggestionProviders.serverOnly((server, context, builder) ->
            SuggestionContext.suggest(context.getSource().entity() instanceof ServerPlayer player ? Teams.invitations(player) : List.of(), builder));
    private static final SuggestionProvider<CommandSourceStack> SUGGEST_MEMBERS = SuggestionProviders.serverOnly((server, context, builder) ->
            SuggestionContext.suggest(context.getSource().entity() instanceof ServerPlayer player ? members(player) : List.of(), builder));
    private static final SuggestionProvider<CommandSourceStack> SUGGEST_HOMES = SuggestionProviders.serverOnly((server, context, builder) ->
            SuggestionContext.suggest(context.getSource().entity() instanceof ServerPlayer player ? TeamHomes.names(player) : List.of(), builder));

    public static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("team")
                .executes(context -> info(context.getSource(), null))
                .then(Commands.literal("create").then(word("name")
                        .executes(context -> create(context.getSource(), StringArgument.getString(context, "name"), null))
                        .then(Commands.argument("color", TeamColorArgument.teamColor())
                                .executes(context -> create(context.getSource(), StringArgument.getString(context, "name"),
                                        TeamColorArgument.getTeamColor(context, "color"))))))
                .then(Commands.literal("invite").then(Commands.argument("player", EntityArgument.player())
                        .executes(context -> invite(context.getSource(), EntityArgument.getPlayer(context, "player")))))
                .then(Commands.literal("join").then(word("team")
                        .suggests(SUGGEST_INVITATIONS)
                        .executes(context -> join(context.getSource(), StringArgument.getString(context, "team")))))
                .then(Commands.literal("leave").executes(context -> leave(context.getSource())))
                .then(Commands.literal("kick").then(word("member")
                        .suggests(SUGGEST_MEMBERS)
                        .executes(context -> kick(context.getSource(), StringArgument.getString(context, "member")))))
                .then(Commands.literal("leader").then(Commands.argument("player", EntityArgument.player())
                        .executes(context -> handOver(context.getSource(), EntityArgument.getPlayer(context, "player")))))
                .then(Commands.literal("color").then(Commands.argument("color", TeamColorArgument.teamColor())
                        .executes(context -> color(context.getSource(), TeamColorArgument.getTeamColor(context, "color")))))
                .then(Commands.literal("disband").executes(context -> disband(context.getSource())))
                .then(home())
                .then(homeCommand("sethome", TeamHomes::set))
                .then(homeCommand("delhome", TeamHomes::remove))
                .then(Commands.literal("info").executes(context -> info(context.getSource(), null))
                        .then(Commands.argument("team", TeamArgument.team())
                                .executes(context -> info(context.getSource(), TeamArgument.getTeam(context, "team")))))
                .then(Commands.literal("list").executes(context -> list(context.getSource())))
                .then(Commands.literal("appoint").requires(Moderation.required()).then(Commands.argument("team", TeamArgument.team())
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(context -> appoint(context.getSource(), TeamArgument.getTeam(context, "team"),
                                        EntityArgument.getPlayer(context, "player"))))));
    }

    // Members type this one often, so it is there as /ff home, too.
    public static LiteralArgumentBuilder<CommandSourceStack> home() {
        return homeCommand("home", TeamHomes::go);
    }

    // The name only matters if a team can have more than one home.
    private static LiteralArgumentBuilder<CommandSourceStack> homeCommand(String command, BiFunction<ServerPlayer, @Nullable String, @Nullable Component> action) {
        return Commands.literal(command)
                .executes(context -> failed(context.getSource(), action.apply(context.getSource().getPlayerOrException(), null)) ? 0 : 1)
                .then(word("name").suggests(SUGGEST_HOMES).executes(context -> failed(context.getSource(),
                        action.apply(context.getSource().getPlayerOrException(), StringArgument.getString(context, "name"))) ? 0 : 1));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> word(String name) {
        return Commands.argument(name, StringArgument.word());
    }

    private static Collection<String> members(ServerPlayer player) {
        PlayerTeam team = Teams.of(player);
        return team == null ? List.of() : team.getPlayers();
    }

    // Sends the reason something isn't possible, if there is one.
    private static boolean failed(CommandSourceStack source, @Nullable Component error) {
        if (error != null) {
            source.sendFailure(error);
        }
        return error != null;
    }

    private static boolean disabled(CommandSourceStack source) {
        return failed(source, TeamConfig.enabled() ? null : Component.translatable("commands.fusionfactions.team.error.disabled"));
    }

    private static int create(CommandSourceStack source, String name, @Nullable TeamColor color) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (disabled(source) || failed(source, Teams.create(player, name, color))) {
            return 0;
        }
        Component team = Teams.of(player).getFormattedDisplayName();
        source.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("fusionfactions.team.created", player.getScoreboardName(), team), false);
        source.sendSuccess(() -> Component.translatable("commands.fusionfactions.team.create.hint").withStyle(ChatFormatting.GRAY), false);
        return 1;
    }

    private static int invite(CommandSourceStack source, ServerPlayer invited) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (disabled(source) || failed(source, Teams.invite(player, invited))) {
            return 0;
        }
        PlayerTeam team = Teams.of(player);
        String command = "/ff team join " + team.getName();
        Component join = Component.translatable("fusionfactions.team.invited.join").withStyle(style -> style.applyFormat(ChatFormatting.GREEN)
                .withClickEvent(new ClickEvent.RunCommand(command)).withHoverEvent(new HoverEvent.ShowText(Component.literal(command))));
        invited.sendSystemMessage(Component.translatable("fusionfactions.team.invited", player.getScoreboardName(), team.getFormattedDisplayName(), join));
        source.sendSuccess(() -> Component.translatable("commands.fusionfactions.team.invite", invited.getScoreboardName()), false);
        return 1;
    }

    private static int join(CommandSourceStack source, String name) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (disabled(source) || failed(source, Teams.join(player, name))) {
            return 0;
        }
        Teams.tell(source.getServer(), Teams.of(player), Component.translatable("fusionfactions.team.joined", player.getScoreboardName()));
        return 1;
    }

    private static int leave(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        PlayerTeam team = Teams.of(player);
        if (disabled(source) || failed(source, Teams.leave(player))) {
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.fusionfactions.team.leave", team.getFormattedDisplayName()), false);
        Teams.tell(source.getServer(), team, Component.translatable("fusionfactions.team.left", player.getScoreboardName()));
        return 1;
    }

    private static int kick(CommandSourceStack source, String member) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (disabled(source) || failed(source, Teams.kick(player, member))) {
            return 0;
        }
        PlayerTeam team = Teams.of(player);
        Teams.tell(source.getServer(), team, Component.translatable("fusionfactions.team.kicked", member));
        ServerPlayer kicked = source.getServer().getPlayerList().getPlayerByName(member);
        if (kicked != null) {
            kicked.sendSystemMessage(Component.translatable("fusionfactions.team.you_were_kicked", team.getFormattedDisplayName()));
        }
        return 1;
    }

    private static int handOver(CommandSourceStack source, ServerPlayer member) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (disabled(source) || failed(source, Teams.handOver(player, member))) {
            return 0;
        }
        Teams.tell(source.getServer(), Teams.of(player), Component.translatable("fusionfactions.team.new_leader", member.getScoreboardName()));
        return 1;
    }

    private static int appoint(CommandSourceStack source, PlayerTeam team, ServerPlayer member) {
        if (failed(source, Teams.appoint(source.getServer(), team, member))) {
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.fusionfactions.team.appoint", member.getScoreboardName(), team.getFormattedDisplayName()), true);
        Teams.tell(source.getServer(), team, Component.translatable("fusionfactions.team.new_leader", member.getScoreboardName()));
        return 1;
    }

    private static int color(CommandSourceStack source, TeamColor color) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (disabled(source) || failed(source, Teams.setColor(player, color))) {
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.fusionfactions.team.color", Teams.of(player).getFormattedDisplayName()), false);
        return 1;
    }

    private static int disband(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        PlayerTeam team = Teams.of(player);
        List<ServerPlayer> members = team == null ? List.of() : Teams.online(source.getServer(), team);
        if (disabled(source) || failed(source, Teams.disband(player))) {
            return 0;
        }
        members.forEach(member -> member.sendSystemMessage(Component.translatable("fusionfactions.team.disbanded", team.getFormattedDisplayName())));
        return 1;
    }

    // One's own team if none is given.
    private static int info(CommandSourceStack source, @Nullable PlayerTeam which) throws CommandSyntaxException {
        PlayerTeam team = which != null ? which : Teams.of(source.getPlayerOrException());
        if (team == null) {
            source.sendSuccess(() -> Component.translatable("commands.fusionfactions.team.info.none"), false);
            return 0;
        }
        MinecraftServer server = source.getServer();
        NameAndId leader = Teams.leader(server, team);
        MutableComponent members = Component.empty();
        for (String member : team.getPlayers().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList()) {
            if (!members.getSiblings().isEmpty()) {
                members.append(", ");
            }
            boolean online = server.getPlayerList().getPlayerByName(member) != null;
            members.append(Component.literal(member).withStyle(online ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        }
        source.sendSuccess(() -> Component.translatable("commands.fusionfactions.team.info", team.getFormattedDisplayName(), team.getPlayers().size(), members), false);
        source.sendSuccess(() -> leader == null ? Component.translatable("commands.fusionfactions.team.info.no_leader")
                : Component.translatable("commands.fusionfactions.team.info.leader", leader.name()), false);
        // Where a team lives is nobody else's business.
        boolean moderator = Moderation.isModerator(source);
        if (moderator || source.getEntity() instanceof ServerPlayer player && Teams.of(player) == team) {
            TeamData.get(server).homes(team).forEach((name, home) -> source.sendSuccess(() -> Component.translatable("commands.fusionfactions.team.info.home", name,
                    moderator ? GotoCommand.position(home.place().dimension(), home.place().pos()) : home.position(), home.dimension()), false));
        }
        return team.getPlayers().size();
    }

    private static int list(CommandSourceStack source) {
        Collection<PlayerTeam> teams = source.getServer().getScoreboard().getPlayerTeams();
        source.sendSuccess(() -> Component.translatable(teams.isEmpty() ? "commands.fusionfactions.team.list.empty" : "commands.fusionfactions.team.list",
                teams.size()), false);
        for (PlayerTeam team : teams) {
            source.sendSuccess(() -> Component.translatable("commands.fusionfactions.team.list.entry", team.getFormattedDisplayName(), team.getPlayers().size(),
                    Teams.online(source.getServer(), team).size()), false);
        }
        return teams.size();
    }

    private TeamCommands() {
    }
}
