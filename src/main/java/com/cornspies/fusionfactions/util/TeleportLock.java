package com.cornspies.fusionfactions.util;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.config.CombatConfig;
import com.cornspies.fusionfactions.registry.ModAttachments;
import com.cornspies.fusionfactions.supplydrop.SupplyDropData;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

// Nobody teleports out of a fight, and nobody comes to or leaves a supply crate that way (D100): crates are there to be fought
// over on foot. Counts for Mekanism's teleporters (compat.mekanism.MekanismTeleports) and for going to the team's home
// (team.TeamHomes), not for players in creative mode.
public final class TeleportLock {
    // Game time until which a player is in a fight. Not saved, and gone after a death.
    public static final class Fight {
        private long until;
    }

    public static void onDamage(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer hurt && event.getSource().getEntity() instanceof ServerPlayer attacker && attacker != hurt
                && event.getInflictedDamage() > 0.0F) {
            long until = now(hurt) + CombatConfig.teleportLockTicks();
            hurt.getData(ModAttachments.FIGHT).until = until;
            attacker.getData(ModAttachments.FIGHT).until = until;
        }
    }

    // Why an entity, with whoever rides on it, can't teleport there, or null if it can.
    public static @Nullable Component reason(Entity entity, ServerLevel to, Vec3 target) {
        if (!(entity.level() instanceof ServerLevel from) || entity instanceof ServerPlayer player && player.hasInfiniteMaterials()) {
            return null;
        }
        long fight = entity.getSelfAndPassengers().filter(ServerPlayer.class::isInstance)
                .mapToLong(rider -> rider.getData(ModAttachments.FIGHT).until - now(rider)).max().orElse(0);
        // The setting may have become shorter since the last hit.
        long left = Math.min(fight, CombatConfig.teleportLockTicks());
        if (left > 0) {
            return Component.translatable("fusionfactions.teleport.fight", Durations.ofSeconds(Math.ceilDiv(left, 20))).withStyle(ChatFormatting.RED);
        }
        if (nearDrop(from, entity.position()) || nearDrop(to, target)) {
            return Component.translatable("fusionfactions.teleport.crate").withStyle(ChatFormatting.RED);
        }
        return null;
    }

    private static boolean nearDrop(ServerLevel level, Vec3 pos) {
        double radius = CombatConfig.crateTeleportRadius();
        return radius > 0 && SupplyDropData.get(level.getServer()).drops().stream().anyMatch(drop -> drop.dimension().equals(level.dimension())
                && Vec3.atBottomCenterOf(drop.position()).subtract(pos).horizontalDistanceSqr() <= radius * radius);
    }

    private static long now(Entity entity) {
        return entity.level().getServer().overworld().getGameTime();
    }

    private TeleportLock() {
    }
}
