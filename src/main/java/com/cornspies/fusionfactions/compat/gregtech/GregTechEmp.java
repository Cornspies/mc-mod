package com.cornspies.fusionfactions.compat.gregtech;

import com.cornspies.fusionfactions.compat.StoppableEnergy;
import com.cornspies.fusionfactions.missile.EmpZone;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.IElectricItem;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.trait.MachineTrait;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableEnergyContainer;
import com.gregtechceu.gtceu.common.machine.electric.BatteryBufferMachine;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

// What an EMP does to GregTech's machines and gear (D89, D109). They run on energy of their own, EU, and know nothing of FE.
// As for Mekanism's (MekanismEmp), their energy is gone and stopped (StoppableEnergy) until the EMP is over: machines find no
// power, and generators keep their fuel because they can't get rid of their energy.
public final class GregTechEmp {
    public static boolean isIts(BlockEntity block) {
        return block instanceof MetaMachine;
    }

    // Shuts a machine down until the zone is over. first: the zone hasn't seen it before. False if it uses no electricity.
    public static boolean hit(BlockEntity block, EmpZone zone, boolean first) {
        MetaMachine machine = (MetaMachine) block;
        boolean electric = false;
        for (MachineTrait trait : machine.getAllTraits()) {
            if (!(trait instanceof StoppableEnergy stoppable)) {
                continue;
            }
            electric = true;
            // The store of a power substation stays full, like an induction matrix.
            NotifiableEnergyContainer container = trait instanceof NotifiableEnergyContainer energy ? energy : null;
            if (container != null && container.getHandlerIO() == IO.NONE) {
                // Only the machine itself fills this one, from its hatches (a fusion reactor does). It is emptied, but not
                // stopped: it would swallow what hatches outside the zone give.
                if (first) {
                    container.setEnergyStored(0);
                }
            } else if (stoppable.fusionfactions$isNew(zone)) {
                stoppable.fusionfactions$setStoppedBy(zone);
                if (machine instanceof BatteryBufferMachine buffer) {
                    drainBatteries(buffer);
                }
                if (container != null) {
                    container.setEnergyStored(0);
                }
            }
        }
        return electric;
    }

    // The energy of a battery buffer is in its batteries. Tools and armor that are only being charged keep theirs.
    private static void drainBatteries(BatteryBufferMachine buffer) {
        for (int slot = 0; slot < buffer.getBatteryInventory().getSlots(); slot++) {
            IElectricItem battery = GTCapabilityHelper.getElectricItem(buffer.getBatteryInventory().getStackInSlot(slot));
            if (battery != null && battery.canProvideChargeExternally()) {
                battery.discharge(Long.MAX_VALUE, Integer.MAX_VALUE, true, false, false);
            }
        }
        buffer.markAsChanged();
    }

    // Takes a share of the charge out of an item. False if it had none.
    public static boolean drain(ItemStack stack, int percent) {
        // GregTech moves no energy in or out of a stack of several batteries, but that shouldn't protect them.
        int count = stack.getCount();
        stack.setCount(1);
        IElectricItem item = GTCapabilityHelper.getElectricItem(stack);
        long drained = item == null ? 0 : item.discharge(EmpZone.share(item.getCharge(), percent), Integer.MAX_VALUE, true, false, false);
        stack.setCount(count);
        return drained > 0;
    }

    private GregTechEmp() {
    }
}
