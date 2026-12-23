package com.cornspies.fusionfactions.missile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.cornspies.fusionfactions.FusionFactions;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

// Battle reports for players who weren't online (D94), saved to data/fusionfactions/battle_reports.dat until they join again.
public class BattleData extends SavedData {
    // When it ended, in milliseconds since 1970.
    public record Report(long time, Component text) {
        static final Codec<Report> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.LONG.fieldOf("time").forGetter(Report::time),
                ComponentSerialization.CODEC.fieldOf("text").forGetter(Report::text))
                .apply(instance, Report::new));
    }

    // Per player; older ones make room.
    private static final int MAX_WAITING = 5;
    private static final long KEEP_MILLIS = 14L * 24 * 60 * 60 * 1000;

    private static final Codec<BattleData> CODEC = Codec.unboundedMap(Codec.STRING, Report.CODEC.listOf()).fieldOf("waiting").codec()
            .xmap(BattleData::new, data -> Map.copyOf(data.waiting));

    public static final SavedDataType<BattleData> TYPE = new SavedDataType<>(FusionFactions.id("battle_reports"), () -> new BattleData(Map.of()), CODEC);

    // By the player's name, which is how teams list their members.
    private final Map<String, List<Report>> waiting;
    // Not saved: the battles going on. When the server stops, they are over.
    final List<Battle> battles = new ArrayList<>();

    private BattleData(Map<String, List<Report>> waiting) {
        this.waiting = new HashMap<>(waiting);
    }

    public static BattleData get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    void keep(String player, Report report) {
        // Of players who never come back too.
        this.waiting.values().removeIf(reports -> reports.getLast().time() < report.time() - KEEP_MILLIS);
        List<Report> reports = new ArrayList<>(this.waiting.getOrDefault(player, List.of()));
        reports.add(report);
        this.waiting.put(player, List.copyOf(reports.subList(Math.max(0, reports.size() - MAX_WAITING), reports.size())));
        this.setDirty();
    }

    // The reports that wait for a player, oldest first. They don't wait any longer.
    List<Report> take(String player) {
        List<Report> reports = this.waiting.remove(player);
        if (reports == null) {
            return List.of();
        }
        this.setDirty();
        return reports;
    }
}
