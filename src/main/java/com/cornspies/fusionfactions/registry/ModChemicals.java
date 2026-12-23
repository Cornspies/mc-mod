package com.cornspies.fusionfactions.registry;

import com.cornspies.fusionfactions.FusionFactions;

import mekanism.api.MekanismRegistries;
import mekanism.api.chemical.Chemical;

import net.minecraft.resources.ResourceKey;

// Our chemicals for Mekanism's machines. They are data files (data/fusionfactions/mekanism/chemical, from
// client.datagen.DataGenerators), so there is nothing to register here.
public final class ModChemicals {
    // Niter the way a Metallurgic Infuser takes it (D92): the oxidizer that turns aluminum dust into rocket fuel.
    public static final ResourceKey<Chemical> NITER = ResourceKey.create(MekanismRegistries.Keys.CHEMICAL, FusionFactions.id("niter"));

    private ModChemicals() {
    }
}
