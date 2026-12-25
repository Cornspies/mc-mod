package com.cornspies.fusionfactions.command;

import java.util.List;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.home.HomeCommands;
import com.cornspies.fusionfactions.home.PlayerHomes;
import com.cornspies.fusionfactions.home.WarpCommands;
import com.cornspies.fusionfactions.missile.MissileCommands;
import com.cornspies.fusionfactions.missile.RaidCommands;
import com.cornspies.fusionfactions.shop.MoneyCommands;
import com.cornspies.fusionfactions.shop.ShopCommands;
import com.cornspies.fusionfactions.supplydrop.SupplyDropCommands;
import com.cornspies.fusionfactions.team.TeamCommands;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

// All commands of the mod, under /fusionfactions and, shorter, /ff. The root is open to everyone; every part checks for itself
// who may use it: team, status, money, pay, the homes and warps are for players, making money and
// shops for operators (shop.Economy), the rest for moderators (Moderation).
public final class ModCommands {
    private static final List<String> NAMES = List.of(FusionFactions.MODID, "ff");

    public static void register(RegisterCommandsEvent event) {
        for (String name : NAMES) {
            event.getDispatcher().register(tree(name));
        }
    }

    // After every other mod: /warp without /ff in front, unless one of them has a command of that name.
    public static void registerShort(RegisterCommandsEvent event) {
        if (event.getDispatcher().getRoot().getChild("warp") == null) {
            event.getDispatcher().register(WarpCommands.go());
        }
    }

    public static LiteralArgumentBuilder<CommandSourceStack> tree(String name) {
        return HomeCommands.addTo(Commands.literal(name), PlayerHomes::new)
                .then(TeamCommands.build("team"))
                .then(TeamCommands.build("t"))
                .then(StatusCommand.build())
                .then(WarpCommands.go())
                .then(WarpCommands.set())
                .then(WarpCommands.remove())
                .then(MoneyCommands.money())
                .then(MoneyCommands.pay())
                .then(ShopCommands.build())
                .then(SupplyDropCommands.build())
                .then(MissileCommands.build())
                .then(RaidCommands.build())
                .then(GotoCommand.build())
                .then(ModeratorCommands.build());
    }

    private ModCommands() {
    }
}
