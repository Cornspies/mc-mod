package com.cornspies.fusionfactions.client.datagen;

import com.cornspies.fusionfactions.registry.ModChemicals;

import mekanism.api.MekanismRegistries;
import mekanism.api.chemical.BasicChemical;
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

    // Loot tables, recipes (with their unlock advancements) and ore generation (features, their placement and the
    // biome modifiers that add them) are datapack registries in 26.3, so they're generated as registry entries.
    // NeoForge only writes the entries of the mod given with --mod.
    public static void gatherRegistries(GatherDataRegistryEntriesEvent event) {
        event.lootTable(new LootTableProvider.SubProviderEntry(SupplyCrateLoot::new, LootContextParamSets.CHEST),
                        new LootTableProvider.SubProviderEntry(ModBlockLoot::new, LootContextParamSets.BLOCK))
                .recipe(ModRecipeProvider::new);
        ModWorldGen.gather(event);
        event.add(MekanismRegistries.Keys.CHEMICAL, DataGenerators::chemicals);
    }

    // The chemical that niter turns into (D92). Our recipes also take oxygen, which is Mekanism's: its data isn't loaded here, but
    // a chemical that was looked up once is known to the recipes.
    private static void chemicals(BootstrapContext<Chemical> context) {
        context.register(ModChemicals.NITER, BasicChemical.infuseType().tint(0xFFE8E4D0).build());
        context.<Chemical>lookup(MekanismRegistries.Keys.CHEMICAL).getOrThrow(ChemicalIds.OXYGEN);
    }

    private DataGenerators() {
    }
}
