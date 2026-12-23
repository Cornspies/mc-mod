package com.cornspies.fusionfactions.home;

import java.util.Collections;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.config.HomeConfig;
import com.cornspies.fusionfactions.registry.ModAttachments;
import com.cornspies.fusionfactions.team.TeamHomes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

// The homes of a player's own (D107). Nobody else can go there or sees where they are.
public final class PlayerHomes extends Homes {
    // Saved with the player: their homes, and the game time of their last trip to one.
    public record Data(SortedMap<String, Home> homes, Optional<Long> lastTrip) {
        public static final Data NONE = new Data(Collections.emptySortedMap(), Optional.empty());
        public static final MapCodec<Data> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Home.MAP_CODEC.fieldOf("homes").forGetter(Data::homes),
                Codec.LONG.optionalFieldOf("last_trip").forGetter(Data::lastTrip))
                .apply(instance, Data::new));
    }

    public PlayerHomes(ServerPlayer player) {
        super(player, HomeConfig.ofPlayers());
    }

    private Data data() {
        return this.player.getData(ModAttachments.HOMES);
    }

    @Override
    public SortedMap<String, Home> all() {
        return Collections.unmodifiableSortedMap(this.data().homes());
    }

    @Override
    protected void put(String name, @Nullable Home home) {
        SortedMap<String, Home> homes = new TreeMap<>(this.all());
        if (home == null) {
            homes.remove(name);
        } else {
            homes.put(name, home);
        }
        this.player.setData(ModAttachments.HOMES, new Data(homes, this.data().lastTrip()));
    }

    @Override
    protected @Nullable Long lastTrip() {
        return this.data().lastTrip().orElse(null);
    }

    @Override
    protected void setLastTrip(long time) {
        this.player.setData(ModAttachments.HOMES, new Data(this.data().homes(), Optional.of(time)));
    }

    @Override
    protected String command() {
        return "/ff ";
    }

    @Override
    protected Component error(String key, Object... arguments) {
        MutableComponent error = Component.translatable("commands.fusionfactions.home.error." + key, arguments);
        // Whoever has none of their own may be looking for their team's.
        return this.all().isEmpty() && !new TeamHomes(this.player).all().isEmpty()
                ? error.append(" ").append(Component.translatable("commands.fusionfactions.home.error.team_hint")) : error;
    }

    @Override
    protected void tellSet(String name, Home home, String command) {
        this.player.sendSystemMessage(Component.translatable("fusionfactions.home.set", home.position(), home.dimension(), command));
    }

    @Override
    protected void tellRemoved(String name) {
        this.player.sendSystemMessage(Component.translatable("fusionfactions.home.removed", name));
    }
}
