package com.cornspies.fusionfactions.home;

import java.util.Locale;
import java.util.SortedMap;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.config.WarpConfig;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

// The server's warps (D119, DESIGN.md §6c.6): places that moderators set and every player can go to, such as a hub or a marketplace.
// As in Homes, every action returns why it isn't possible, or null.
public final class Warps implements Places {
    private final ServerPlayer player;
    private final WarpData data;

    public Warps(ServerPlayer player) {
        this.player = player;
        this.data = WarpData.get(player.level().getServer());
    }

    public static SortedMap<String, Home> all(MinecraftServer server) {
        return WarpData.get(server).warps();
    }

    @Override
    public SortedMap<String, Home> all() {
        return this.data.warps();
    }

    // Where the player stands becomes a warp. An old one of that name moves.
    public @Nullable Component set(String name) {
        String which = name.toLowerCase(Locale.ROOT);
        if (!Home.isName(which)) {
            return error("bad_name", Home.MAX_NAME_LENGTH);
        }
        Home place = Home.at(this.player);
        if (place == null) {
            return error("bad_place");
        }
        this.data.set(which, place);
        return null;
    }

    public static @Nullable Component remove(MinecraftServer server, String name) {
        String which = name.toLowerCase(Locale.ROOT);
        if (!all(server).containsKey(which)) {
            return unknown(server, which);
        }
        WarpData.get(server).set(which, null);
        return null;
    }

    // Takes the player there once they have stood still for a moment.
    public @Nullable Component go(String name) {
        String which = name.toLowerCase(Locale.ROOT);
        Home place = this.all().get(which);
        if (place == null) {
            return unknown(this.player.level().getServer(), which);
        }
        return HomeTrip.begin(this.player, this, which, place, WarpConfig.warmupTicks(), this.data.lastTrips.get(this.player.getUUID()), WarpConfig.cooldownTicks());
    }

    @Override
    public void arrived() {
        this.data.lastTrips.put(this.player.getUUID(), HomeTrip.now(this.player));
    }

    @Override
    public Component blocked() {
        return error("blocked");
    }

    @Override
    public String tripTexts() {
        return "fusionfactions.warp.";
    }

    private static Component unknown(MinecraftServer server, String name) {
        return all(server).isEmpty() ? error("none") : error("unknown", name, String.join(", ", all(server).keySet()));
    }

    private static Component error(String key, Object... arguments) {
        return Component.translatable("commands.fusionfactions.warp.error." + key, arguments);
    }
}
