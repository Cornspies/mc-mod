package com.cornspies.fusionfactions.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.cornspies.fusionfactions.team.TeamData;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.world.scores.PlayerTeam;

// Nothing else tells us that a team is gone, whether through our commands, /team remove or another mod. Otherwise the next team
// of that name could go to the old one's home (D106).
@Mixin(ServerScoreboard.class)
abstract class ServerScoreboardMixin {
    @Shadow
    @Final
    private MinecraftServer server;

    @Inject(method = "onTeamRemoved", at = @At("TAIL"))
    private void fusionfactions$forgetTeam(PlayerTeam team, CallbackInfo info) {
        TeamData.get(this.server).forget(team);
    }
}
