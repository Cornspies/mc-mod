package com.cornspies.fusionfactions.home;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.registry.ModAttachments;
import com.cornspies.fusionfactions.util.Durations;
import com.cornspies.fusionfactions.util.TeleportLock;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// A player who is waiting to go home (Homes.go) or to a warp (Warps.go): they have to stand still for a moment. The rules about
// teleporting in fights and near supply drops count here too (D100, TeleportLock).
public final class HomeTrip {
    // How far players may drift while they wait, for example because others push them.
    private static final double MAX_DRIFT = 1.0;

    // Not saved, and gone after a death.
    public static final class State {
        private @Nullable HomeTrip trip;
    }

    private final Places places;
    private final String name;
    private final Home home;
    private final ServerLevel from;
    private final Vec3 start;
    private int ticksLeft;
    private @Nullable CompletableFuture<?> loading;

    private HomeTrip(ServerPlayer player, Places places, String name, Home home, int ticks) {
        this.places = places;
        this.name = name;
        this.home = home;
        this.from = player.level();
        this.start = player.position();
        this.ticksLeft = ticks;
    }

    // Returns why the player can't go there now, or null if they are waiting. The last trip is a game time, or null if there was
    // none; the cooldown runs from then on.
    static @Nullable Component begin(ServerPlayer player, Places places, String name, Home home, int ticks, @Nullable Long lastTrip, int cooldown) {
        // A trip in the future is from another world, whose data somebody has copied.
        long wait = lastTrip == null || lastTrip > now(player) ? 0 : lastTrip + cooldown - now(player);
        if (wait > 0) {
            return Component.translatable("commands.fusionfactions.homes.error.cooldown", Durations.ofSeconds(Math.ceilDiv(wait, 20)));
        }
        HomeTrip trip = new HomeTrip(player, places, name, home, ticks);
        Component locked = trip.locked(player);
        if (locked == null) {
            player.getData(ModAttachments.HOME_TRIP).trip = trip;
        }
        return locked;
    }

    static long now(ServerPlayer player) {
        return player.level().getServer().overworld().getGameTime();
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            tick(player);
        }
    }

    // Public for game tests, whose players don't tick.
    public static void tick(ServerPlayer player) {
        State state = player.getExistingDataOrNull(ModAttachments.HOME_TRIP);
        if (state != null && state.trip != null) {
            state.trip.tick(player, state);
        }
    }

    public static void onDamage(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getInflictedDamage() > 0.0F) {
            State state = player.getExistingDataOrNull(ModAttachments.HOME_TRIP);
            if (state != null && state.trip != null) {
                cancel(player, state, state.trip.text("hurt"));
            }
        }
    }

    private void tick(ServerPlayer player, State state) {
        Component interruption = this.interruption(player);
        if (interruption != null) {
            cancel(player, state, interruption);
            return;
        }
        if (this.ticksLeft > 0) {
            if (this.ticksLeft % 20 == 0) {
                player.sendOverlayMessage(Component.translatable(this.places.tripTexts() + "countdown", this.name, Durations.ofTicks(this.ticksLeft)));
            }
            // Everyone nearby can see that somebody is about to leave.
            if (this.ticksLeft % 2 == 0) {
                this.from.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 0.8, player.getZ(), 3, 0.3, 0.5, 0.3, 0.5);
            }
            this.ticksLeft--;
            return;
        }
        ServerLevel to = this.to(player);
        // In the background, so the server doesn't wait for it.
        if (this.loading == null) {
            this.loading = to.getChunkSource().addTicketAndLoadWithRadius(TicketType.PLAYER_SPAWN, ChunkPos.containing(this.home.place().pos()), 0);
        }
        if (this.loading.isDone()) {
            state.trip = null;
            this.arrive(player, to);
        }
    }

    private static void cancel(ServerPlayer player, State state, Component reason) {
        state.trip = null;
        player.sendOverlayMessage(reason.copy().withStyle(ChatFormatting.RED));
    }

    // Why the player can't go on waiting, or null.
    private @Nullable Component interruption(ServerPlayer player) {
        if (!player.isAlive() || player.level() != this.from || player.position().distanceToSqr(this.start) > MAX_DRIFT * MAX_DRIFT) {
            return this.text("moved");
        }
        // Also if it was the home of a team that the player has left.
        if (!this.home.equals(this.places.all().get(this.name))) {
            return this.text("changed");
        }
        return this.locked(player);
    }

    private void arrive(ServerPlayer player, ServerLevel to) {
        Vec3 spot = Home.arrival(to, this.home.place().pos());
        if (spot == null) {
            player.sendOverlayMessage(this.blocked());
            return;
        }
        // The same as for /tp, so other mods can object.
        EntityTeleportEvent.TeleportCommand event = EventHooks.onEntityTeleportCommand(player, to, spot.x, spot.y, spot.z);
        if (event.isCanceled() || !player.teleportTo(to, event.getTargetX(), event.getTargetY(), event.getTargetZ(), Set.of(), this.home.yRot(), 0.0F, true)) {
            return;
        }
        player.resetFallDistance();
        this.places.arrived();
        this.from.playSound(null, this.start.x, this.start.y, this.start.z, SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS);
        to.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS);
        player.sendOverlayMessage(this.text("arrived"));
    }

    private @Nullable Component locked(ServerPlayer player) {
        ServerLevel to = this.to(player);
        return to == null ? this.blocked() : TeleportLock.reason(player, to, Vec3.atBottomCenterOf(this.home.place().pos()));
    }

    // Null if the dimension is gone.
    private @Nullable ServerLevel to(ServerPlayer player) {
        return player.level().getServer().getLevel(this.home.place().dimension());
    }

    private Component blocked() {
        return this.places.blocked().copy().withStyle(ChatFormatting.RED);
    }

    private Component text(String key) {
        return Component.translatable(this.places.tripTexts() + key, this.name);
    }
}
