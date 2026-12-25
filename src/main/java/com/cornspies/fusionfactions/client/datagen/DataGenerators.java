package com.cornspies.fusionfactions.client.datagen;

import mekanism.api.MekanismRegistries;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalIds;

import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import net.neoforged.neoforge.data.event.GatherDataRegistryEntriesEvent;

// Run with ./gradlew runData. Output goes to src/generated/resources.
// Lives in the client package because the data run is a client run and ModelProvider is client-only.
public final class DataGenerators {
    public static void gatherData(GatherDataEvent.Client event) {
        event.addProvider(ModModelProvider::new);
    }

    // Loot tables and recipes (with their unlock advancements) are datapack registries since 26.3, so they're generated as
    // registry entries. NeoForge only writes the entries of the mod given with --mod.
    public static void gatherRegistries(GatherDataRegistryEntriesEvent event) {
        event.lootTable(new LootTableProvider.SubProviderEntry(SupplyCrateLoot::new, LootContextParamSets.CHEST),
                        new LootTableProvider.SubProviderEntry(ModBlockLoot::new, LootContextParamSets.BLOCK))
                .recipe(ModRecipeProvider::new);
        event.add(MekanismRegistries.Keys.CHEMICAL, DataGenerators::chemicals);
    }

    // We have no chemicals of our own, but a recipe takes oxygen, which is Mekanism's: its data isn't loaded here, but a chemical
    // that was looked up once is known to the recipes.
    private static void chemicals(BootstrapContext<Chemical> context) {
        context.<Chemical>lookup(MekanismRegistries.Keys.CHEMICAL).getOrThrow(ChemicalIds.OXYGEN);
    }

    private DataGenerators() {
    }
}
