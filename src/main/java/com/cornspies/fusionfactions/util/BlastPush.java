package com.cornspies.fusionfactions.util;

import net.minecraft.network.protocol.game.ClientboundAddEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

// Pushes an entity away from a blast like vanilla's ServerExplosion: a player's own client moves them, so it has to be
// told.
public final class BlastPush {
    public static void push(Entity entity, Vec3 push) {
        if (!entity.isPushedByExplosions()) {
            return;
        }
        if (entity.getControllingPassengerOrSelf() instanceof ServerPlayer player) {
            // Fake players (other mods' machines, test players) may have no connection.
            if (player.connection != null) {
                player.connection.send(new ClientboundAddEntityMotionPacket(entity.getId(), push));
            }
            if (!entity.canSimulateMovement()) {
                return;
            }
        }
        entity.pushFromExplosion(push);
    }

    private BlastPush() {
    }
}
