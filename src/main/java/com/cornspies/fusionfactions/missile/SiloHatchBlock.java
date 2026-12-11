package com.cornspies.fusionfactions.missile;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.registry.ModBlockEntityTypes;
import com.cornspies.fusionfactions.registry.ModSounds;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

// The top of a missile silo (DESIGN.md §6.8, D79). A complete silo's hatch is a frame over the shaft, closed by two large
// doors (client.SiloRenderer). They open for a launch and close when it's over; while they are open, whoever stands on
// them falls in.
public class SiloHatchBlock extends BaseEntityBlock {
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    // How often open doors look whether the launch is over.
    private static final int CLOSE_CHECK_TICKS = 60;

    public SiloHatchBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(OPEN, false).setValue(SiloStructure.FORMED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OPEN, SiloStructure.FORMED);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SiloHatchBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? createTickerHelper(type, ModBlockEntityTypes.SILO_HATCH.get(), SiloHatchBlockEntity::clientTick) : null;
    }

    static void open(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof SiloHatchBlock && !state.getValue(OPEN)) {
            level.setBlockAndUpdate(pos, state.setValue(OPEN, true));
            level.playSound(null, pos, ModSounds.SILO_DOORS.get(), SoundSource.BLOCKS, 2.0F, 1.0F);
            level.scheduleTick(pos, state.getBlock(), CLOSE_CHECK_TICKS);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(OPEN)) {
            return;
        }
        SiloControllerBlockEntity controller = SiloStructure.controller(level, pos);
        if (controller != null && controller.isLaunching()) {
            level.scheduleTick(pos, this, CLOSE_CHECK_TICKS);
            return;
        }
        level.setBlockAndUpdate(pos, state.setValue(OPEN, false));
        level.playSound(null, pos, ModSounds.SILO_DOORS.get(), SoundSource.BLOCKS, 2.0F, 0.85F);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        return state.getValue(SiloStructure.FORMED) ? SiloStructure.openMenu(level, pos, player) : InteractionResult.PASS;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(OPEN) ? Shapes.empty() : Shapes.block();
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        return state.getValue(SiloStructure.FORMED) ? SiloStructure.FORMED_RESISTANCE : super.getExplosionResistance(state, level, pos, explosion);
    }
}
