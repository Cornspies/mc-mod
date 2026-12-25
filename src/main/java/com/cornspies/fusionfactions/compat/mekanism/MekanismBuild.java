package com.cornspies.fusionfactions.compat.mekanism;

import java.util.Map;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;

// Our mod accepts exactly the Mekanism it was made with (D81, D114): we reach into its internals, its authors warn that going from
// one alpha to the next can delete blocks, and server and players need the same one. But every build of 10.8.0 calls itself just
// "10.8.0", so a version range can't tell them apart. The time in the manifest of its jar can; which one it has to be is in our
// neoforge.mods.toml, from gradle.properties.
public final class MekanismBuild {
    // From our mod's constructor: the loader then stops at once and shows the text.
    public static void check(ModContainer mod) {
        Map<String, Object> ours = mod.getModInfo().getModProperties();
        String built = ModList.get().getModFileById("mekanism").getFile().getContents().getManifest().getMainAttributes().getValue("Implementation-Timestamp");
        if (!ours.get("mekanism_built").equals(built)) {
            throw new IllegalStateException("This version of Fusion Factions needs Mekanism " + ours.get("mekanism_build")
                    + ", but another build of the same version is installed. Replace its jar. The right one is on Modrinth.");
        }
    }

    private MekanismBuild() {
    }
}
