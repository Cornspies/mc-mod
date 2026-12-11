package com.cornspies.fusionfactions.missile;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.cornspies.fusionfactions.FusionFactions;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

// Where the radars and interceptors are, saved to data/fusionfactions/air_defense.dat. A missile on its way wakes the
// ones it concerns (D78, MissileManager.wakeDefenses), so they work even if nobody is near enough to keep them loaded.
// They add themselves when they are placed or loaded, and leave when they are broken.
public class AirDefenseData extends SavedData {
    private static final Codec<AirDefenseData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            GlobalPos.CODEC.listOf().fieldOf("radars").forGetter(data -> List.copyOf(data.radars)),
            GlobalPos.CODEC.listOf().fieldOf("interceptors").forGetter(data -> List.copyOf(data.interceptors)))
            .apply(instance, AirDefenseData::new));

    public static final SavedDataType<AirDefenseData> TYPE = new SavedDataType<>(FusionFactions.id("air_defense"), AirDefenseData::new, CODEC);

    private final Set<GlobalPos> radars;
    private final Set<GlobalPos> interceptors;

    private AirDefenseData() {
        this(List.of(), List.of());
    }

    private AirDefenseData(List<GlobalPos> radars, List<GlobalPos> interceptors) {
        this.radars = new LinkedHashSet<>(radars);
        this.interceptors = new LinkedHashSet<>(interceptors);
    }

    public static AirDefenseData get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    static void add(BlockEntity block) {
        if (block.getLevel() instanceof ServerLevel level) {
            AirDefenseData data = get(level.getServer());
            if (data.all(block).add(GlobalPos.of(level.dimension(), block.getBlockPos().immutable()))) {
                data.setDirty();
            }
        }
    }

    static void remove(BlockEntity block) {
        if (block.getLevel() instanceof ServerLevel level) {
            AirDefenseData data = get(level.getServer());
            if (data.all(block).remove(GlobalPos.of(level.dimension(), block.getBlockPos()))) {
                data.setDirty();
            }
        }
    }

    public List<BlockPos> radars(ServerLevel level) {
        return this.in(level, this.radars, RadarBlockEntity.class);
    }

    public List<BlockPos> interceptors(ServerLevel level) {
        return this.in(level, this.interceptors, InterceptorBlockEntity.class);
    }

    private Set<GlobalPos> all(BlockEntity block) {
        return block instanceof RadarBlockEntity ? this.radars : this.interceptors;
    }

    // The positions in a dimension. Forgets those whose block turns out to be gone (removed by something that didn't
    // tell the block entity), which only shows where the chunk is loaded.
    private List<BlockPos> in(ServerLevel level, Set<GlobalPos> positions, Class<? extends BlockEntity> type) {
        ResourceKey<Level> dimension = level.dimension();
        List<BlockPos> result = new ArrayList<>();
        List<GlobalPos> gone = new ArrayList<>();
        for (GlobalPos position : positions) {
            if (!position.dimension().equals(dimension)) {
                continue;
            }
            if (level.isLoaded(position.pos()) && !type.isInstance(level.getBlockEntity(position.pos()))) {
                gone.add(position);
            } else {
                result.add(position.pos());
            }
        }
        if (!gone.isEmpty()) {
            gone.forEach(positions::remove);
            this.setDirty();
        }
        return result;
    }
}
