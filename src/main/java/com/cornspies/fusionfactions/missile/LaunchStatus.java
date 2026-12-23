package com.cornspies.fusionfactions.missile;

import java.util.Locale;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

// Whether a launcher can fire now, and if not, why (DESIGN.md §6.5 step 2). Computed by the server and sent to
// the launcher screen as two numbers: the check and its value (seconds, minutes, blocks or kFE).
public record LaunchStatus(Check check, int value) {
    public enum Check {
        READY,
        NO_MISSILE,
        NO_TARGET,
        OTHER_DIMENSION,
        TOO_CLOSE,
        TOO_FAR,
        NEEDS_SILO,
        SKY_BLOCKED,
        COOLDOWN,
        RAID_WINDOW_CLOSED,
        NO_POWER,
        SILO_INCOMPLETE,
        DISABLED,
        COUNTDOWN,
        LAUNCHING,
        WRONG_DIMENSION;

        public String translationKey() {
            return "container.fusionfactions.missile_launcher.status." + this.name().toLowerCase(Locale.ROOT);
        }
    }

    public static final LaunchStatus READY = new LaunchStatus(Check.READY, 0);

    public static LaunchStatus of(Check check) {
        return new LaunchStatus(check, 0);
    }

    public boolean isReady() {
        return this.check == Check.READY;
    }

    public Component message() {
        boolean noRaids = this.check == Check.RAID_WINDOW_CLOSED;
        return (noRaids && this.value == 0 ? Component.translatable(this.check.translationKey() + ".never")
                : Component.translatable(this.check.translationKey(), noRaids ? duration(this.value) : this.value))
                .withStyle(this.isReady() ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    private static Component duration(int minutes) {
        int hours = minutes / 60;
        return hours >= 24 ? Component.translatable("fusionfactions.raid_wait.days", hours / 24, hours % 24)
                : hours > 0 ? Component.translatable("fusionfactions.raid_wait.hours", hours, minutes % 60)
                : Component.translatable("fusionfactions.raid_wait.minutes", minutes);
    }

    // Menus sync data slots as shorts.
    public int syncedValue() {
        return Math.clamp(this.value, 0, Short.MAX_VALUE);
    }

    public static LaunchStatus fromSynced(int check, int value) {
        Check[] checks = Check.values();
        return new LaunchStatus(checks[Math.clamp(check, 0, checks.length - 1)], value);
    }
}
