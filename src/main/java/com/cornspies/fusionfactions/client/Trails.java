package com.cornspies.fusionfactions.client;

import com.cornspies.fusionfactions.util.TrailPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// Draws the trails of missiles and rockets (TrailPayload): flames at the engine and smoke all along the way it came, so
// a trail has no gaps even at several blocks per tick. It hangs in the sky for a few seconds and carries their visibility
// at a distance.
public final class Trails {
    // Blocks between the puffs of smoke.
    private static final double MISSILE_SPACING = 0.7;
    private static final double INTERCEPTOR_SPACING = 0.8;
    // From the tail of a missile to the fire a hit has started on it.
    private static final double FIRE_OFFSET = 2.2;

    public static void register(RegisterClientPayloadHandlersEvent event) {
        event.register(TrailPayload.TYPE, Trails::handle);
    }

    private static void handle(TrailPayload payload, IPayloadContext context) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        Vec3 start = payload.start();
        Vec3 along = payload.along();
        switch (payload.style()) {
            case MISSILE -> missile(level, start, along);
            case BURNING_MISSILE -> {
                missile(level, start, along);
                Vec3 fire = start.subtract(along.normalize().scale(FIRE_OFFSET));
                puff(level, ParticleTypes.LARGE_SMOKE, fire, 4, 0.25, 0.8, 0.02);
                puff(level, ParticleTypes.FLAME, fire, 3, 0.3, 0.8, 0.02);
            }
            case INTERCEPTOR_ROCKET -> {
                smoke(level, start, along, INTERCEPTOR_SPACING, 0.05, 0.002);
                puff(level, ParticleTypes.FLAME, start, 2, 0.05, 0.05, 0.01);
            }
            case GUIDED_ROCKET -> {
                puff(level, ParticleTypes.FLAME, start, 1, 0.02, 0.02, 0.0);
                puff(level, ParticleTypes.LARGE_SMOKE, start, 1, 0.05, 0.05, 0.0);
                puff(level, ParticleTypes.SMOKE, start.add(along.scale(1.0 / 3.0)), 1, 0.04, 0.04, 0.0);
                puff(level, ParticleTypes.SMOKE, start.add(along.scale(2.0 / 3.0)), 1, 0.04, 0.04, 0.0);
            }
        }
    }

    private static void missile(ClientLevel level, Vec3 start, Vec3 along) {
        smoke(level, start, along, MISSILE_SPACING, 0.1, 0.005);
        puff(level, ParticleTypes.FLAME, start, 3, 0.08, 0.15, 0.01);
    }

    private static void smoke(ClientLevel level, Vec3 start, Vec3 along, double spacing, double spread, double speed) {
        int puffs = Math.max(1, (int) Math.ceil(along.length() / spacing));
        for (int i = 0; i < puffs; i++) {
            puff(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, start.add(along.scale(i / (double) puffs)), 1, spread, spread, speed);
        }
    }

    // Spread and speed like those of a particle the server sends, drawn whatever the particle setting is.
    private static void puff(ClientLevel level, ParticleOptions particle, Vec3 at, int count, double spread, double height, double speed) {
        RandomSource random = level.getRandom();
        for (int i = 0; i < count; i++) {
            level.addParticle(particle, true, true,
                    at.x + random.nextGaussian() * spread, at.y + random.nextGaussian() * height, at.z + random.nextGaussian() * spread,
                    random.nextGaussian() * speed, random.nextGaussian() * speed, random.nextGaussian() * speed);
        }
    }

    private Trails() {
    }
}
