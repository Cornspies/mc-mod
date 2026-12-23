package com.cornspies.fusionfactions.missile;

import java.util.LinkedHashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

// The missile silo multiblock (DESIGN.md §6.8): a 3x3 shaft, 4 blocks deep. From the top: a ring of casing with
// the hatch in the middle, two rings of casing around an empty shaft, and a full floor of casing. The
// controller takes the place of one casing in any of the three rings.
public final class SiloStructure {
    // The sides before the corners: where the controller could be in several places, it is taken to be in a side.
    private static final int[][] RING = { { 0, -1 }, { -1, 0 }, { 1, 0 }, { 0, 1 }, { -1, -1 }, { 1, -1 }, { -1, 1 }, { 1, 1 } };
    // Layers below the hatch.
    public static final int DEPTH = 3;
    // Where a casing or the controller sits in a formed silo, for its connected look: 0 while the silo isn't
    // complete, otherwise 1 + layer * 9 + (dx + 1) * 3 + (dz + 1), with the layer counted down from the hatch
    // and dx, dz the offset from the shaft (tools/silo_textures.py makes a model for each).
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 36);
    // Whether the hatch belongs to a complete silo.
    public static final BooleanProperty FORMED = BooleanProperty.create("formed");
    // Blast resistance of the blocks of a complete silo (D79): as much as obsidian, so only breaching missiles get
    // through. Loose casing is no tougher than stone.
    public static final float FORMED_RESISTANCE = 1200.0F;

    // The best match for a controller: the hatch position if the silo is complete, and how many blocks are
    // missing or wrong otherwise (for the closest arrangement).
    public record Match(@Nullable BlockPos hatch, int missing) {
    }

    // What a position of an unfinished silo still needs: a casing, the hatch, or that its block goes.
    public enum Need {
        CASING,
        HATCH,
        AIR
    }

    public static Match find(BlockGetter level, BlockPos controller) {
        BlockPos hatch = closest(level, controller);
        int missing = needs(level, hatch, controller).size();
        return new Match(missing == 0 ? hatch : null, missing);
    }

    // Everything that is missing or wrong in the silo around a controller, in its closest arrangement (client.SiloGuide).
    public static Map<BlockPos, Need> needs(BlockGetter level, BlockPos controller) {
        return needs(level, closest(level, controller), controller);
    }

    // The hatch position of the arrangement around a controller that misses the fewest blocks. Where several do, the one
    // that reaches furthest down: with the controller in the top ring. (Earth still in the shaft doesn't count, or a silo
    // that is being dug would always seem to stick out of the ground.)
    private static BlockPos closest(BlockGetter level, BlockPos controller) {
        BlockPos best = controller;
        int fewest = Integer.MAX_VALUE;
        for (int layer = 0; layer < DEPTH; layer++) {
            for (int[] offset : RING) {
                BlockPos hatch = controller.offset(-offset[0], layer, -offset[1]);
                int missing = 0;
                for (Need need : needs(level, hatch, controller).values()) {
                    missing += need == Need.AIR ? 0 : 1;
                }
                if (missing < fewest) {
                    fewest = missing;
                    best = hatch;
                }
            }
        }
        return best;
    }

    private static Map<BlockPos, Need> needs(BlockGetter level, BlockPos hatch, BlockPos controller) {
        Map<BlockPos, Need> needs = new LinkedHashMap<>();
        if (!level.getBlockState(hatch).is(ModBlocks.SILO_HATCH.get())) {
            needs.put(hatch, Need.HATCH);
        }
        for (int layer = 0; layer <= DEPTH; layer++) {
            BlockPos center = hatch.below(layer);
            for (int[] offset : RING) {
                BlockPos pos = center.offset(offset[0], 0, offset[1]);
                if (!pos.equals(controller) && !isCasing(level.getBlockState(pos))) {
                    needs.put(pos, Need.CASING);
                }
            }
            if (layer == DEPTH) {
                if (!isCasing(level.getBlockState(center))) {
                    needs.put(center, Need.CASING);
                }
            } else if (layer > 0 && !level.getBlockState(center).isAir()) {
                needs.put(center, Need.AIR);
            }
        }
        return needs;
    }

    // Whether a controller at pos can belong to a silo with its hatch there: in one of the rings around the shaft.
    static boolean isInRing(BlockPos hatch, BlockPos pos) {
        int dx = Math.abs(pos.getX() - hatch.getX());
        int dz = Math.abs(pos.getZ() - hatch.getZ());
        int layer = hatch.getY() - pos.getY();
        return Math.max(dx, dz) == 1 && layer >= 0 && layer < DEPTH;
    }

    private static boolean isCasing(BlockState state) {
        return state.is(ModBlocks.SILO_CASING.get());
    }

    public static int part(BlockPos hatch, BlockPos pos) {
        int layer = hatch.getY() - pos.getY();
        return 1 + layer * 9 + (pos.getX() - hatch.getX() + 1) * 3 + (pos.getZ() - hatch.getZ() + 1);
    }

    // The hatch of the silo that the block at pos is the given part of.
    private static BlockPos hatch(BlockPos pos, int part) {
        int index = part - 1;
        return pos.offset(1 - index % 9 / 3, index / 9, 1 - index % 3);
    }

    // The controller of the complete silo with its hatch at the given position, or null.
    static @Nullable SiloControllerBlockEntity controller(BlockGetter level, BlockPos hatch) {
        for (int layer = 0; layer < DEPTH; layer++) {
            for (int[] offset : RING) {
                if (level.getBlockEntity(hatch.offset(offset[0], -layer, offset[1])) instanceof SiloControllerBlockEntity controller
                        && hatch.equals(controller.formedHatch())) {
                    return controller;
                }
            }
        }
        return null;
    }

    // Right click on any block of a complete silo opens its menu (D79).
    static InteractionResult openMenu(Level level, BlockPos hatch, Player player) {
        if (!level.isClientSide()) {
            SiloControllerBlockEntity controller = controller(level, hatch);
            if (controller == null) {
                return InteractionResult.PASS;
            }
            player.openMenu(controller);
        }
        return InteractionResult.SUCCESS;
    }

    // For a casing in the given state: opens its silo's menu if the silo is complete.
    static InteractionResult openMenu(BlockState casing, Level level, BlockPos pos, Player player) {
        int part = casing.getValue(PART);
        return part == 0 ? InteractionResult.PASS : openMenu(level, hatch(pos, part), player);
    }

    // Every position of the silo with its hatch at the given position, from the hatch layer down.
    public static Iterable<BlockPos> layer(BlockPos hatch, int layer) {
        BlockPos center = hatch.below(layer);
        return BlockPos.betweenClosed(center.offset(-1, 0, -1), center.offset(1, 0, 1));
    }

    // Gives the silo blocks of one layer their formed (or plain) look. Only changes the block state, so
    // neighbours aren't updated.
    public static void setFormed(Level level, BlockPos hatch, int layer, boolean formed) {
        for (BlockPos pos : layer(hatch, layer)) {
            BlockState state = level.getBlockState(pos);
            BlockState changed = state;
            if (state.hasProperty(PART) && (state.is(ModBlocks.SILO_CASING.get()) || state.is(ModBlocks.SILO_CONTROLLER.get()))) {
                changed = state.setValue(PART, formed ? part(hatch, pos) : 0);
            } else if (state.is(ModBlocks.SILO_HATCH.get())) {
                changed = state.setValue(FORMED, formed);
                if (!formed) {
                    changed = changed.setValue(SiloHatchBlock.OPEN, false);
                }
            }
            if (changed != state) {
                level.setBlock(pos.immutable(), changed, Block.UPDATE_CLIENTS);
            }
        }
    }

    // Whether every casing and controller of a complete silo has its formed look, and so its blast resistance.
    static boolean isFormed(Level level, BlockPos hatch) {
        for (int layer = 0; layer <= DEPTH; layer++) {
            for (BlockPos pos : layer(hatch, layer)) {
                BlockState state = level.getBlockState(pos);
                if (state.hasProperty(PART) && state.getValue(PART) == 0) {
                    return false;
                }
            }
        }
        return true;
    }

    private SiloStructure() {
    }
}
