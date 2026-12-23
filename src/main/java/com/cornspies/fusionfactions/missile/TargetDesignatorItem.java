package com.cornspies.fusionfactions.missile;

import java.util.Optional;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.config.MissileConfig;
import com.cornspies.fusionfactions.registry.ModDataComponents;
import com.cornspies.fusionfactions.registry.ModSounds;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

// Target designator (D49): right click marks the block you look at, up to designatorRange blocks away, as a
// missile target. Sneak + right click clears it. Put it into a launcher to aim the launcher there.
// The server does the ray cast, so the target is always a block the player really looked at.
public class TargetDesignatorItem extends Item {
    private static final int COOLDOWN_TICKS = 10;

    public TargetDesignatorItem(Item.Properties properties) {
        super(properties);
    }

    public static @Nullable GlobalPos target(ItemStack stack) {
        return stack.get(ModDataComponents.TARGET.get());
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }
        if (player.isSecondaryUseActive()) {
            stack.remove(ModDataComponents.TARGET.get());
            player.sendOverlayMessage(Component.translatable("fusionfactions.designator.cleared"));
            return InteractionResult.SUCCESS;
        }
        // Every use looks far into the world; once every half a second is enough.
        player.getCooldowns().addCooldown(stack, COOLDOWN_TICKS);
        BlockHitResult hit = lookedAt(serverLevel, player);
        if (hit == null) {
            player.sendOverlayMessage(Component.translatable("fusionfactions.designator.no_block", MissileConfig.designatorRange())
                    .withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }
        BlockPos pos = hit.getBlockPos();
        stack.set(ModDataComponents.TARGET.get(), GlobalPos.of(serverLevel.dimension(), pos));
        player.sendOverlayMessage(Component.translatable("fusionfactions.designator.set", pos.getX(), pos.getY(), pos.getZ()));
        serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.DESIGNATOR_MARK.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        return InteractionResult.SUCCESS;
    }

    // The block the player looks at, or null. Looks no further than the loaded land, which is about as far as the player can
    // see: Entity.pick would load or even generate every chunk on the way, and the server would wait for it.
    private static @Nullable BlockHitResult lookedAt(ServerLevel level, Player player) {
        Vec3 from = player.getEyePosition();
        // Not getViewVector, whose yaw is a tick old on the server.
        Vec3 to = from.add(Vec3.directionFromRotation(player.getXRot(), player.getYRot()).scale(MissileConfig.designatorRange()));
        ClipContext context = new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player);
        Optional<BlockHitResult> hit = BlockGetter.traverseBlocks(from, to, context, (c, pos) -> {
            // isLoaded is already true for a chunk that is still on its way.
            if (level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ())) == null) {
                return Optional.empty();
            }
            BlockState state = level.getBlockState(pos);
            BlockHitResult result = level.clipWithInteractionOverride(from, to, pos, c.getBlockShape(state, level, pos), state);
            return result == null ? null : Optional.of(result);
        }, c -> Optional.empty());
        return hit.orElse(null);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        GlobalPos target = target(stack);
        if (target == null) {
            builder.accept(Component.translatable("tooltip.fusionfactions.designator.none").withStyle(ChatFormatting.GRAY));
        } else {
            BlockPos pos = target.pos();
            builder.accept(Component.translatable("tooltip.fusionfactions.designator.target", pos.getX(), pos.getY(), pos.getZ(),
                    target.dimension().identifier().toString()).withStyle(ChatFormatting.GRAY));
        }
        builder.accept(Component.translatable("tooltip.fusionfactions.designator.use", MissileConfig.designatorRange()).withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return target(stack) != null;
    }
}
