package com.cornspies.fusionfactions.command;

import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSetSupplier;
import net.minecraft.server.permissions.Permissions;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes;

// Who may use the moderators' commands (D96): whoever has the permission fusionfactions.moderate. Unless a permission mod says
// otherwise, these are operators of level 2 and the players on our own list (ModeratorData). So a moderator can run supply
// drops, missiles and raids without being an operator.
public final class Moderation {
    private static final PermissionNode<Boolean> MODERATE = new PermissionNode<>(FusionFactions.MODID, "moderate", PermissionTypes.BOOLEAN,
            (target, player, context) -> target != null && (target.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER) || isListed(target.player())));

    public static void registerPermissions(PermissionGatherEvent.Nodes event) {
        event.addNodes(MODERATE);
    }

    // For commands. They only take checks that ask for a permission.
    public static Predicate<CommandSourceStack> required() {
        return PermissionAPI.requires(MODERATE);
    }

    public static boolean isModerator(PermissionSetSupplier source) {
        return PermissionAPI.getPermission(source, MODERATE);
    }

    private static boolean isListed(@Nullable ServerPlayer player) {
        return player != null && ModeratorData.get(player.level().getServer()).contains(player.getUUID());
    }

    private Moderation() {
    }
}
