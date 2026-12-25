package com.cornspies.fusionfactions.mixin.gregtech;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.cornspies.fusionfactions.compat.gregtech.EnergyShields;
import com.gregtechceu.gtceu.api.item.module.ItemModule;
import com.gregtechceu.gtceu.api.item.module.ModuleContext;
import com.gregtechceu.gtceu.common.CommonEventListener;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

// Where the modules of GregTech's armor change the damage its wearer takes (EnergyShields).
@Mixin(CommonEventListener.class)
abstract class CommonEventListenerMixin {
    @Redirect(method = "onLivingHurt", at = @At(value = "INVOKE", target = "Lcom/gregtechceu/gtceu/api/item/module/ItemModule;changeDamage(Lcom/gregtechceu/gtceu/api/item/module/ModuleContext;Lnet/minecraft/world/entity/LivingEntity;FLnet/minecraft/world/damagesource/DamageSource;)F"))
    private static float fusionfactions$limitShields(ItemModule module, ModuleContext context, LivingEntity entity, float amount, DamageSource source, LivingIncomingDamageEvent event) {
        return EnergyShields.changeDamage(module, context, entity, amount, source, event.getOriginalAmount());
    }
}
