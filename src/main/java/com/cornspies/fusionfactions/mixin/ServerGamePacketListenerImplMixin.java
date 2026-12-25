package com.cornspies.fusionfactions.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.cornspies.fusionfactions.registry.ModBlocks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

// Within the server's spawn protection only operators can use blocks. Shop terminals are there for everyone, and a hub is usually
// right at the spawn (D121). Breaking them stays as it is.
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
    @WrapOperation(method = "handleUseItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/MinecraftServer;isUnderSpawnProtection(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;)Z"))
    private boolean fusionfactions$isUnderSpawnProtection(MinecraftServer server, ServerLevel level, BlockPos pos, Player player, Operation<Boolean> original) {
        return original.call(server, level, pos, player) && !fusionfactions$opensShop(level, pos, player);
    }

    // Asks for the spawn protection again, and for the world's border.
    @WrapOperation(method = "handleUseItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;mayInteract(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean fusionfactions$mayInteract(ServerLevel level, Entity player, BlockPos pos, Operation<Boolean> original) {
        return original.call(level, player, pos)
                || player instanceof Player customer && level.getWorldBorder().isWithinBounds(pos) && fusionfactions$opensShop(level, pos, customer);
    }

    // While sneaking, the click would put a block next to the terminal instead.
    @Unique
    private static boolean fusionfactions$opensShop(ServerLevel level, BlockPos pos, Player player) {
        return level.getBlockState(pos).is(ModBlocks.SHOP_TERMINAL) && !player.isSecondaryUseActive();
    }
}
