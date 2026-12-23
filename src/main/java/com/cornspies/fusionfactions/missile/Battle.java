package com.cornspies.fusionfactions.missile;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

// What a player's missiles have done to a place, one after another (D94): what the report about it says.
final class Battle {
    private static final int SHOWN_BLOCKS = 5;
    private static final int SHOWN_PLAYERS = 8;

    // Null: launched by a command.
    final @Nullable Shooter shooter;
    final ResourceKey<Level> dimension;
    // The first missile's target.
    final BlockPos place;
    final Set<Integer> flights = new HashSet<>();
    // The names of those the place belongs to, as far as we know.
    final Set<String> defenders = new LinkedHashSet<>();
    long lastEvent;
    private final Map<String, Integer> missiles = new LinkedHashMap<>();
    private int hits;
    private int shotDown;
    private int brokenBlocks;
    // Blocks that hold something: chests, machines, our own.
    private final Map<Block, Integer> notableBlocks = new LinkedHashMap<>();
    private final Map<String, Float> hurt = new LinkedHashMap<>();
    private final Set<String> killed = new HashSet<>();

    Battle(MissileFlight flight) {
        this.shooter = flight.shooter();
        this.dimension = flight.dimension();
        this.place = flight.target();
    }

    void addMissile(MissileFlight flight, boolean hit) {
        this.flights.add(flight.id());
        this.missiles.merge("item.fusionfactions." + flight.type().getSerializedName() + "_missile_" + flight.tier(), 1, Integer::sum);
        if (hit) {
            this.hits++;
        } else {
            this.shotDown++;
        }
    }

    void addBrokenBlock(Block block, boolean notable) {
        this.brokenBlocks++;
        if (notable) {
            this.notableBlocks.merge(block, 1, Integer::sum);
        }
    }

    void addHurt(String player, float damage) {
        this.hurt.merge(player, damage, Float::sum);
    }

    void addKilled(String player) {
        this.hurt.putIfAbsent(player, 0.0F);
        this.killed.add(player);
    }

    // shooterName: with the color of their team.
    Component report(Component shooterName) {
        MutableComponent missiles = Component.empty();
        this.missiles.forEach((name, count) -> append(missiles, Component.translatable("fusionfactions.battle.count", count, Component.translatable(name))));
        MutableComponent text = Component.translatable("fusionfactions.battle.prefix").withStyle(ChatFormatting.GOLD).append(" ")
                .append(line("fusionfactions.battle.attack", shooterName, this.place.getX(), this.place.getZ(), missiles))
                .append("\n").append(line("fusionfactions.battle.hits", this.hits, this.shotDown));
        if (this.brokenBlocks > 0) {
            text.append("\n").append(this.notableBlocks.isEmpty() ? line("fusionfactions.battle.blocks", this.brokenBlocks)
                    : line("fusionfactions.battle.blocks.notable", this.brokenBlocks, this.notable()));
        }
        if (!this.hurt.isEmpty()) {
            text.append("\n").append(line("fusionfactions.battle.players", this.players()));
        }
        return text;
    }

    private static Component line(String key, Object... arguments) {
        return Component.translatable(key, arguments).withStyle(ChatFormatting.WHITE);
    }

    private Component notable() {
        MutableComponent list = Component.empty();
        this.notableBlocks.entrySet().stream().sorted(Map.Entry.<Block, Integer>comparingByValue(Comparator.reverseOrder())).limit(SHOWN_BLOCKS)
                .forEach(entry -> append(list, Component.translatable("fusionfactions.battle.count", entry.getValue(), entry.getKey().getName())));
        return list;
    }

    // The dead first, then by damage.
    private Component players() {
        MutableComponent list = Component.empty();
        this.hurt.entrySet().stream()
                .sorted(Comparator.comparing((Map.Entry<String, Float> entry) -> !this.killed.contains(entry.getKey()))
                        .thenComparing(Map.Entry.<String, Float>comparingByValue(Comparator.reverseOrder())))
                .limit(SHOWN_PLAYERS)
                .forEach(entry -> append(list, this.killed.contains(entry.getKey()) ? Component.translatable("fusionfactions.battle.killed", entry.getKey())
                        : Component.translatable("fusionfactions.battle.hurt", entry.getKey(), Math.max(1, Math.round(entry.getValue())))));
        return list;
    }

    private static void append(MutableComponent list, Component entry) {
        if (!list.getSiblings().isEmpty()) {
            list.append(", ");
        }
        list.append(entry);
    }
}
