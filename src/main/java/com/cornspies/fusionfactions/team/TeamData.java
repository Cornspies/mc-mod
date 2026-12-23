package com.cornspies.fusionfactions.team;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.scores.PlayerTeam;

// Who leads which team (D93) and where its homes are (D106), saved to data/fusionfactions/teams.dat. The teams and their members
// are vanilla's. Teams that an operator made have no leader unless one is appointed.
public class TeamData extends SavedData {
    private static final Codec<TeamData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(Codec.STRING, NameAndId.CODEC).fieldOf("leaders").forGetter(data -> data.leaders),
            Codec.unboundedMap(Codec.STRING, Codec.unboundedMap(Codec.STRING, TeamHomes.Home.CODEC)).optionalFieldOf("homes", Map.of())
                    .forGetter(data -> Collections.unmodifiableMap(data.homes)))
            .apply(instance, TeamData::new));

    public static final SavedDataType<TeamData> TYPE = new SavedDataType<>(FusionFactions.id("teams"), TeamData::new, CODEC);

    // By the team's name.
    private final Map<String, NameAndId> leaders;
    // By the team's name, then the home's.
    private final Map<String, SortedMap<String, TeamHomes.Home>> homes = new HashMap<>();
    // Not saved: open invitations, by the invited player, then the team's name, with the game time at which they end.
    final Map<UUID, Map<String, Long>> invitations = new HashMap<>();
    // Not saved: the game time from which players can go home again.
    final Map<UUID, Long> homeCooldowns = new HashMap<>();

    private TeamData() {
        this(Map.of(), Map.of());
    }

    private TeamData(Map<String, NameAndId> leaders, Map<String, Map<String, TeamHomes.Home>> homes) {
        this.leaders = new HashMap<>(leaders);
        homes.forEach((team, places) -> this.homes.put(team, new TreeMap<>(places)));
    }

    public static TeamData get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    @Nullable
    NameAndId leader(PlayerTeam team) {
        return this.leaders.get(team.getName());
    }

    // Null: nobody leads the team any more.
    void setLeader(PlayerTeam team, @Nullable NameAndId leader) {
        if (leader == null) {
            this.leaders.remove(team.getName());
        } else {
            this.leaders.put(team.getName(), leader);
        }
        this.setDirty();
    }

    SortedMap<String, TeamHomes.Home> homes(PlayerTeam team) {
        return Collections.unmodifiableSortedMap(this.homes.getOrDefault(team.getName(), Collections.emptySortedMap()));
    }

    // Null: the team has no home of that name any more.
    void setHome(PlayerTeam team, String name, TeamHomes.@Nullable Home home) {
        SortedMap<String, TeamHomes.Home> places = this.homes.computeIfAbsent(team.getName(), key -> new TreeMap<>());
        if (home == null) {
            places.remove(name);
        } else {
            places.put(name, home);
        }
        this.setDirty();
    }

    // The team is gone (mixin.ServerScoreboardMixin). A later one of the same name has nothing to do with it.
    public void forget(PlayerTeam team) {
        this.leaders.remove(team.getName());
        this.homes.remove(team.getName());
        this.invitations.values().forEach(invitations -> invitations.remove(team.getName()));
        this.setDirty();
    }
}
