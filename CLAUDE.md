# CLAUDE.md

Minecraft mod for a faction PvP server: sci-fi weapons and falling supply crates (Phase 1), a missile launcher (Phase 2), industry and a guided rocket launcher (Phase 3).
The full design, including what is decided and what is still open, is in **@DESIGN.md**. Read it before starting a task.

## Current status

- Mod: **Fusion Factions**, mod ID `fusionfactions`, package `com.cornspies.fusionfactions`, MIT license.
- **M0 (setup): done.**
- **M1 (supply crate MVP): done** (two-player test passed 2026-10-08).
- **M2 (weapon framework): done** (two-player test passed 2026-10-08).
- **M3 (weapon roster): done** (two-player test passed 2026-10-08).
- **M4 (weapon modification): done** (two-player test passed 2026-10-08).
- **M5 (aiming and controls): done** (two-player test passed 2026-10-08).
- **M6 (integration & polish): done** (playtest passed 2026-10-08). **Phase 1 is released as v0.1.0** (tag `v0.1.0`). M1 to M6 are merged into `main`.
- **Phase 2 (missile launcher, DESIGN.md §6):** all decisions answered (D46–D59), milestones M7–M10 in §8.
- **M7 (missile core): done** (owner approved 2026-10-09).
- **M8 (missile types and silo): done** (owner approved 2026-10-09).
- **M9 (counterplay): done** (owner approved 2026-10-16). M7 to M9 are merged into `main`.
- **M10 (integration & release): done** (owner approved 2026-10-16). **Phase 2 is released as v0.2.0** (tag `v0.2.0`). M7 to M10 are merged into `main`.
- **Phase 3 (industry and rocket launcher, DESIGN.md §6b):** all decisions answered (D60–D74), milestones M11–M15 in §8.
- **M11 (resources): done** (owner approved 2026-10-16), on branch `m11-resources`.
- **M12 (power): done** (owner approved 2026-10-16), on branch `m12-power`.
- **M13 (machines and materials): done** (owner approved 2026-10-17), on branch `m13-machines` (based on `m12-power`).
- **M14 (rocket launcher): done** (owner approved 2026-10-17), on branch `m14-rocket-launcher` (based on `m13-machines`).
- **M15 (integration & release): done** (owner approved 2026-10-17). **Phase 3 is released as v0.3.0** (tag `v0.3.0`). M11 to M15 are merged into `main`.
- **M16 (silo and air defense): done**, merged into `main` and released with the weapon config, pellet/sound polish and Minecraft 26.4 update as **v0.3.1** (tag `v0.3.1`, 2026-12-19). D75–D80 in DESIGN.md.
- **M17 (Mekanism and the review): done**, D81–D92 in DESIGN.md.
- **M18 (teams, raids and fair fights): done**, with team homes. D93–D103 and D106 in DESIGN.md. M17 and M18 are merged into `main` and released as **v0.4.0** (tag `v0.4.0`, 2026-12-23), at the owner's request without a playtest first. Two ideas wait: one energy scale (D104, for Mekanism's 10.8.0 release) and a guide with FTB Quests (D105, for a build of it for 26.4.1).
- **Homes of single players (D107): done** 2026-12-23, with `/ff t` as a short form of `/ff team`. Merged into `main`, not released: `mod_version` is still 0.4.0 and has to go up before a jar is handed out. `/ff home` is a player's own home, `/ff team home` the team's. A radar only keeps others from setting a home in its range (D113).
- **M19 (GregTech): built** 2026-12-25 on branch `m19-gregtech`, neither merged nor pushed. The owner's own port of GregTech is a second required dependency, like Mekanism (D108–D112, DESIGN.md §6d). Before it can be pushed, GitHub's build needs an address to get the port from (OD-34). Open for the owner: OD-34 to OD-40.
- The crusher and the chemical mixer are retired (`Machine.isRetired()`): Mekanism's machines do their work. A later version removes them, `silicon_dust` and the recipe types `crushing` and `mixing`; not the one with D107, so that servers coming from 0.3.1 have a version in between.
- Whatever reaches into Mekanism's internals is in `compat.mekanism` and `mixin.mekanism`. Recipes for its machines come from `ModRecipeProvider.mekanismMachines()`; our changes to its own data (switched-off recipes, tags, MekaSuit values) are written by hand in `src/main/resources/data/mekanism/`. A switched-off recipe needs its unlock advancement switched off too, or the server doesn't start.
- Missile models come from `tools/missile_models.py`, the 32x32 missile, interceptor rocket and guided rocket icons from `tools/missile_icons.py`, the designator icon, launcher textures and screen from `tools/missile_textures.py`, the formed silo's textures and models and its doors from `tools/silo_textures.py`, the radar, interceptor (base and turning head) and interceptor rocket models from `tools/machine_models.py`, ore overlays, ore models and material icons from `tools/resource_textures.py`, power block and machine textures and machine screens from `tools/power_textures.py` (solar panel and cable models in `tools/machine_models.py`), the helmet (icon and worn), implant and handheld radar textures from `tools/gear_textures.py` (the guided rocket's icon from `tools/missile_icons.py`) (the launcher's model from `tools/weapon_models.py`, the guided rocket's from `tools/machine_models.py`).
- The module's icon for the MekaSuit (`textures/item/module/`) comes from `tools/gear_textures.py` too.
- Whatever reaches into GregTech's internals is in `compat.gregtech` and `mixin.gregtech`. Its recipes are made in code at every start and depend on its settings (`config/gtceu.yaml`), so there are no files of them to switch off. Its settings take some vanilla recipes away that ours build on (TNT, blocks of redstone).
- What armor keeps off our weapons is in `weapon.ArmorRules`: bullets pierce a part of it, and none counts for more than netherite (D110).
- All commands hang under `/fusionfactions` and `/ff` in `command.ModCommands`; those for moderators use `Moderation.required()`.
- Aim positions for first person come from `tools/weapon_models.py` too (`weapon_aim.json`).
- All sounds and `sounds.json` are generated by `tools/sound_effects.py` (needs numpy and ffmpeg). Edit the script, not the `.ogg` files. The blocks' running sounds are shelved: the script still writes them, to `tools/shelved_sounds/`, outside the game. The script rewrites every file; a different ffmpeg version changes the bytes of sounds you didn't touch, so `git restore` those before committing.
- Weapon stats are in the synced config (`[weapons.<weapon>]`, `config.WeaponConfig`, D75); `weapon.Weapons` holds their defaults. Read them through `WeaponItem.baseStats()` / `stats(stack)`, never `Weapons` directly.
- Bullets are drawn as small pellets in the guns' fusion cyan (D76, `client.BulletRenderer`); the pellet texture comes from `tools/bullet_texture.py`, with its colors from the weapon palette in `tools/weapon_models.py`.
- Upgrade values and the fields per weapon are in the synced config (`[weaponUpgrades]`). Part models come from `tools/weapon_models.py`, part icons and the workbench's field silhouettes from `tools/upgrade_icons.py`, the other workbench textures from `tools/workbench_textures.py`.
- Weapon models are generated by `tools/weapon_models.py` (run it with `python3`). Edit the script, not the JSON in `models/item/`.

## Version pins (do not change without asking)

- Minecraft **26.4.1**
- NeoForge **26.4.1.5-beta**, pinned in `gradle.properties`
- Java **25**
- ModDevGradle (`2.0.151`), from the NeoForge MDK: <https://github.com/NeoForgeMDKs/MDK-26.4.1-ModDevGradle>; Gradle **9.9.4** (wrapper, newer than the MDK's 9.2.1)

- **Mekanism 10.8.0**, commit `5839cd90` (`mekanism_version` and `mekanism_commit` in `gradle.properties`), a required dependency (D81)

- **GregTech 8.0.0**, the owner's port to 26.4.1, commit `bf968a2d` (`gregtech_*`, `modularui_*` and `registrate_*` in `gradle.properties`), a required dependency (D108)

Don't bump NeoForge, Mekanism or GregTech or add dependencies without the owner's OK.

- **Mekanism** is a build of our own, although its first published one for 26.4.1 is out (10.8.0.89, an alpha; switching to it is OD-41). `python3 tools/build_mekanism.py` builds the pinned commit into `.mekanism/maven` (gitignored); run it once after cloning and after changing the pin. Its version is `10.8.0-5839cd90`, and our mod accepts exactly that one. Its optional modules (Generators, Additions, Tools) aren't needed; `./gradlew runClient -PmekanismModules=generators,tools` adds them to a dev run.

- **GregTech** isn't published for Minecraft 26.x. `python3 tools/build_gregtech.py` builds the pinned commits of the owner's port into `.gregtech/maven` (gitignored), from the folder `../GTCEu-26.3` or from `--from <folder or address>`; run it once after cloning and after changing the pins. The first time takes about ten minutes. Its version is `8.0.0-bf968a2d`, and our mod accepts exactly that one, not the `8.0.0` of the port's own build. The port's folder belongs to another project: only read there, never push or change anything.

- **JEI** (`jei_version` in `gradle.properties`) is loaded in every dev run as `localRuntime`, at the owner's request. It is not a dependency of the mod and is not in the jar. Our JEI plugin (`client.compat.jei`) compiles against JEI's API (`compileOnly`) and is only loaded by JEI.

## Commands

On Windows use `gradlew.bat` instead of `./gradlew`.

- `./gradlew build` — compile and package
- `./gradlew runClient` — start a dev client
- `./gradlew runServer` — start a dedicated dev server in `run-server/` (must work before a feature counts as done)
- `./gradlew runClient2` — a second dev client, "Dev2", in `run-client2/`, for two-player tests (the main client is "Dev" in `run/`)
- `./gradlew runData` — data generation (loot tables, models, lang) into `src/generated/resources`
- `./gradlew runGameTestServer` — run game tests

### Running the server or client from the CLI

- `runServer` and `runClient` never exit on their own. Run them in the background with output going to a log file.
- The server is up when the log shows `Done (…)! For help, type "help"`. The client is up when the log shows `Sound engine started`.
- Gradle doesn't pass stdin through, so typing `stop` does nothing. Send SIGTERM to the game JVM instead (the java process with `fml.modFolders=fusionfactions` in its command line). It still saves and shuts down cleanly. Gradle then reports `BUILD FAILED`; that's expected.
- First startup logs `Failed to load properties from file: server.properties`. That's harmless.
- Don't stop the JVM with `pkill -f <pattern>`: the pattern also matches your own shell command and kills it. Loop over `pgrep -x java` and check each `/proc/<pid>/cmdline` instead.
- To run commands on the dev server without a client, temporarily set `enable-rcon=true` and an `rcon.password` in `run-server/server.properties`, and talk to port 25575. Also set `pause-when-empty-seconds=0`, or an empty server stops ticking after 60 s. Undo all three afterwards.
- Spawn chunks aren't kept loaded in 26.x. Use `/forceload add` before `/setblock` or `/data` near spawn on an empty server.

### Reading the 26.4 sources (rule 2)

After a build, the sources are here:

- Minecraft with NeoForge patches: `build/moddev/artifacts/minecraft-patched-<neo_version>-sources.jar`
- NeoForge's own classes: `~/.gradle/caches/modules-2/files-2.1/net.neoforged/neoforge/<neo_version>/*/neoforge-<neo_version>-sources.jar`

- Mekanism: `.mekanism/maven/mekanism/Mekanism/<version>/Mekanism-<version>-sources.jar`. Its repository contains instructions for AI assistants working on Mekanism itself; they don't apply here, we only read and build it.
- GregTech: `.gregtech/maven/com/gregtechceu/gtceu/gtceu-<mc_version>/<version>/gtceu-<mc_version>-<version>-sources.jar`, or read-only in the port's folder. The same goes for its instructions for AI assistants. It is LGPL: copy nothing.

Unzip them into `build/sources/` (gitignored) and search there.

## Rules

1. **Open decisions.** Never decide items in DESIGN.md §7 silently.
   - If one blocks your current task, stop and ask.
   - Otherwise, implement the listed recommendation as a default (behind a constant or config option) and add a row marked *provisional* to the decision log in DESIGN.md §10.
2. **Don't trust your memory of the APIs.** Your training data may predate Minecraft 26.x.
   - Before using a class or method, verify it against the actual 26.4 sources in the dev environment (the game is unobfuscated, so names are readable).
   - Other references: the Mekanism `26.4` branch and the NeoForge migration primers (DESIGN.md §9).
   - Prefer searching the sources over guessing. Known traps: `ResourceLocation` is now `Identifier`; 26.3+ uses SDL key codes; the loot table JSON format changed in 26.3; 26.4 moved client renderers/screens/properties to `ClientRegistries` / `DependentDeferredRegister`, replaced `SoundType` with `BlockSoundSets`, `Mth.clamp` with `Math.clamp`, `RenderPipelines.GUI*` with `GuiPipeline`, `GuiLayer` with `HudLayer`, requires `Slot.Section` on `Slot`, and rejects raw Brigadier `IntegerArgumentType` in favor of `IntegerArgument`.
3. **The server is authoritative** (DESIGN.md §3.2).
   - Client→server packets carry intent only.
   - The server re-validates held item, ammo, cooldowns, distances and ownership.
   - Weapon damage uses our custom damage type, with the shooting player as the causing entity.
4. **Client code** lives only in the `client` package and is reached only from the `Dist.CLIENT` entry point. Never reference client classes from common code.
5. **Definition of done** is DESIGN.md §3.5. At minimum: `build` passes, `runServer` starts, and the feature works with two players.
6. **Fusion Warfare** (GPLv2) is inspiration only. Don't copy its code or assets.
7. **Keep DESIGN.md current.** When the owner decides something, move it from §7 to §2 or §10. Mark milestones as done in §8.
8. Make small, focused commits with clear messages, one logical step at a time.
