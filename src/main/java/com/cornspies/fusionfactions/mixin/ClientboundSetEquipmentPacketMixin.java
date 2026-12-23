package com.cornspies.fusionfactions.mixin;

import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.cornspies.fusionfactions.registry.ModDataComponents;
import com.mojang.datafixers.util.Pair;

import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

// This packet shows a player's items to everyone around, with all their data. A modified client could read from a
// designator in somebody's hand where the next missile will hit, or how many rounds an enemy has left, so those stay
// on the server. The player's own client gets its items with other packets.
@Mixin(ClientboundSetEquipmentPacket.class)
abstract class ClientboundSetEquipmentPacketMixin {
    @ModifyVariable(method = "<init>(ILjava/util/List;)V", at = @At("HEAD"), argsOnly = true)
    private static List<Pair<EquipmentSlot, ItemStack>> fusionfactions$hideSecrets(List<Pair<EquipmentSlot, ItemStack>> slots) {
        List<Pair<EquipmentSlot, ItemStack>> shown = new ArrayList<>(slots.size());
        for (Pair<EquipmentSlot, ItemStack> slot : slots) {
            shown.add(slot.mapSecond(ModDataComponents::withoutSecrets));
        }
        return shown;
    }
}
