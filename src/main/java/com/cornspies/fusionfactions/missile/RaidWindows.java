package com.cornspies.fusionfactions.missile;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.MissileConfig;
import com.cornspies.fusionfactions.config.ServerConfig;

import net.neoforged.fml.event.config.ModConfigEvent;

// Raid windows (D46): the times at which missiles can be launched, from the config. Each entry is
// "<days> <HH:MM>-<HH:MM>", e.g. "SAT 18:00-23:00", "MON-FRI 20:00-22:00", "SAT,SUN 14:00-02:00",
// "DAILY 20:00-22:00". Days: MON … SUN, ranges like MON-FRI, lists with commas, DAILY, WEEKDAYS,
// WEEKEND. An end before the start runs past midnight; equal start and end is the whole day; 24:00 is midnight.
// No entries means missiles can always be launched.
public final class RaidWindows {
    public record Window(Set<DayOfWeek> days, LocalTime start, LocalTime end) {
        boolean contains(ZonedDateTime time) {
            LocalTime clock = time.toLocalTime();
            DayOfWeek day = time.getDayOfWeek();
            if (!this.end.isAfter(this.start)) {
                // Runs past midnight (or all day): open from the start on its days until the end on the next day.
                return (this.days.contains(day) && !clock.isBefore(this.start))
                        || (this.days.contains(day.minus(1)) && clock.isBefore(this.end));
            }
            return this.days.contains(day) && !clock.isBefore(this.start) && clock.isBefore(this.end);
        }

        // When the window that contains this time ends. Always later, also on the night the clocks are changed.
        private ZonedDateTime endAfter(ZonedDateTime time) {
            LocalTime clock = time.toLocalTime();
            boolean nextDay = !this.end.isAfter(this.start) && this.days.contains(time.getDayOfWeek()) && !clock.isBefore(this.start);
            ZonedDateTime end = time.truncatedTo(ChronoUnit.DAYS).plusDays(nextDay ? 1 : 0).with(this.end);
            return end.isAfter(time) ? end : time.plusMinutes(1);
        }
    }

    // The windows repeat every week: open for longer than that is open for good.
    private static final int MAX_OPEN_DAYS = 8;
    private static final Window NEVER = new Window(Set.of(), LocalTime.MIDNIGHT, LocalTime.MIDNIGHT);
    // Entries the log has already complained about.
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private static final Pattern TIME = Pattern.compile("(\\d{1,2}):(\\d{2})");

    // Parses one config entry, or returns null if it's not valid.
    public static @Nullable Window parse(String entry) {
        // Spaces around "-" and "," don't matter.
        String[] parts = entry.trim().toUpperCase(Locale.ROOT).replaceAll("\\s*([-,])\\s*", "$1").split("\\s+");
        if (parts.length != 2) {
            return null;
        }
        Set<DayOfWeek> days = parseDays(parts[0]);
        String[] times = parts[1].split("-");
        if (days == null || times.length != 2) {
            return null;
        }
        LocalTime start = parseTime(times[0]);
        LocalTime end = times[1].equals("24:00") ? LocalTime.MIDNIGHT : parseTime(times[1]);
        return start == null || end == null ? null : new Window(days, start, end);
    }

    private static @Nullable LocalTime parseTime(String text) {
        Matcher matcher = TIME.matcher(text);
        if (!matcher.matches()) {
            return null;
        }
        int hour = Integer.parseInt(matcher.group(1));
        int minute = Integer.parseInt(matcher.group(2));
        return hour < 24 && minute < 60 ? LocalTime.of(hour, minute) : null;
    }

    private static @Nullable Set<DayOfWeek> parseDays(String text) {
        switch (text) {
            case "DAILY":
                return EnumSet.allOf(DayOfWeek.class);
            case "WEEKDAYS":
                return EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY);
            case "WEEKEND":
            case "WEEKENDS":
                return EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);
            default:
                break;
        }
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        for (String part : text.split(",")) {
            String[] range = part.split("-");
            // Nothing but a "-".
            if (range.length == 0) {
                return null;
            }
            DayOfWeek first = day(range[0]);
            DayOfWeek last = range.length == 2 ? day(range[1]) : first;
            if (range.length > 2 || first == null || last == null) {
                return null;
            }
            // Ranges may wrap around the week, e.g. FRI-MON.
            for (DayOfWeek day = first; ; day = day.plus(1)) {
                days.add(day);
                if (day == last) {
                    break;
                }
            }
        }
        return days.isEmpty() ? null : days;
    }

    private static @Nullable DayOfWeek day(String text) {
        for (DayOfWeek day : DayOfWeek.values()) {
            if (day.name().startsWith(text) && text.length() >= 3) {
                return day;
            }
        }
        return null;
    }

    public static List<Window> configured() {
        List<Window> windows = new ArrayList<>();
        for (String entry : MissileConfig.raidWindows()) {
            windows.add(parseOrNever(entry));
        }
        return windows;
    }

    // An entry with a mistake must not count as "no entry", which would allow raids at any time.
    public static Window parseOrNever(String entry) {
        Window window = parse(entry);
        if (window == null && REPORTED.add(entry)) {
            FusionFactions.LOGGER.error("raidWindows: \"{}\" is not a valid entry, so it never opens. It should look like \"SAT 18:00-23:00\".", entry);
        }
        return window == null ? NEVER : window;
    }

    // Tell the admin about mistakes in the raid windows as soon as the config is read, not when the first raid fails.
    public static void onConfigLoad(ModConfigEvent.Loading event) {
        check(event);
    }

    public static void onConfigReload(ModConfigEvent.Reloading event) {
        check(event);
    }

    private static void check(ModConfigEvent event) {
        if (event.getConfig().getSpec() == ServerConfig.SPEC) {
            configured();
            MissileConfig.raidTimeZone();
        }
    }

    public static ZonedDateTime now() {
        return ZonedDateTime.now(MissileConfig.raidTimeZone());
    }

    public static boolean isOpen(List<Window> windows, ZonedDateTime time) {
        return windows.isEmpty() || windows.stream().anyMatch(window -> window.contains(time));
    }

    // Time until the next window opens, or empty if one is open now. Zero if none ever opens.
    public static Optional<Duration> untilOpen(List<Window> windows, ZonedDateTime time) {
        if (isOpen(windows, time)) {
            return Optional.empty();
        }
        ZonedDateTime next = null;
        for (Window window : windows) {
            for (int days = 0; days <= 7; days++) {
                ZonedDateTime start = time.truncatedTo(ChronoUnit.DAYS).plusDays(days).with(window.start());
                if (window.days().contains(start.getDayOfWeek()) && start.isAfter(time) && (next == null || start.isBefore(next))) {
                    next = start;
                }
            }
        }
        return Optional.of(next == null ? Duration.ZERO : Duration.between(time, next));
    }

    // Time until no window is open any more, or empty if that never happens. Windows that follow each other, or overlap, count as
    // one.
    public static Optional<Duration> untilClose(List<Window> windows, ZonedDateTime time) {
        if (windows.isEmpty()) {
            return Optional.empty();
        }
        ZonedDateTime end = time;
        while (isOpen(windows, end)) {
            ZonedDateTime from = end;
            end = windows.stream().filter(window -> window.contains(from)).map(window -> window.endAfter(from)).max(ZonedDateTime::compareTo).orElseThrow();
            if (end.isAfter(time.plusDays(MAX_OPEN_DAYS))) {
                return Optional.empty();
            }
        }
        return Optional.of(Duration.between(time, end));
    }

    // The configured time zone. Empty, or with a mistake in it: the server's own.
    public static ZoneId parseZone(String name) {
        if (name.isBlank()) {
            return ZoneId.systemDefault();
        }
        try {
            return ZoneId.of(name.trim());
        } catch (DateTimeException e) {
            if (REPORTED.add(name)) {
                FusionFactions.LOGGER.error("raidTimeZone: \"{}\" is not a time zone, using the server's ({}). It should look like \"Europe/Berlin\".", name,
                        ZoneId.systemDefault());
            }
            return ZoneId.systemDefault();
        }
    }

    private RaidWindows() {
    }
}
