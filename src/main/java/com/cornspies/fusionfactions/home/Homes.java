package com.cornspies.fusionfactions.home;

import java.util.List;
import java.util.Locale;
import java.util.SortedMap;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.config.HomeConfig;
import com.cornspies.fusionfactions.missile.IntruderWatch;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

// The homes that a player can go to (DESIGN.md §6c.5): their team's (D106, team.TeamHomes) or their own (D107, PlayerHomes). There
// is one of each, unless the server's settings allow more; they are told apart by their names. As in Teams, every action returns
// why it isn't possible, or null.
public abstract class Homes implements Places {
    private static final String DEFAULT_NAME = "base";

    protected final ServerPlayer player;
    private final HomeConfig config;

    protected Homes(ServerPlayer player, HomeConfig config) {
        this.player = player;
        this.config = config;
    }

    // By name.
    @Override
    public abstract SortedMap<String, Home> all();

    // Null: there is no home of that name any more.
    protected abstract void put(String name, @Nullable Home home);

    // Why these homes aren't for this player to go to, or to set and remove.
    protected @Nullable Component mayGo() {
        return null;
    }

    protected @Nullable Component mayChange() {
        return null;
    }

    // The game time of the player's last trip there. Null if there was none.
    protected abstract @Nullable Long lastTrip();

    protected abstract void setLastTrip(long time);

    // The commands for these homes start with this.
    protected abstract String command();

    // Why something isn't possible, in the words for these homes.
    protected abstract Component error(String key, Object... arguments);

    protected abstract void tellSet(String name, Home home, String command);

    protected abstract void tellRemoved(String name);

    // Where the player stands becomes a home.
    public final @Nullable Component set(@Nullable String name) {
        int max = this.config.maxHomes();
        if (max == 0) {
            return this.error("homes_off");
        }
        Component refusal = this.mayChange();
        if (refusal != null) {
            return refusal;
        }
        String which = name == null ? DEFAULT_NAME : name.toLowerCase(Locale.ROOT);
        if (!Home.isName(which)) {
            return commonError("bad_name", Home.MAX_NAME_LENGTH);
        }
        List<String> names = List.copyOf(this.all().keySet());
        // If there can only be one, it moves, whatever it was called.
        String old = max == 1 && names.size() == 1 ? names.getFirst() : which;
        if (!names.contains(old) && names.size() >= max) {
            return this.error("home_limit", max, String.join(", ", names));
        }
        Home home = Home.at(this.player);
        if (home == null) {
            return commonError("bad_place");
        }
        // Or raiders who got into a base once could come back whenever they like.
        if (IntruderWatch.isIntruder(this.player)) {
            return commonError("enemy_radar");
        }
        this.put(old, null);
        this.put(which, home);
        this.tellSet(which, home, this.command() + "home" + (this.all().size() > 1 ? " " + which : ""));
        return null;
    }

    public final @Nullable Component remove(@Nullable String name) {
        Component refusal = this.mayChange();
        if (refusal != null) {
            return refusal;
        }
        String which = this.pick(name);
        if (!this.all().containsKey(which)) {
            return this.unknown(which);
        }
        this.put(which, null);
        this.tellRemoved(which);
        return null;
    }

    // Takes the player home once they have stood still for a moment.
    public final @Nullable Component go(@Nullable String name) {
        int max = this.config.maxHomes();
        if (max == 0) {
            return this.error("homes_off");
        }
        Component refusal = this.mayGo();
        if (refusal != null) {
            return refusal;
        }
        // Only if the setting was lowered later. Which of them go is for their owner to choose.
        if (this.all().size() > max) {
            return this.error("too_many_homes", this.all().size(), max);
        }
        String which = this.pick(name);
        Home home = this.all().get(which);
        if (home == null) {
            return this.unknown(which);
        }
        return HomeTrip.begin(this.player, this, which, home, this.config.warmupTicks(), this.lastTrip(), this.config.cooldownTicks());
    }

    @Override
    public final void arrived() {
        this.setLastTrip(HomeTrip.now(this.player));
    }

    @Override
    public final Component blocked() {
        return this.error("home_blocked");
    }

    @Override
    public final String tripTexts() {
        return "fusionfactions.home.";
    }

    // Without a name it is the only home, or the one that was set without a name.
    private String pick(@Nullable String name) {
        return name != null ? name.toLowerCase(Locale.ROOT) : this.all().size() == 1 ? this.all().firstKey() : DEFAULT_NAME;
    }

    private Component unknown(String name) {
        return this.all().isEmpty() ? this.error("no_home") : this.error("unknown_home", name, String.join(", ", this.all().keySet()));
    }

    private static Component commonError(String key, Object... arguments) {
        return Component.translatable("commands.fusionfactions.homes.error." + key, arguments);
    }
}
