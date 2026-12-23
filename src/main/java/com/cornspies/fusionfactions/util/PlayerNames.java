package com.cornspies.fusionfactions.util;

import java.util.UUID;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;

// Scoreboard teams list their members by name, and players can change theirs.
public final class PlayerNames {
    // The name a player has now, as far as the server knows; otherwise the one they had.
    public static String current(MinecraftServer server, UUID id, String lastKnown) {
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        return player != null ? player.getScoreboardName() : server.services().nameToIdCache().get(id).map(NameAndId::name).orElse(lastKnown);
    }

    private PlayerNames() {
    }
}
