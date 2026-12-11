package com.cornspies.fusionfactions.client;

import java.util.HashMap;
import java.util.Map;

import com.cornspies.fusionfactions.missile.SiloControllerBlockEntity;
import com.cornspies.fusionfactions.missile.SiloStructure;
import com.cornspies.fusionfactions.registry.ModItems;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// Shows how to build a missile silo (D79): while the player holds a silo block, every silo controller near them whose
// silo isn't complete shows what goes where, also through the ground: casing in blue, the hatch in yellow, and in red
// what has to go from inside the shaft.
public final class SiloGuide {
    private static final double RANGE = 16.0;
    private static final int REFRESH_TICKS = 5;

    private static final GizmoStyle CASING = style(0x46D2FA);
    private static final GizmoStyle HATCH = style(0xF0B428);
    private static final GizmoStyle AIR = style(0xF03C32);

    private static Map<BlockPos, SiloStructure.Need> needs = Map.of();
    private static int refresh;

    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null || !holdsSiloBlock(player)) {
            needs = Map.of();
            refresh = 0;
            return;
        }
        if (refresh-- <= 0) {
            refresh = REFRESH_TICKS;
            needs = find(minecraft.level, player);
        }
        needs.forEach((pos, need) -> Gizmos.cuboid(pos, -0.06F, switch (need) {
            case CASING -> CASING;
            case HATCH -> HATCH;
            case AIR -> AIR;
        }).setAlwaysOnTop());
    }

    private static boolean holdsSiloBlock(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.is(ModItems.SILO_CASING.get()) || stack.is(ModItems.SILO_HATCH.get()) || stack.is(ModItems.SILO_CONTROLLER.get())) {
                return true;
            }
        }
        return false;
    }

    private static Map<BlockPos, SiloStructure.Need> find(Level level, Player player) {
        Map<BlockPos, SiloStructure.Need> result = new HashMap<>();
        ChunkPos.rangeClosed(player.chunkPosition(), 1).forEach(chunk -> {
            for (BlockEntity block : level.getChunk(chunk.x(), chunk.z()).getBlockEntities().values()) {
                if (block instanceof SiloControllerBlockEntity && block.getBlockState().getValue(SiloStructure.PART) == 0
                        && block.getBlockPos().closerToCenterThan(player.position(), RANGE)) {
                    result.putAll(SiloStructure.needs(level, block.getBlockPos()));
                }
            }
        });
        return result;
    }

    private static GizmoStyle style(int color) {
        return GizmoStyle.strokeAndFill(0xFF000000 | color, 2.0F, 0x28000000 | color);
    }

    private SiloGuide() {
    }
}
