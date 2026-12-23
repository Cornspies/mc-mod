package com.cornspies.fusionfactions.team;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.SortedMap;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.config.TeamConfig;
import com.cornspies.fusionfactions.missile.IntruderWatch;
import com.cornspies.fusionfactions.registry.ModAttachments;
import com.cornspies.fusionfactions.util.Durations;
import com.cornspies.fusionfactions.util.TeleportLock;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// A team's homes (D106, DESIGN.md §6c.5): its leader sets them, its members go there. Each team has one, unless the server's
// settings allow more; they are told apart by their names. The rules about teleporting in fights and near supply drops count
// here too (D100, TeleportLock). As in Teams, every action returns why it isn't possible, or null.
public final class TeamHomes {
    private static final String DEFAULT_NAME = "base";
    private static final int MAX_NAME_LENGTH = 16;
    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1," + MAX_NAME_LENGTH + "}");
    // How far players may drift while they wait, for example because others push them.
    private static final double MAX_DRIFT = 1.0;

    // The block that the leader stood in, and which way they looked.
    record Home(GlobalPos place, float yRot) {
        static final Codec<Home> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                GlobalPos.MAP_CODEC.forGetter(Home::place),
                Codec.FLOAT.fieldOf("yaw").forGetter(Home::yRot))
                .apply(instance, Home::new));

        Component position() {
            BlockPos pos = this.place.pos();
            return Component.translatable("commands.fusionfactions.drop.position", pos.getX(), pos.getY(), pos.getZ());
        }

        Component dimension() {
            return CommonHooks.getDimensionDescription(this.place.dimension());
        }
    }

    // Not saved, and gone after a death.
    public static final class State {
        private @Nullable Trip trip;
    }

    // A player who is waiting to go home.
    private static final class Trip {
        private final String name;
        private final Home home;
        private final ServerLevel from;
        private final Vec3 start;
        private int ticksLeft = TeamConfig.homeWarmupTicks();
        private @Nullable CompletableFuture<?> loading;

        private Trip(ServerPlayer player, String name, Home home) {
            this.name = name;
            this.home = home;
            this.from = player.level();
            this.start = player.position();
        }
    }

    // The homes a player can go to.
    public static List<String> names(ServerPlayer player) {
        PlayerTeam team = Teams.of(player);
        return team == null ? List.of() : List.copyOf(TeamData.get(player.level().getServer()).homes(team).keySet());
    }

    // Where the leader stands becomes the team's home.
    public static @Nullable Component set(ServerPlayer player, @Nullable String name) {
        int max = TeamConfig.maxHomes();
        if (max == 0) {
            return Teams.error("homes_off");
        }
        PlayerTeam team = Teams.of(player);
        if (team == null) {
            return Teams.error("no_team");
        }
        if (!Teams.isLeader(player, team)) {
            return Teams.error("not_leader");
        }
        String which = name == null ? DEFAULT_NAME : name.toLowerCase(Locale.ROOT);
        if (!NAME.matcher(which).matches()) {
            return Teams.error("bad_home_name", MAX_NAME_LENGTH);
        }
        MinecraftServer server = player.level().getServer();
        TeamData data = TeamData.get(server);
        List<String> names = List.copyOf(data.homes(team).keySet());
        // If there can only be one, it moves, whatever it was called.
        String old = max == 1 && names.size() == 1 ? names.getFirst() : which;
        if (!names.contains(old) && names.size() >= max) {
            return Teams.error("home_limit", max, String.join(", ", names));
        }
        BlockPos pos = player.blockPosition();
        if (arrival(player.level(), pos) == null) {
            return Teams.error("bad_home");
        }
        // Or raiders who got into a base once could come back whenever they like.
        if (IntruderWatch.isIntruder(player)) {
            return Teams.error("enemy_radar");
        }
        Home home = new Home(GlobalPos.of(player.level().dimension(), pos), player.getYRot());
        data.setHome(team, old, null);
        data.setHome(team, which, home);
        Teams.tell(server, team, Component.translatable("fusionfactions.team.home_set", player.getScoreboardName(), which, home.position(), home.dimension(),
                "/ff home" + (data.homes(team).size() > 1 ? " " + which : "")));
        return null;
    }

    public static @Nullable Component remove(ServerPlayer player, @Nullable String name) {
        PlayerTeam team = Teams.of(player);
        if (team == null) {
            return Teams.error("no_team");
        }
        if (!Teams.isLeader(player, team)) {
            return Teams.error("not_leader");
        }
        MinecraftServer server = player.level().getServer();
        TeamData data = TeamData.get(server);
        SortedMap<String, Home> homes = data.homes(team);
        String which = pick(homes, name);
        if (!homes.containsKey(which)) {
            return unknown(homes, which);
        }
        data.setHome(team, which, null);
        Teams.tell(server, team, Component.translatable("fusionfactions.team.home_removed", player.getScoreboardName(), which));
        return null;
    }

    // Takes a player home once they have stood still for a moment.
    public static @Nullable Component go(ServerPlayer player, @Nullable String name) {
        int max = TeamConfig.maxHomes();
        if (max == 0) {
            return Teams.error("homes_off");
        }
        PlayerTeam team = Teams.of(player);
        if (team == null) {
            return Teams.error("no_team");
        }
        TeamData data = TeamData.get(player.level().getServer());
        SortedMap<String, Home> homes = data.homes(team);
        // Only if the setting was lowered later: which of them go is the leader's choice.
        if (homes.size() > max) {
            return Teams.error("too_many_homes", homes.size(), max);
        }
        String which = pick(homes, name);
        Home home = homes.get(which);
        if (home == null) {
            return unknown(homes, which);
        }
        // The setting may have become shorter since.
        long wait = Math.min(data.homeCooldowns.getOrDefault(player.getUUID(), 0L) - Teams.now(player), TeamConfig.homeCooldownTicks());
        if (wait > 0) {
            return Teams.error("home_cooldown", Durations.ofSeconds(Math.ceilDiv(wait, 20)));
        }
        Component locked = locked(player, home);
        if (locked == null) {
            player.getData(ModAttachments.HOME_TRIP).trip = new Trip(player, which, home);
        }
        return locked;
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            tick(player);
        }
    }

    // Public for game tests, whose players don't tick.
    public static void tick(ServerPlayer player) {
        State state = player.getExistingDataOrNull(ModAttachments.HOME_TRIP);
        if (state == null || state.trip == null) {
            return;
        }
        Trip trip = state.trip;
        Component interruption = interruption(player, trip);
        if (interruption != null) {
            cancel(player, state, interruption);
            return;
        }
        if (trip.ticksLeft > 0) {
            if (trip.ticksLeft % 20 == 0) {
                player.sendOverlayMessage(Component.translatable("fusionfactions.home.countdown", Durations.ofTicks(trip.ticksLeft)));
            }
            // Everyone nearby can see that somebody is about to leave.
            if (trip.ticksLeft % 2 == 0) {
                trip.from.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 0.8, player.getZ(), 3, 0.3, 0.5, 0.3, 0.5);
            }
            trip.ticksLeft--;
            return;
        }
        ServerLevel to = level(player, trip.home);
        // In the background, so the server doesn't wait for it.
        if (trip.loading == null) {
            trip.loading = to.getChunkSource().addTicketAndLoadWithRadius(TicketType.PLAYER_SPAWN, ChunkPos.containing(trip.home.place().pos()), 0);
        }
        if (trip.loading.isDone()) {
            state.trip = null;
            arrive(player, to, trip.home);
        }
    }

    public static void onDamage(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getInflictedDamage() > 0.0F) {
            State state = player.getExistingDataOrNull(ModAttachments.HOME_TRIP);
            if (state != null && state.trip != null) {
                cancel(player, state, Component.translatable("fusionfactions.home.hurt"));
            }
        }
    }

    private static void cancel(ServerPlayer player, State state, Component reason) {
        state.trip = null;
        player.sendOverlayMessage(reason.copy().withStyle(ChatFormatting.RED));
    }

    // Why a player can't go on waiting, or null.
    private static @Nullable Component interruption(ServerPlayer player, Trip trip) {
        if (!player.isAlive() || player.level() != trip.from || player.position().distanceToSqr(trip.start) > MAX_DRIFT * MAX_DRIFT) {
            return Component.translatable("fusionfactions.home.moved");
        }
        PlayerTeam team = Teams.of(player);
        if (team == null || !trip.home.equals(TeamData.get(player.level().getServer()).homes(team).get(trip.name))) {
            return Component.translatable("fusionfactions.home.changed");
        }
        return locked(player, trip.home);
    }

    private static void arrive(ServerPlayer player, ServerLevel to, Home home) {
        Vec3 spot = arrival(to, home.place().pos());
        if (spot == null) {
            player.sendOverlayMessage(blocked());
            return;
        }
        // The same as for /tp, so other mods can object.
        EntityTeleportEvent.TeleportCommand event = EventHooks.onEntityTeleportCommand(player, to, spot.x, spot.y, spot.z);
        ServerLevel from = player.level();
        Vec3 start = player.position();
        if (event.isCanceled() || !player.teleportTo(to, event.getTargetX(), event.getTargetY(), event.getTargetZ(), Set.of(), home.yRot(), 0.0F, true)) {
            return;
        }
        player.resetFallDistance();
        TeamData.get(to.getServer()).homeCooldowns.put(player.getUUID(), Teams.now(player) + TeamConfig.homeCooldownTicks());
        from.playSound(null, start.x, start.y, start.z, SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS);
        to.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS);
        player.sendOverlayMessage(Component.translatable("fusionfactions.home.arrived"));
    }

    // Where to stand in a block: on solid ground, with room, and neither in nor on anything that hurts. Null if there is no such
    // place (any more). Vanilla looks for a place next to a bed the same way.
    private static @Nullable Vec3 arrival(ServerLevel level, BlockPos pos) {
        return DismountHelper.findSafeDismountLocation(EntityTypes.PLAYER, level, pos, true);
    }

    private static @Nullable Component locked(ServerPlayer player, Home home) {
        ServerLevel to = level(player, home);
        return to == null ? blocked() : TeleportLock.reason(player, to, Vec3.atBottomCenterOf(home.place().pos()));
    }

    // Null if the dimension is gone.
    private static @Nullable ServerLevel level(ServerPlayer player, Home home) {
        return player.level().getServer().getLevel(home.place().dimension());
    }

    private static Component blocked() {
        return Component.translatable("fusionfactions.home.blocked").withStyle(ChatFormatting.RED);
    }

    // Without a name it is the only home, or the one that was set without a name.
    private static String pick(SortedMap<String, Home> homes, @Nullable String name) {
        return name != null ? name.toLowerCase(Locale.ROOT) : homes.size() == 1 ? homes.firstKey() : DEFAULT_NAME;
    }

    private static Component unknown(SortedMap<String, Home> homes, String name) {
        return homes.isEmpty() ? Teams.error("no_home") : Teams.error("unknown_home", name, String.join(", ", homes.keySet()));
    }

    private TeamHomes() {
    }
}
