package com.cornspies.fusionfactions.team;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;
import com.mojang.serialization.Codec;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.scores.PlayerTeam;

// Who leads which team (D93), saved to data/fusionfactions/teams.dat. The teams and their members are vanilla's. Teams that an
// operator made have no leader unless one is appointed.
public class TeamData extends SavedData {
    private static final Codec<TeamData> CODEC = Codec.unboundedMap(Codec.STRING, NameAndId.CODEC).fieldOf("leaders").codec()
            .xmap(TeamData::new, data -> Map.copyOf(data.leaders));

    public static final SavedDataType<TeamData> TYPE = new SavedDataType<>(FusionFactions.id("teams"), TeamData::new, CODEC);

    // By the team's name.
    private final Map<String, NameAndId> leaders;
    // Not saved: open invitations, by the invited player, then the team's name, with the game time at which they end.
    final Map<UUID, Map<String, Long>> invitations = new HashMap<>();

    private TeamData() {
        this(Map.of());
    }

    private TeamData(Map<String, NameAndId> leaders) {
        this.leaders = new HashMap<>(leaders);
    }

    public static TeamData get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    @Nullable
    NameAndId leader(PlayerTeam team) {
        return this.leaders.get(team.getName());
    }

    // Null: the team has no leader any more, e.g. because it is gone.
    void setLeader(PlayerTeam team, @Nullable NameAndId leader) {
        if (leader == null) {
            this.leaders.remove(team.getName());
        } else {
            this.leaders.put(team.getName(), leader);
        }
        this.setDirty();
    }
}
