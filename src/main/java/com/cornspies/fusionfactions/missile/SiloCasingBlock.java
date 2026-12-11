package com.cornspies.fusionfactions.missile;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

// Silo casing (DESIGN.md §6.8). Plain until its silo is complete; then the controller sets its part, and it
// shows the formed, connected look for its place in the silo, opens the silo's menu and stands up to explosions (D79).
public class SiloCasingBlock extends Block {
    public SiloCasingBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(SiloStructure.PART, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SiloStructure.PART);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        return SiloStructure.openMenu(state, level, pos, player);
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        return state.getValue(SiloStructure.PART) > 0 ? SiloStructure.FORMED_RESISTANCE : super.getExplosionResistance(state, level, pos, explosion);
    }
}
