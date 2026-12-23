package com.cornspies.fusionfactions.team;

import java.util.Collections;
import java.util.SortedMap;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.config.HomeConfig;
import com.cornspies.fusionfactions.home.Home;
import com.cornspies.fusionfactions.home.Homes;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;

// The homes of a player's team (D106): its leader sets them, all its members go there.
public final class TeamHomes extends Homes {
    public TeamHomes(ServerPlayer player) {
        super(player, HomeConfig.ofTeams());
    }

    private TeamData data() {
        return TeamData.get(this.player.level().getServer());
    }

    @Override
    public SortedMap<String, Home> all() {
        PlayerTeam team = Teams.of(this.player);
        return team == null ? Collections.emptySortedMap() : this.data().homes(team);
    }

    @Override
    protected void put(String name, @Nullable Home home) {
        this.data().setHome(Teams.of(this.player), name, home);
    }

    @Override
    protected @Nullable Component mayGo() {
        return Teams.of(this.player) == null ? this.error("no_team") : null;
    }

    @Override
    protected @Nullable Component mayChange() {
        PlayerTeam team = Teams.of(this.player);
        if (team == null) {
            return this.error("no_team");
        }
        return Teams.isLeader(this.player, team) ? null : this.error("not_leader");
    }

    @Override
    protected @Nullable Long lastTrip() {
        return this.data().lastTripsHome.get(this.player.getUUID());
    }

    @Override
    protected void setLastTrip(long time) {
        this.data().lastTripsHome.put(this.player.getUUID(), time);
    }

    @Override
    protected String command() {
        return "/ff team ";
    }

    @Override
    protected Component error(String key, Object... arguments) {
        return Teams.error(key, arguments);
    }

    @Override
    protected void tellSet(String name, Home home, String command) {
        this.tellTeam(Component.translatable("fusionfactions.team.home_set", this.player.getScoreboardName(), name, home.position(), home.dimension(), command));
    }

    @Override
    protected void tellRemoved(String name) {
        this.tellTeam(Component.translatable("fusionfactions.team.home_removed", this.player.getScoreboardName(), name));
    }

    private void tellTeam(Component message) {
        Teams.tell(this.player.level().getServer(), Teams.of(this.player), message);
    }
}
