package com.cornspies.fusionfactions.command;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.cornspies.fusionfactions.FusionFactions;
import com.mojang.serialization.Codec;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

// The players an admin has made moderators of this mod (D96), saved to data/fusionfactions/moderators.dat.
public class ModeratorData extends SavedData {
    private static final Codec<ModeratorData> CODEC = NameAndId.CODEC.listOf().fieldOf("moderators").codec()
            .xmap(ModeratorData::new, data -> List.copyOf(data.moderators));

    public static final SavedDataType<ModeratorData> TYPE = new SavedDataType<>(FusionFactions.id("moderators"), ModeratorData::new, CODEC);

    private final List<NameAndId> moderators;

    private ModeratorData() {
        this(List.of());
    }

    private ModeratorData(List<NameAndId> moderators) {
        this.moderators = new ArrayList<>(moderators);
    }

    public static ModeratorData get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    public List<NameAndId> moderators() {
        return List.copyOf(this.moderators);
    }

    public boolean contains(UUID player) {
        return this.moderators.stream().anyMatch(moderator -> moderator.id().equals(player));
    }

    // False if they already were one.
    public boolean add(NameAndId player) {
        if (this.contains(player.id())) {
            return false;
        }
        this.moderators.add(player);
        this.setDirty();
        return true;
    }

    // False if they weren't one.
    public boolean remove(UUID player) {
        boolean removed = this.moderators.removeIf(moderator -> moderator.id().equals(player));
        if (removed) {
            this.setDirty();
        }
        return removed;
    }
}
