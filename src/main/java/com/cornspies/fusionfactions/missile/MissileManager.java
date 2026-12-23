package com.cornspies.fusionfactions.missile;

import java.util.Iterator;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.MissileConfig;
import com.cornspies.fusionfactions.registry.ModSounds;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// Runs missile flights (DESIGN.md §6.5): launch climb, cruise, descent, impact. All state lives in MissileData.
public final class MissileManager {
    // The target area is loaded this long before impact, so the descent and the blast happen in loaded chunks.
    private static final int TARGET_LOAD_TICKS = 200;
    // If the descending missile hasn't hit anything this long after its impact time (it was killed, or got
    // stuck), it detonates at the target's surface.
    private static final int IMPACT_GRACE_TICKS = 100;
    // Blocks a blast breaks per tick; bigger blasts spread over a few ticks.
    private static final int BLOCKS_PER_TICK = 1024;
    // How often a flight looks for radars and interceptors to wake (D78), and how many chunks it loads for them per tick:
    // loading a chunk holds the server up until it is there.
    private static final int WAKE_INTERVAL_TICKS = 10;
    private static final int WAKE_CHUNKS_PER_TICK = 2;

    // Holds the launch chunk during the climb, the 3x3 chunks around the target from shortly before impact until the
    // blast is done (§3.2.5), and the radars and interceptors the missile wakes; also silos during a launch. Saved tickets
    // are dropped on load: the first tick re-forces what the flights still in the air need.
    private static final TicketController TICKETS = new TicketController(FusionFactions.id("missiles"), (level, tickets) -> {
        for (var owner : List.copyOf(tickets.getEntityTickets().keySet())) {
            tickets.removeAllTickets(owner);
        }
        for (var silo : List.copyOf(tickets.getBlockTickets().keySet())) {
            tickets.removeAllTickets(silo);
        }
    });

    // A blast's blocks still to break, a batch per tick. Not saved: after a restart the rest stays standing.
    record PendingBlast(ResourceKey<Level> dimension, @Nullable Explosion explosion, Iterator<BlockPos> blocks, @Nullable Runnable after,
            MissileFlight flight) {
    }

    public static void registerTicketController(RegisterTicketControllersEvent event) {
        event.register(TICKETS);
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        MissileData data = MissileData.get(server);
        long now = server.overworld().getGameTime();
        if (!data.ticketsRestored) {
            restoreTickets(server, data);
            data.ticketsRestored = true;
        }
        for (MissileFlight flight : List.copyOf(data.flights)) {
            tickFlight(server, data, flight, now);
        }
        breakBlocks(server, data);
        for (ServerLevel level : server.getAllLevels()) {
            EmpZone.tick(level);
        }
    }

    // Starts a flight from launchPos to target. The caller has checked range, power and raid windows.
    public static MissileFlight launch(ServerLevel level, MissileType type, int tier, BlockPos launchPos, BlockPos target, @Nullable Shooter shooter) {
        MissileData data = MissileData.get(level.getServer());
        long now = level.getServer().overworld().getGameTime();
        double distance = MissileFlight.horizontalDistance(launchPos, target);
        long impact = now + MissileFlight.flightTicks(distance, MissileConfig.flightSpeed());
        MissileFlight flight = new MissileFlight(data.nextId++, type, tier, level.dimension(), launchPos, target,
                shooter, now, impact, MissileFlight.Phase.LAUNCH);
        data.flights.add(flight);
        data.save(level.getServer());
        loadChunk(level, flight, launchPos);

        Vec3 start = Vec3.atBottomCenterOf(launchPos.above());
        level.addFreshEntity(MissileEntity.ascending(level, flight, start, shooter(level, flight)));
        level.playSound(null, start.x, start.y, start.z, ModSounds.MISSILE_LAUNCH.get(), SoundSource.BLOCKS, 8.0F, 1.0F);
        FusionFactions.LOGGER.info("Missile #{} ({} {}) launched from {} at {} in {} by {}, impact in {} s", flight.id(), type.getSerializedName(),
                tier, launchPos, target, level.dimension().identifier(), shooter != null ? shooter.name() : "the server",
                (impact - now) / 20);
        return flight;
    }

    static boolean isInPhase(MinecraftServer server, int flightId, MissileFlight.Phase phase) {
        MissileFlight flight = MissileData.get(server).find(flightId);
        return flight != null && flight.phase() == phase;
    }

    // Called by the descending missile when it hits a block or an entity.
    static void onImpact(ServerLevel level, MissileEntity missile, Vec3 at) {
        missile.discard();
        MissileData data = MissileData.get(level.getServer());
        MissileFlight flight = data.find(missile.flightId());
        if (flight != null && flight.phase() == MissileFlight.Phase.DESCENT) {
            detonate(level, data, flight, at, missile);
        }
    }

    // A missile on its way down was destroyed by bullets or an interceptor (D53): it bursts in the air without
    // harming anything, and the flight ends. Whoever launched it and whoever shot it down are told (D80).
    static void onShotDown(ServerLevel level, MissileEntity missile, DamageSource source) {
        Entity attacker = source.getEntity();
        missile.discard();
        MissileData data = MissileData.get(level.getServer());
        MissileFlight flight = data.find(missile.flightId());
        Vec3 at = missile.position().add(0.0, missile.getBbHeight() / 2.0, 0.0);
        burst(level, at);
        Component name = Component.translatable("item.fusionfactions." + missile.missileType().getSerializedName() + "_missile_" + missile.tier());
        InterceptorBlockEntity interceptor = source.getDirectEntity() instanceof InterceptorRocketEntity rocket ? rocket.interceptor() : null;
        if (flight != null) {
            FusionFactions.LOGGER.info("Missile #{} was shot down at {} by {}", flight.id(), BlockPos.containing(at),
                    interceptor != null ? "the interceptor at " + interceptor.getBlockPos().toShortString()
                            : attacker != null ? attacker.getName().getString() : "something");
            retire(level.getServer(), data, flight);
            BattleReports.onMissile(level, flight, false);
            if (shooter(level, flight) instanceof ServerPlayer launcher) {
                launcher.sendSystemMessage(Component.translatable("fusionfactions.missile.lost", name).withStyle(ChatFormatting.GOLD));
            }
        }
        if (interceptor != null) {
            interceptor.onKill(level, name);
        }
        if (attacker instanceof ServerPlayer player) {
            player.sendOverlayMessage(Component.translatable("fusionfactions.missile.shot_down"));
        }
    }

    // A missile bursting in the sky, to be seen from far away: a flash, a ball of fire with sparks flying out of it, and
    // smoke and embers that rain down.
    private static void burst(ServerLevel level, Vec3 at) {
        level.sendParticles(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFF0C0), true, true, at.x, at.y, at.z, 3, 0.6, 1.0, 0.6, 0.0);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, at.x, at.y, at.z, 3, 1.0, 1.5, 1.0, 0.0);
        level.sendParticles(new DustParticleOptions(0xFF7A18, 4.0F), true, true, at.x, at.y, at.z, 70, 1.6, 1.8, 1.6, 0.0);
        level.sendParticles(new DustParticleOptions(0xFFD24A, 4.0F), true, true, at.x, at.y, at.z, 45, 1.0, 1.2, 1.0, 0.0);
        level.sendParticles(ParticleTypes.FIREWORK, true, true, at.x, at.y, at.z, 70, 0.3, 0.3, 0.3, 0.4);
        level.sendParticles(ParticleTypes.LAVA, true, true, at.x, at.y, at.z, 45, 1.2, 1.5, 1.2, 0.0);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, true, true, at.x, at.y, at.z, 60, 1.2, 2.0, 1.2, 0.12);
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, at.x, at.y, at.z, 40, 1.6, 2.0, 1.6, 0.04);
        level.playSound(null, at.x, at.y, at.z, ModSounds.MISSILE_SHOT_DOWN.get(), SoundSource.BLOCKS, 10.0F, 1.0F);
    }

    // Removes every missile in flight without detonating it. Returns how many there were.
    public static int clearAll(MinecraftServer server) {
        MissileData data = MissileData.get(server);
        List<MissileFlight> flights = List.copyOf(data.flights);
        for (MissileFlight flight : flights) {
            // Their entities notice the flight is gone and remove themselves.
            retire(server, data, flight);
        }
        return flights.size();
    }

    // Removes one missile in flight without detonating it. Returns false if there is no such flight.
    public static boolean cancel(MinecraftServer server, int flightId) {
        MissileData data = MissileData.get(server);
        MissileFlight flight = data.find(flightId);
        if (flight == null) {
            return false;
        }
        retire(server, data, flight);
        return true;
    }

    private static void tickFlight(MinecraftServer server, MissileData data, MissileFlight flight, long now) {
        ServerLevel level = server.getLevel(flight.dimension());
        if (level == null) {
            retire(server, data, flight);
            return;
        }
        if (now >= flight.impactTime() - TARGET_LOAD_TICKS && !flight.targetLoaded) {
            loadTargetArea(level, flight, now);
            flight.targetLoaded = true;
        }
        wakeDefenses(server, level, flight, now);
        if (!flight.helpAsked && now >= flight.impactTime() - AirDefenseHelp.TICKS_BEFORE_IMPACT) {
            flight.helpAsked = true;
            AirDefenseHelp.ask(level, flight);
        }
        switch (flight.phase()) {
            case LAUNCH -> {
                if (now >= flight.launchTime() + MissileFlight.LAUNCH_TICKS) {
                    flight.setPhase(MissileFlight.Phase.CRUISE);
                    data.setDirty();
                    // On a flight so short that its target is already loaded, the two areas may overlap.
                    if (!flight.targetLoaded) {
                        unloadChunk(level, flight, ChunkPos.pack(flight.launchPos()));
                    }
                }
            }
            case CRUISE -> {
                if (now >= flight.descentStart()) {
                    flight.setPhase(MissileFlight.Phase.DESCENT);
                    data.setDirty();
                }
            }
            case DESCENT -> {
                if (!flight.descentSpawned) {
                    spawnDescent(level, flight, now);
                } else if (now >= flight.impactTime() + IMPACT_GRACE_TICKS) {
                    FusionFactions.LOGGER.warn("Missile #{} never hit anything, detonating it at the target", flight.id());
                    Vec3 ground = Vec3.atBottomCenterOf(level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, flight.target()));
                    // A stand-in that is never spawned, so the blast still has a missile as its direct source.
                    detonate(level, data, flight, ground, MissileEntity.descending(level, flight, ground, shooter(level, flight)));
                }
            }
        }
    }

    // The missile comes down above the target, at the height it should be at now: DESCENT_HEIGHT above the surface at the
    // start of the descent, less after a restart in the middle of one. The surface, not the marked block: that can lie in
    // a cave far below, and the missile would only show up right above the roof.
    private static void spawnDescent(ServerLevel level, MissileFlight flight, long now) {
        BlockPos target = flight.target();
        long remaining = Math.max(0, flight.impactTime() - now);
        int surface = Math.max(target.getY() + 1, level.getHeight(Heightmap.Types.MOTION_BLOCKING, target.getX(), target.getZ()));
        double y = surface + MissileEntity.DESCENT_SPEED * remaining;
        level.addFreshEntity(MissileEntity.descending(level, flight, new Vec3(target.getX() + 0.5, y, target.getZ() + 0.5), shooter(level, flight)));
        level.playSound(null, target.getX() + 0.5, target.getY() + 1.0, target.getZ() + 0.5, ModSounds.MISSILE_INCOMING.get(), SoundSource.BLOCKS, 6.0F, 1.0F);
        flight.descentSpawned = true;
    }

    // The flight ends here. Its blocks break over the next ticks; the target area stays loaded until then.
    private static void detonate(ServerLevel level, MissileData data, MissileFlight flight, Vec3 at, @Nullable Entity missile) {
        FusionFactions.LOGGER.info("Missile #{} hit {} in {}", flight.id(), BlockPos.containing(at), level.dimension().identifier());
        data.flights.remove(flight);
        data.save(level.getServer());
        BattleReports.onMissile(level, flight, true);
        MissileBlast.Result blast = MissileBlast.detonate(level, flight.type(), flight.tier(), at, missile, flight.shooter());
        if (blast == null) {
            FusionFactions.LOGGER.info("Missile #{}'s explosion was cancelled by another mod", flight.id());
        }
        data.pending.add(new PendingBlast(level.dimension(), blast == null ? null : blast.explosion(),
                blast == null ? List.<BlockPos>of().iterator() : blast.blocks().iterator(), blast == null ? null : blast.after(), flight));
    }

    private static void breakBlocks(MinecraftServer server, MissileData data) {
        int budget = BLOCKS_PER_TICK;
        while (budget > 0 && !data.pending.isEmpty()) {
            PendingBlast blast = data.pending.peek();
            ServerLevel level = server.getLevel(blast.dimension());
            if (level != null) {
                while (budget > 0 && blast.blocks().hasNext()) {
                    BlockPos pos = blast.blocks().next();
                    BlockState before = level.getBlockState(pos);
                    MissileBlast.breakBlock(level, blast.explosion(), pos);
                    if (!before.isAir() && !level.getBlockState(pos).is(before.getBlock())) {
                        BattleReports.onBlockBroken(server, blast.flight(), before.getBlock(), before.hasBlockEntity());
                    }
                    budget--;
                }
                if (blast.blocks().hasNext()) {
                    return;
                }
                if (blast.after() != null) {
                    blast.after().run();
                }
                unloadChunks(level, blast.flight());
            }
            data.pending.poll();
        }
    }

    private static void restoreTickets(MinecraftServer server, MissileData data) {
        for (MissileFlight flight : data.flights) {
            ServerLevel level = server.getLevel(flight.dimension());
            if (level != null && flight.phase() == MissileFlight.Phase.LAUNCH) {
                loadChunk(level, flight, flight.launchPos());
            }
        }
    }

    private static void retire(MinecraftServer server, MissileData data, MissileFlight flight) {
        data.flights.remove(flight);
        data.save(server);
        ServerLevel level = server.getLevel(flight.dimension());
        if (level != null) {
            unloadChunks(level, flight);
        }
    }

    // Radars and interceptors work even if nobody is near enough to keep them loaded (D78). The missile wakes every radar
    // it comes in range of and, before its descent, every interceptor that reaches its target, together with the chunks
    // between the two: that's where the interceptor's rockets fly.
    private static void wakeDefenses(MinecraftServer server, ServerLevel level, MissileFlight flight, long now) {
        if (now % WAKE_INTERVAL_TICKS == 0) {
            AirDefenseData defenses = AirDefenseData.get(server);
            BlockPos position = BlockPos.containing(flight.horizontalPosition(now));
            for (BlockPos radar : defenses.radars(level)) {
                if (MissileFlight.horizontalDistance(radar, position) <= MissileConfig.radarRange()) {
                    wakeChunks(flight, radar, radar);
                }
            }
            if (flight.targetLoaded) {
                for (BlockPos interceptor : defenses.interceptors(level)) {
                    if (MissileFlight.horizontalDistance(interceptor, flight.target()) <= MissileConfig.interceptorRange()) {
                        wakeChunks(flight, interceptor, flight.target());
                    }
                }
            }
        }
        for (int i = 0; i < WAKE_CHUNKS_PER_TICK && !flight.wakingChunks.isEmpty(); i++) {
            loadChunk(level, flight, flight.wakingChunks.removeFirstLong());
        }
    }

    // Queues the rectangle of chunks between two positions.
    private static void wakeChunks(MissileFlight flight, BlockPos from, BlockPos to) {
        ChunkPos.rangeClosed(ChunkPos.containing(from), ChunkPos.containing(to)).mapToLong(ChunkPos::pack)
                .filter(chunk -> !flight.loadedChunks.contains(chunk)).forEach(flight.wakingChunks::add);
    }

    private static @Nullable Entity shooter(ServerLevel level, MissileFlight flight) {
        return flight.shooter() == null ? null : flight.shooter().online(level.getServer());
    }

    // A few chunks per tick, before those of the air defenses. All at once if the missile is about to come down, after a
    // restart.
    private static void loadTargetArea(ServerLevel level, MissileFlight flight, long now) {
        int radius = SectionPos.blockToSectionCoord(MissileBlast.reach(flight.type(), flight.tier()) + SectionPos.SECTION_MAX_INDEX);
        ChunkPos.rangeClosed(ChunkPos.containing(flight.target()), Math.max(1, radius)).forEach(chunk -> {
            if (now >= flight.descentStart() - WAKE_INTERVAL_TICKS) {
                loadChunk(level, flight, chunk.pack());
            } else if (!flight.loadedChunks.contains(chunk.pack())) {
                flight.wakingChunks.addAndMoveToFirst(chunk.pack());
            }
        });
    }

    // Keeps a silo's chunk loaded during a launch, also when everybody leaves.
    static void holdSilo(ServerLevel level, BlockPos controller, boolean hold) {
        ChunkPos chunk = ChunkPos.containing(controller);
        TICKETS.forceChunk(level, controller, chunk.x(), chunk.z(), hold, false);
    }

    private static void loadChunk(ServerLevel level, MissileFlight flight, BlockPos pos) {
        loadChunk(level, flight, ChunkPos.pack(pos));
    }

    // Keeps a chunk loaded and ticking until unloadChunk, or until the flight is over.
    private static void loadChunk(ServerLevel level, MissileFlight flight, long chunk) {
        if (flight.loadedChunks.add(chunk)) {
            TICKETS.forceChunk(level, flight.ticketOwner(), ChunkPos.getX(chunk), ChunkPos.getZ(chunk), true, false);
        }
    }

    private static void unloadChunk(ServerLevel level, MissileFlight flight, long chunk) {
        if (flight.loadedChunks.remove(chunk)) {
            TICKETS.forceChunk(level, flight.ticketOwner(), ChunkPos.getX(chunk), ChunkPos.getZ(chunk), false, false);
        }
    }

    private static void unloadChunks(ServerLevel level, MissileFlight flight) {
        flight.wakingChunks.clear();
        for (long chunk : flight.loadedChunks.toLongArray()) {
            unloadChunk(level, flight, chunk);
        }
    }

    private MissileManager() {
    }
}
