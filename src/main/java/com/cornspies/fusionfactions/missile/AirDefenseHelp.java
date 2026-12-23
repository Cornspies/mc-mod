package com.cornspies.fusionfactions.missile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.cornspies.fusionfactions.config.MissileConfig;
import com.cornspies.fusionfactions.registry.ModSounds;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;

// Shortly before a missile comes down, interceptors that could reach it but can't fire tell the team of the player who placed
// them, and say why (D97): no rockets, no power, a roof above them, or an EMP.
final class AirDefenseHelp {
    // Late enough that every interceptor is awake (MissileManager.wakeDefenses), and that they don't replace a radar.
    static final int TICKS_BEFORE_IMPACT = 120;
    private static final int SHOWN = 3;

    static void ask(ServerLevel level, MissileFlight flight) {
        Map<ServerPlayer, List<InterceptorBlockEntity>> calls = new LinkedHashMap<>();
        for (BlockPos pos : AirDefenseData.get(level.getServer()).interceptors(level)) {
            if (MissileFlight.horizontalDistance(pos, flight.target()) <= MissileConfig.interceptorRange() && level.isLoaded(pos)
                    && level.getBlockEntity(pos) instanceof InterceptorBlockEntity interceptor && interceptor.needsHelp(level.getGameTime())) {
                for (ServerPlayer player : interceptor.owners(level.getServer())) {
                    calls.computeIfAbsent(player, key -> new ArrayList<>()).add(interceptor);
                }
            }
        }
        calls.forEach((player, interceptors) -> tell(player, interceptors, flight));
    }

    private static void tell(ServerPlayer player, List<InterceptorBlockEntity> interceptors, MissileFlight flight) {
        MutableComponent list = Component.empty();
        for (InterceptorBlockEntity interceptor : interceptors.subList(0, Math.min(SHOWN, interceptors.size()))) {
            BlockPos pos = interceptor.getBlockPos();
            if (!list.getSiblings().isEmpty()) {
                list.append(", ");
            }
            list.append(Component.translatable("fusionfactions.air_defense.entry", pos.getX(), pos.getY(), pos.getZ(),
                    Component.translatable("fusionfactions.air_defense.reason." + interceptor.status().name().toLowerCase(Locale.ROOT))));
        }
        if (interceptors.size() > SHOWN) {
            list.append(", ").append(Component.translatable("fusionfactions.air_defense.more", interceptors.size() - SHOWN));
        }
        player.sendSystemMessage(Component.translatable("fusionfactions.air_defense.prefix").withStyle(ChatFormatting.GOLD).append(" ")
                .append(Component.translatable("fusionfactions.air_defense.help", flight.target().getX(), flight.target().getZ(), list)
                        .withStyle(ChatFormatting.RED)));
        if (player.connection != null) {
            player.connection.send(new ClientboundSoundPacket(ModSounds.RADAR_ALERT, SoundSource.BLOCKS, player.getX(), player.getY(), player.getZ(),
                    1.0F, 0.7F, player.getRandom().nextLong()));
        }
    }

    private AirDefenseHelp() {
    }
}
