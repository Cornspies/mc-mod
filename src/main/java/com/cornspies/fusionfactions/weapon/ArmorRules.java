package com.cornspies.fusionfactions.weapon;

import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

// What armor keeps off our weapons. Enchantments count in full, they aren't part of this.
public final class ArmorRules {
    // A full set of netherite, the best armor in vanilla.
    private static final float MOST_ARMOR = 20.0F;
    private static final float MOST_TOUGHNESS = 12.0F;

    // Bullets ignore a part of the armor (D24), and no armor counts for more than netherite (D110): GregTech's suits have so
    // much of it that they would keep 80% off even a missile that hits their wearer. Only LivingIncomingDamageEvent is early
    // enough to change the armor reduction.
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        DamageSource source = event.getSource();
        if (!source.is(ModDamageTypes.BULLET) && !source.is(ModDamageTypes.ROCKET) && !source.is(ModDamageTypes.MISSILE)) {
            return;
        }
        LivingEntity target = event.getEntity();
        float kept = source.getDirectEntity() instanceof BulletEntity bullet ? 1.0F - bullet.armorPiercing() : 1.0F;
        event.getContainer().addModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> {
            float damage = container.getNewDamage();
            float most = damage - CombatRules.getDamageAfterAbsorb(target, damage, source, MOST_ARMOR, MOST_TOUGHNESS);
            return Math.min(reduction, most) * kept;
        });
    }

    private ArmorRules() {
    }
}
