package com.cornspies.fusionfactions.weapon;

import com.cornspies.fusionfactions.compat.mekanism.MekaSuitModules;
import com.cornspies.fusionfactions.gear.HandheldRadarItem;
import com.cornspies.fusionfactions.gear.TacticalArmor;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

// Lock warnings (D62, DESIGN.md §6b.7): only a player wearing a helmet with a threat-warning implant (or the MekaSuit's with our unit), or holding a
// charged handheld radar, learns that someone is locking on or that a guided rocket is coming. Everyone else only
// has the rocket's sound and smoke trail.
public final class LockWarning {
    public static boolean hasGear(Player player) {
        ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
        return TacticalArmor.hasImplant(helmet) || MekaSuitModules.warnsOfThreats(helmet)
                || HandheldRadarItem.isActive(player.getMainHandItem())
                || HandheldRadarItem.isActive(player.getOffhandItem());
    }

    // The shooter is locking on to the target (locked: has locked on).
    public static void locking(ServerPlayer target, Player shooter, boolean locked) {
        send(target, locked ? ThreatPayload.Kind.LOCKED : ThreatPayload.Kind.SEEKING, shooter);
    }

    // The guided rocket is homing on the target.
    public static void incoming(ServerPlayer target, GuidedRocketEntity rocket) {
        send(target, ThreatPayload.Kind.INCOMING, rocket);
    }

    private static void send(ServerPlayer target, ThreatPayload.Kind kind, Entity source) {
        if (hasGear(target)) {
            PacketDistributor.sendToPlayer(target, new ThreatPayload(source.getId(), kind, source.position()));
        }
    }

    private LockWarning() {
    }
}
