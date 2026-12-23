package com.cornspies.fusionfactions.command;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;

// For admins, permission level 3 like /op (D96):
//   /ff moderator add | remove <player>
//   /ff moderator list
final class ModeratorCommands {
    static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("moderator")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_ADMINS))
                .then(Commands.literal("add").then(Commands.argument("player", GameProfileArgument.gameProfile())
                        .executes(context -> change(context.getSource(), GameProfileArgument.getGameProfiles(context, "player"), true))))
                .then(Commands.literal("remove").then(Commands.argument("player", GameProfileArgument.gameProfile())
                        .executes(context -> change(context.getSource(), GameProfileArgument.getGameProfiles(context, "player"), false))))
                .then(Commands.literal("list").executes(context -> list(context.getSource())));
    }

    private static int change(CommandSourceStack source, Collection<NameAndId> players, boolean add) {
        MinecraftServer server = source.getServer();
        ModeratorData data = ModeratorData.get(server);
        int changed = 0;
        for (NameAndId player : players) {
            if (!(add ? data.add(player) : data.remove(player.id()))) {
                source.sendFailure(Component.translatable("commands.fusionfactions.moderator." + (add ? "already" : "not"), player.name()));
                continue;
            }
            changed++;
            source.sendSuccess(() -> Component.translatable("commands.fusionfactions.moderator." + (add ? "add" : "remove"), player.name()), true);
            ServerPlayer online = server.getPlayerList().getPlayer(player.id());
            if (online != null) {
                // Their client suggests the commands they may use.
                server.getCommands().sendCommands(online);
                online.sendSystemMessage(Component.translatable("commands.fusionfactions.moderator." + (add ? "you_are" : "you_were")));
            }
        }
        return changed;
    }

    private static int list(CommandSourceStack source) {
        List<NameAndId> moderators = ModeratorData.get(source.getServer()).moderators();
        source.sendSuccess(() -> moderators.isEmpty() ? Component.translatable("commands.fusionfactions.moderator.list.empty")
                : Component.translatable("commands.fusionfactions.moderator.list",
                        moderators.stream().map(NameAndId::name).collect(Collectors.joining(", "))), false);
        return moderators.size();
    }

    private ModeratorCommands() {
    }
}
