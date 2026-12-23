package com.cornspies.fusionfactions.missile;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.util.PlayerNames;

import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.scores.PlayerTeam;

// The player who placed a radar or an interceptor. Their team gets its reports (D54, D80).
final class BlockOwner {
    private @Nullable UUID id;
    private @Nullable String name;

    void set(@Nullable LivingEntity placer) {
        if (placer instanceof Player player) {
            this.id = player.getUUID();
            this.name = player.getScoreboardName();
        }
    }

    // Everyone online on the owner's scoreboard team, or the owner alone without a team. Nobody if a command placed the
    // block.
    List<ServerPlayer> online(MinecraftServer server) {
        if (this.id == null || this.name == null) {
            return List.of();
        }
        PlayerTeam team = server.getScoreboard().getPlayersTeam(PlayerNames.current(server, this.id, this.name));
        List<ServerPlayer> result = new ArrayList<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (team != null ? team.getPlayers().contains(player.getScoreboardName()) : player.getUUID().equals(this.id)) {
                result.add(player);
            }
        }
        return result;
    }

    void save(ValueOutput output) {
        output.storeNullable("Owner", UUIDUtil.CODEC, this.id);
        if (this.name != null) {
            output.putString("OwnerName", this.name);
        }
    }

    void load(ValueInput input) {
        this.id = input.read("Owner", UUIDUtil.CODEC).orElse(null);
        this.name = input.getString("OwnerName").orElse(null);
    }
}
