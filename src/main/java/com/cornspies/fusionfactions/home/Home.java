package com.cornspies.fusionfactions.home;

import java.util.SortedMap;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;

// A home (Homes): the block that somebody stood in when they set it, and which way they looked.
public record Home(GlobalPos place, float yRot) {
    private static final Codec<Home> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            GlobalPos.MAP_CODEC.forGetter(Home::place),
            Codec.FLOAT.fieldOf("yaw").forGetter(Home::yRot))
            .apply(instance, Home::new));

    // By name.
    public static final Codec<SortedMap<String, Home>> MAP_CODEC = Codec.unboundedMap(Codec.STRING, CODEC).xmap(TreeMap::new, homes -> homes);

    public Component position() {
        BlockPos pos = this.place.pos();
        return Component.translatable("commands.fusionfactions.drop.position", pos.getX(), pos.getY(), pos.getZ());
    }

    public Component dimension() {
        return CommonHooks.getDimensionDescription(this.place.dimension());
    }

    // Where to stand in a block: on solid ground, with room, and neither in nor on anything that hurts. Null if there is no such
    // place (any more). Vanilla looks for a place next to a bed the same way.
    static @Nullable Vec3 arrival(ServerLevel level, BlockPos pos) {
        return DismountHelper.findSafeDismountLocation(EntityTypes.PLAYER, level, pos, true);
    }
}
