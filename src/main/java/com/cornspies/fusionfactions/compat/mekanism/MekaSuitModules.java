package com.cornspies.fusionfactions.compat.mekanism;

import com.cornspies.fusionfactions.FusionFactions;

import mekanism.api.MekanismRegistries;
import mekanism.api.gear.IModuleHelper;
import mekanism.api.gear.ModuleData;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;

// Our modules for Mekanism's gear. Which gear takes them is in data/mekanism/data_maps/item/supported_modules.json; their icons
// are textures/item/module/<name>.png.
public final class MekaSuitModules {
    public static final DeferredRegister<ModuleData<?>> MODULES = DeferredRegister.create(MekanismRegistries.Keys.MODULES, FusionFactions.MODID);

    // Does for the MekaSuit's helmet what the implant does for the tactical helmet (D101).
    public static final DeferredHolder<ModuleData<?>, ModuleData<?>> THREAT_WARNING_UNIT = MODULES.register("threat_warning_unit",
            () -> new ModuleData<>(ModuleData.ModuleDataBuilder.marker().rarity(Rarity.RARE)));

    // Whether a helmet has the unit, switched on, and any charge left.
    public static boolean warnsOfThreats(ItemStack helmet) {
        if (helmet.isEmpty() || !IModuleHelper.INSTANCE.isEnabled(helmet, THREAT_WARNING_UNIT)) {
            return false;
        }
        EnergyHandler energy = ItemAccess.forStack(helmet).getCapability(Capabilities.Energy.ITEM);
        return energy != null && energy.getAmountAsLong() > 0;
    }

    public static ItemStackTemplate threatWarningUnit() {
        return IModuleHelper.INSTANCE.asTemplate(THREAT_WARNING_UNIT);
    }

    private MekaSuitModules() {
    }
}
