package com.cornspies.fusionfactions.missile;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.config.MissileConfig;
import com.cornspies.fusionfactions.util.Durations;
import com.cornspies.fusionfactions.util.PlayerNames;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// Tells both sides what an attack with missiles has done, once it is over (D94, DESIGN.md §6.9): who launched, what was hit,
// what broke, who was hurt. The missiles that one player fires at one place, one soon after the other, are one battle. The
// place belongs to the teams whose radars and interceptors reach it, and to those of the players who were hurt; their members
// who aren't online get the report when they join.
public final class BattleReports {
    // Missiles this close to the first one's target, and this soon after the last, belong to the same battle.
    private static final int SAME_PLACE = 64;
    private static final int PAUSE_TICKS = 15 * 20;

    // A missile came down (hit), or was shot down.
    static void onMissile(ServerLevel level, MissileFlight flight, boolean hit) {
        if (!MissileConfig.battleReports()) {
            return;
        }
        MinecraftServer server = level.getServer();
        List<Battle> battles = BattleData.get(server).battles;
        Battle battle = battles.stream().filter(open -> belongs(open, flight)).findFirst().orElse(null);
        if (battle == null) {
            battle = new Battle(flight);
            battles.add(battle);
        }
        battle.addMissile(flight, hit);
        battle.lastEvent = now(server);
        findDefenders(level, flight.target(), battle.defenders);
    }

    private static boolean belongs(Battle battle, MissileFlight flight) {
        return Objects.equals(battle.shooter, flight.shooter()) && battle.dimension.equals(flight.dimension())
                && MissileFlight.horizontalDistance(battle.place, flight.target()) <= SAME_PLACE;
    }

    // Missiles wake the air defenses around their target (D78), so they are loaded.
    private static void findDefenders(ServerLevel level, BlockPos target, Set<String> defenders) {
        MinecraftServer server = level.getServer();
        AirDefenseData defenses = AirDefenseData.get(server);
        for (BlockPos pos : defenses.radars(level)) {
            if (MissileFlight.horizontalDistance(pos, target) <= MissileConfig.radarRange() && level.isLoaded(pos)
                    && level.getBlockEntity(pos) instanceof RadarBlockEntity radar) {
                defenders.addAll(radar.owner().names(server));
            }
        }
        for (BlockPos pos : defenses.interceptors(level)) {
            if (MissileFlight.horizontalDistance(pos, target) <= MissileConfig.interceptorRange() && level.isLoaded(pos)
                    && level.getBlockEntity(pos) instanceof InterceptorBlockEntity interceptor) {
                defenders.addAll(interceptor.owner().names(server));
            }
        }
    }

    static void onBlockBroken(MinecraftServer server, MissileFlight flight, Block block, boolean notable) {
        Battle battle = find(server, flight.id());
        if (battle != null) {
            battle.addBrokenBlock(block, notable);
        }
    }

    public static void onDamage(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getInflictedDamage() > 0.0F) {
            Battle battle = find(player, event.getSource());
            if (battle != null) {
                battle.addHurt(player.getScoreboardName(), event.getInflictedDamage());
                battle.defenders.addAll(team(player.level().getServer(), player.getScoreboardName()));
            }
        }
    }

    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Battle battle = find(player, event.getSource());
            if (battle != null) {
                battle.addKilled(player.getScoreboardName());
            }
        }
    }

    private static @Nullable Battle find(ServerPlayer player, DamageSource source) {
        return source.getDirectEntity() instanceof MissileEntity missile ? find(player.level().getServer(), missile.flightId()) : null;
    }

    private static @Nullable Battle find(MinecraftServer server, int flight) {
        return BattleData.get(server).battles.stream().filter(battle -> battle.flights.contains(flight)).findFirst().orElse(null);
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        List<Battle> battles = BattleData.get(server).battles;
        if (battles.isEmpty()) {
            return;
        }
        long now = now(server);
        for (Battle battle : List.copyOf(battles)) {
            if (now - battle.lastEvent >= PAUSE_TICKS) {
                battles.remove(battle);
                report(server, battle);
            }
        }
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        List<Battle> battles = BattleData.get(event.getServer()).battles;
        battles.forEach(battle -> report(event.getServer(), battle));
        battles.clear();
    }

    private static void report(MinecraftServer server, Battle battle) {
        Set<String> attackers = Set.of();
        Component shooterName = Component.translatable("fusionfactions.battle.server");
        if (battle.shooter != null) {
            String name = PlayerNames.current(server, battle.shooter.id(), battle.shooter.name());
            attackers = team(server, name);
            shooterName = PlayerTeam.formatNameForTeam(server.getScoreboard().getPlayersTeam(name), Component.literal(name));
        }
        Component text = battle.report(shooterName);
        long time = System.currentTimeMillis();
        for (String name : attackers) {
            ServerPlayer player = server.getPlayerList().getPlayerByName(name);
            if (player != null) {
                player.sendSystemMessage(text);
            }
        }
        for (String name : battle.defenders) {
            if (attackers.contains(name)) {
                continue;
            }
            ServerPlayer player = server.getPlayerList().getPlayerByName(name);
            if (player != null) {
                player.sendSystemMessage(text);
            } else {
                BattleData.get(server).keep(name, new BattleData.Report(time, text));
            }
        }
    }

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            deliver(player);
        }
    }

    public static void deliver(ServerPlayer player) {
        for (BattleData.Report report : BattleData.get(player.level().getServer()).take(player.getScoreboardName())) {
            long minutes = (System.currentTimeMillis() - report.time()) / 60_000;
            player.sendSystemMessage(Component.translatable("fusionfactions.battle.away", Durations.ofMinutes(Math.max(1, minutes))).withStyle(ChatFormatting.GRAY));
            player.sendSystemMessage(report.text());
        }
    }

    // A player's team mates and they themselves, by name.
    static Set<String> team(MinecraftServer server, String name) {
        PlayerTeam team = server.getScoreboard().getPlayersTeam(name);
        return team == null ? Set.of(name) : new LinkedHashSet<>(team.getPlayers());
    }

    private static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    private BattleReports() {
    }
}
