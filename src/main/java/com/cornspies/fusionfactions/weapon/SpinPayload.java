package com.cornspies.fusionfactions.weapon;

import com.cornspies.fusionfactions.FusionFactions;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// Server to client: a player pulled the trigger of a weapon that spins up (the gatling), with its spin-up in ticks, or
// released it (0). Clients nearby play the spin-up sound only while the trigger is held (client.SpinSounds). The
// shooter's own client follows its trigger itself and gets none of these.
public record SpinPayload(int playerId, int spinUpTicks) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SpinPayload> TYPE = new CustomPacketPayload.Type<>(FusionFactions.id("spin"));
    public static final StreamCodec<ByteBuf, SpinPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SpinPayload::playerId,
            ByteBufCodecs.VAR_INT, SpinPayload::spinUpTicks,
            SpinPayload::new);
    // The distance the spin-up sound fades out at (sounds.json).
    private static final double RANGE = 32.0;

    // The client registers the handler (client.SpinSounds), so no client code is referenced here.
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC);
    }

    // spinUpTicks: the weapon's spin-up when the trigger is pulled, 0 when it is released.
    public static void broadcast(Player shooter, int spinUpTicks) {
        if (shooter.level() instanceof ServerLevel level) {
            PacketDistributor.sendToPlayersNear(level, shooter instanceof ServerPlayer player ? player : null, shooter.getX(), shooter.getY(),
                    shooter.getZ(), RANGE, new SpinPayload(shooter.getId(), Math.max(0, spinUpTicks)));
        }
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
