package com.cornspies.fusionfactions.shop;

import java.util.function.Predicate;

import com.cornspies.fusionfactions.FusionFactions;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.permissions.PermissionSetSupplier;
import net.minecraft.server.permissions.Permissions;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes;

// Who may make money and shops (D120, D121): whoever has the permission fusionfactions.economy. Unless a permission mod says
// otherwise, these are operators of level 2. Our own moderators (D96) aren't among them: with money or a shop anybody could give
// themselves whatever they want.
public final class Economy {
    private static final PermissionNode<Boolean> ECONOMY = new PermissionNode<>(FusionFactions.MODID, "economy", PermissionTypes.BOOLEAN,
            (target, player, context) -> target != null && target.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER));

    public static void registerPermissions(PermissionGatherEvent.Nodes event) {
        event.addNodes(ECONOMY);
    }

    // For commands. They only take checks that ask for a permission.
    public static Predicate<CommandSourceStack> required() {
        return PermissionAPI.requires(ECONOMY);
    }

    public static boolean isAllowed(PermissionSetSupplier source) {
        return PermissionAPI.getPermission(source, ECONOMY);
    }

    private Economy() {
    }
}
