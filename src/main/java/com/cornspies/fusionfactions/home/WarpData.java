package com.cornspies.fusionfactions.home;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;
import com.mojang.serialization.Codec;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

// The server's warps (D119), saved to data/fusionfactions/warps.dat.
final class WarpData extends SavedData {
    private static final Codec<WarpData> CODEC = Home.MAP_CODEC.fieldOf("warps").xmap(WarpData::new, data -> data.warps).codec();

    static final SavedDataType<WarpData> TYPE = new SavedDataType<>(FusionFactions.id("warps"), () -> new WarpData(Collections.emptySortedMap()), CODEC);

    private final SortedMap<String, Home> warps;
    // Not saved: the game time at which players last went to one.
    final Map<UUID, Long> lastTrips = new HashMap<>();

    private WarpData(SortedMap<String, Home> warps) {
        this.warps = new TreeMap<>(warps);
    }

    static WarpData get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    SortedMap<String, Home> warps() {
        return Collections.unmodifiableSortedMap(this.warps);
    }

    // Null: there is no warp of that name any more.
    void set(String name, @Nullable Home place) {
        if (place == null) {
            this.warps.remove(name);
        } else {
            this.warps.put(name, place);
        }
        this.setDirty();
    }
}
