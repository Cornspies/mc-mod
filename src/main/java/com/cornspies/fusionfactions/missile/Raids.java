package com.cornspies.fusionfactions.missile;

import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

import com.cornspies.fusionfactions.config.MissileConfig;
import com.cornspies.fusionfactions.util.Durations;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// Whether missiles can be launched now (D46): by the raid windows in the config, unless a moderator has opened or stopped raids
// by hand (D96). Tells everyone when that changes, and ten minutes before (D95).
public final class Raids {
    // The time until raids open (if they are closed) or close (if they are open); empty if they stay like that. byHand: a
    // moderator has set it.
    public record State(boolean open, Optional<Duration> change, boolean byHand) {
        public long changeMinutes() {
            return this.change.map(time -> (time.toSeconds() + 59) / 60).orElse(0L);
        }
    }

    private static final int CHECK_INTERVAL_TICKS = 20;
    private static final Duration SOON = Duration.ofMinutes(10);

    public static State state(MinecraftServer server) {
        return state(RaidData.get(server), RaidWindows.configured(), RaidWindows.now());
    }

    // For tests too.
    public static State state(RaidData data, List<RaidWindows.Window> windows, ZonedDateTime now) {
        RaidData.Mode mode = data.mode(now.toInstant().toEpochMilli());
        if (mode == RaidData.Mode.AUTO) {
            return scheduled(windows, now);
        }
        boolean open = mode == RaidData.Mode.OPEN;
        if (data.until() == 0) {
            return new State(open, Optional.empty(), true);
        }
        // Then the windows count again, which may well say the same.
        ZonedDateTime end = Instant.ofEpochMilli(data.until()).atZone(now.getZone());
        State after = scheduled(windows, end);
        Optional<Duration> change = after.open() == open ? after.change().map(Duration.between(now, end)::plus) : Optional.of(Duration.between(now, end));
        return new State(open, change, true);
    }

    private static State scheduled(List<RaidWindows.Window> windows, ZonedDateTime now) {
        if (RaidWindows.isOpen(windows, now)) {
            return new State(true, RaidWindows.untilClose(windows, now), false);
        }
        // Zero: none ever opens.
        return new State(false, RaidWindows.untilOpen(windows, now).filter(Duration::isPositive), false);
    }

    // Why nothing can be launched now, or READY.
    static LaunchStatus launchStatus(MinecraftServer server) {
        State state = state(server);
        if (state.open()) {
            return LaunchStatus.READY;
        }
        return new LaunchStatus(state.byHand() && state.change().isEmpty() ? LaunchStatus.Check.RAIDS_STOPPED : LaunchStatus.Check.RAID_WINDOW_CLOSED,
                (int) state.changeMinutes());
    }

    // Opens or stops raids, for some minutes or (0) until somebody changes it; AUTO goes back to the raid windows.
    public static void set(MinecraftServer server, RaidData.Mode mode, int minutes) {
        set(RaidData.get(server), mode, minutes, RaidWindows.now());
    }

    public static void set(RaidData data, RaidData.Mode mode, int minutes, ZonedDateTime now) {
        data.set(mode, mode == RaidData.Mode.AUTO || minutes == 0 ? 0 : now.plusMinutes(minutes).toInstant().toEpochMilli());
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % CHECK_INTERVAL_TICKS == 0) {
            announce(server, RaidData.get(server), state(server));
        }
    }

    private static void announce(MinecraftServer server, RaidData data, State state) {
        boolean soon = state.change().isPresent() && state.change().get().compareTo(SOON) <= 0;
        boolean changed = data.toldOpen != null && data.toldOpen != state.open();
        // After a start, nobody has to be told how things are.
        boolean first = data.toldOpen == null;
        data.toldOpen = state.open();
        if (changed && MissileConfig.announceRaids()) {
            broadcast(server, describe(state).copy().withStyle(state.open() ? ChatFormatting.RED : ChatFormatting.GREEN),
                    state.open() ? SoundEvents.RAID_HORN : SoundEvents.NOTE_BLOCK_BELL);
        } else if (soon && !data.toldSoon && !first && MissileConfig.announceRaids()) {
            broadcast(server, Component.translatable("fusionfactions.raid.soon." + (state.open() ? "close" : "open"), Durations.ofMinutes(state.changeMinutes()))
                    .withStyle(ChatFormatting.YELLOW), SoundEvents.NOTE_BLOCK_BELL);
        }
        // The announcement of a change says itself how long it lasts.
        data.toldSoon = soon;
    }

    // E.g. "Raids are open for another 2h 5m."
    public static Component describe(State state) {
        String key = "fusionfactions.raid." + (state.open() ? "open" : "closed");
        return state.change().isEmpty() ? Component.translatable(key) : Component.translatable(key + ".until", Durations.ofMinutes(state.changeMinutes()));
    }

    private static void broadcast(MinecraftServer server, Component message, Holder<SoundEvent> sound) {
        Component prefix = Component.translatable("fusionfactions.raid.prefix").withStyle(ChatFormatting.GOLD);
        server.getPlayerList().broadcastSystemMessage(Component.empty().append(prefix).append(" ").append(message), false);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.connection.send(new ClientboundSoundPacket(sound, SoundSource.UI, player.getX(), player.getY(), player.getZ(),
                    1.0F, 1.0F, player.getRandom().nextLong()));
        }
    }

    private Raids() {
    }
}
