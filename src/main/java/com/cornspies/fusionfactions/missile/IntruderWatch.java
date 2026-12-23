package com.cornspies.fusionfactions.missile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.cornspies.fusionfactions.config.MissileConfig;
import com.cornspies.fusionfactions.util.Compass;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

// A radar also notices players who aren't on its owner's team (D98) and tells the team where they are, but not who. Once for
// each of them until they have been gone for a minute, and at most every 30 seconds. Invisible players stay unnoticed.
public final class IntruderWatch {
    private static final int FORGET_TICKS = 60 * 20;
    private static final int PAUSE_TICKS = 30 * 20;

    // The intruders the team knows of, with the game time they were last seen.
    private final Map<UUID, Long> known = new HashMap<>();
    private long quietUntil;

    // Every second while the radar works.
    void scan(ServerLevel level, BlockPos radar, BlockOwner owner) {
        int range = MissileConfig.intruderRange();
        Set<String> team = owner.names(level.getServer());
        if (range == 0 || team.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        this.known.values().removeIf(seen -> now - seen > FORGET_TICKS);
        List<ServerPlayer> fresh = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (team.contains(player.getScoreboardName()) || !player.isAlive() || player.isSpectator() || player.hasInfiniteMaterials()
                    || player.isInvisible() || MissileFlight.horizontalDistance(radar, player.blockPosition()) > range) {
                continue;
            }
            if (this.known.containsKey(player.getUUID())) {
                this.known.put(player.getUUID(), now);
            } else {
                fresh.add(player);
            }
        }
        if (fresh.isEmpty() || now < this.quietUntil) {
            return;
        }
        List<ServerPlayer> recipients = owner.online(level.getServer());
        // Until somebody has heard of them, like the radar's missile alerts.
        if (recipients.isEmpty()) {
            return;
        }
        fresh.forEach(player -> this.known.put(player.getUUID(), now));
        this.quietUntil = now + PAUSE_TICKS;
        Component message = message(radar, fresh);
        Holder<SoundEvent> sound = SoundEvents.NOTE_BLOCK_PLING;
        for (ServerPlayer player : recipients) {
            player.sendSystemMessage(message);
            if (player.connection != null) {
                player.connection.send(new ClientboundSoundPacket(sound, SoundSource.BLOCKS, player.getX(), player.getY(), player.getZ(),
                        0.6F, 0.6F, player.getRandom().nextLong()));
            }
        }
    }

    // Whether another team has a radar this close to a player. Its power doesn't matter here: it is their base, anyway.
    public static boolean isIntruder(ServerPlayer player) {
        ServerLevel level = player.level();
        int range = MissileConfig.intruderRange();
        return range > 0 && AirDefenseData.get(level.getServer()).radars(level).stream()
                .filter(pos -> MissileFlight.horizontalDistance(pos, player.blockPosition()) <= range)
                .map(level::getBlockEntity).filter(RadarBlockEntity.class::isInstance)
                .map(radar -> ((RadarBlockEntity) radar).owner().names(level.getServer()))
                .anyMatch(team -> !team.isEmpty() && !team.contains(player.getScoreboardName()));
    }

    // Where the first one is, and how many there are.
    private static Component message(BlockPos radar, List<ServerPlayer> intruders) {
        BlockPos at = intruders.getFirst().blockPosition();
        int distance = (int) Math.round(MissileFlight.horizontalDistance(radar, at));
        Component direction = Component.translatable("fusionfactions.direction." + Compass.direction(at.getX() - radar.getX(), at.getZ() - radar.getZ()));
        return Component.translatable("fusionfactions.radar.prefix", radar.getX(), radar.getY(), radar.getZ()).withStyle(ChatFormatting.GOLD)
                .append(" ")
                .append((intruders.size() == 1 ? Component.translatable("fusionfactions.radar.intruder", distance, direction)
                        : Component.translatable("fusionfactions.radar.intruders", intruders.size(), distance, direction)).withStyle(ChatFormatting.YELLOW));
    }
}
