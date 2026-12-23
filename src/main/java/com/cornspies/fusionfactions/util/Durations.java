package com.cornspies.fusionfactions.util;

import net.minecraft.network.chat.Component;

// Lengths of time for messages.
public final class Durations {
    public static Component ofTicks(long ticks) {
        return ofSeconds(ticks / 20);
    }

    // "2h 5m 10s", "5m 10s" or "10s".
    public static Component ofSeconds(long seconds) {
        long total = Math.max(0, seconds);
        long hours = total / 3600;
        long minutes = total % 3600 / 60;
        if (hours > 0) {
            return Component.translatable("fusionfactions.duration.hours", hours, minutes, total % 60);
        }
        if (minutes > 0) {
            return Component.translatable("fusionfactions.duration.minutes", minutes, total % 60);
        }
        return Component.translatable("fusionfactions.duration.seconds", total);
    }

    // For times that can be days away: "2d 5h", "5h 10m" or "10m".
    public static Component ofMinutes(long minutes) {
        long hours = minutes / 60;
        return hours >= 24 ? Component.translatable("fusionfactions.raid_wait.days", hours / 24, hours % 24)
                : hours > 0 ? Component.translatable("fusionfactions.raid_wait.hours", hours, minutes % 60)
                : Component.translatable("fusionfactions.raid_wait.minutes", minutes);
    }

    private Durations() {
    }
}
