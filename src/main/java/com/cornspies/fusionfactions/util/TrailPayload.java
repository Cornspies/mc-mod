package com.cornspies.fusionfactions.util;

import com.cornspies.fusionfactions.FusionFactions;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// Server to client: the trail a missile or rocket left in one tick, which client.Trails draws. Sent as vanilla particles,
// every puff of smoke is a packet of its own to everyone within RANGE, which adds up during a salvo.
// start: where the flames are; along: from there along the piece of its path that is filled with smoke.
public record TrailPayload(Style style, Vec3 start, Vec3 along) implements CustomPacketPayload {
    public enum Style {
        MISSILE,
        // A missile that was hit but not brought down.
        BURNING_MISSILE,
        INTERCEPTOR_ROCKET,
        GUIDED_ROCKET
    }

    // Trails carry far, like vanilla's long-range particles.
    private static final double RANGE = 512.0;

    public static final CustomPacketPayload.Type<TrailPayload> TYPE = new CustomPacketPayload.Type<>(FusionFactions.id("trail"));
    private static final StreamCodec<ByteBuf, Style> STYLE_CODEC = ByteBufCodecs.idMapper(i -> Style.values()[Math.floorMod(i, Style.values().length)],
            Style::ordinal);
    public static final StreamCodec<ByteBuf, TrailPayload> STREAM_CODEC = StreamCodec.composite(
            STYLE_CODEC, TrailPayload::style,
            Vec3.STREAM_CODEC, TrailPayload::start,
            Vec3.LP_STREAM_CODEC, TrailPayload::along,
            TrailPayload::new);

    // The client registers the handler (client.Trails), so no client code is referenced here.
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC);
    }

    public static void broadcast(ServerLevel level, Style style, Vec3 start, Vec3 along) {
        PacketDistributor.sendToPlayersNear(level, null, start.x, start.y, start.z, RANGE, new TrailPayload(style, start, along));
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
