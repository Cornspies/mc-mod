package com.cornspies.fusionfactions.compat.mekanism;

import com.cornspies.fusionfactions.util.TeleportLock;

import mekanism.api.event.MekanismTeleportEvent;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

// Mekanism's teleporters (the block, the portable one and the Meka-Tool's unit) keep to our rules about teleporting (D100).
public final class MekanismTeleports {
    // A teleporter also takes along whoever rides on the entity, without an event of their own.
    public static void onTeleport(MekanismTeleportEvent event) {
        Component reason = TeleportLock.reason(event.getEntity(), event.getTargetLevel(), event.getTarget());
        if (reason != null) {
            event.setCanceled(true);
            event.getEntity().getSelfAndPassengers().forEach(rider -> {
                if (rider instanceof ServerPlayer player) {
                    player.sendOverlayMessage(reason);
                }
            });
        }
    }

    private MekanismTeleports() {
    }
}
