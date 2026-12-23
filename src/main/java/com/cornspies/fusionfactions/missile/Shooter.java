package com.cornspies.fusionfactions.missile;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.PlayerTeam;

// The player who launched a missile. Known by ID and name, so the missile stays theirs, and the rules for teams and PvP
// still count, when they have left the server before it lands.
public record Shooter(UUID id, String name) {
    public static @Nullable Shooter of(@Nullable Entity entity) {
        return entity instanceof Player player ? new Shooter(player.getUUID(), player.getScoreboardName()) : null;
    }

    @Nullable
    ServerPlayer online(MinecraftServer server) {
        return server.getPlayerList().getPlayer(this.id);
    }

    // Like Player.canHarmPlayer, which needs the player to be online.
    boolean canHarm(ServerPlayer target) {
        ServerPlayer online = this.online(target.level().getServer());
        if (online != null) {
            return online.canHarmPlayer(target);
        }
        PlayerTeam team = target.level().getScoreboard().getPlayersTeam(this.name);
        return target.level().isPvpAllowed() && (team == null || team.isAllowFriendlyFire() || target.getTeam() != team);
    }
}
