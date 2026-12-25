package com.cornspies.fusionfactions.compat.gregtech;

import com.cornspies.fusionfactions.FusionFactions;
import com.gregtechceu.gtceu.api.item.module.ItemModule;
import com.gregtechceu.gtceu.api.item.module.ModuleContext;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

// The energy shields of GregTech's armor absorb whatever hits their wearer for as long as they have energy. Against our
// weapons only a part of it, like the MekaSuit (D90, D110): very good armor, but not immunity.
public final class EnergyShields {
    // How much of a type of damage all shields together absorb at most, from 0 to 1. Types without an entry aren't limited.
    // Mekanism's data map for its suit (data/mekanism/data_maps/damage_type/mekasuit_absorption.json) looks the same. These
    // shields work before the armor and the MekaSuit after it, so 10% of a missile here is what 15% are there.
    public record Absorption(float absorption) {
        private static final Codec<Absorption> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.floatRange(0.0F, 1.0F).fieldOf("absorption").forGetter(Absorption::absorption)).apply(instance, Absorption::new));
    }

    public static final DataMapType<DamageType, Absorption> ABSORPTION = DataMapType.builder(FusionFactions.id("energy_shield_absorption"),
            Registries.DAMAGE_TYPE, Absorption.CODEC).build();

    public static void register(RegisterDataMapTypesEvent event) {
        event.register(ABSORPTION);
    }

    // What one of the modules in somebody's armor leaves of the damage. original: the damage before any of them.
    public static float changeDamage(ItemModule module, ModuleContext context, LivingEntity entity, float amount, DamageSource source, float original) {
        Absorption limit = source.typeHolder().getData(ABSORPTION);
        // The module only gets to see, and to spend energy on, what may be absorbed.
        float through = limit == null ? 0.0F : Math.min(amount, original * (1.0F - limit.absorption()));
        return amount > through ? through + module.changeDamage(context, entity, amount - through, source) : amount;
    }

    private EnergyShields() {
    }
}
