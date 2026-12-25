# Fusion Factions

A NeoForge mod for Minecraft 26.4.1 that adds sci-fi weapons, weapon upgrades, falling supply crates, missiles and the industry to build them for faction PvP servers.

## Features

- **Seven weapons:** pistol, auto pistol, SMG, shotgun, sniper rifle, gatling gun and a guided rocket launcher. They fire small, light blue fusion pellets. All shots are fired by the server; headshots do extra damage, and bullets pierce part of the armor. Every weapon's stats can be changed in the server config.
- **Aim down sights** on every weapon. The sniper has a 3× / 6× scope.
- **Weapon workbench:** install upgrade parts in three tiers: penetration, magazine, suppressor, recoil, reload speed, accuracy, range and sights (red dot, holographic, 2× optic). Installed parts show on the gun.
- **Supply crates** fall from the sky on a timer, announced to the whole server, in three rarities. They hold ammo, weapon parts, upgrade parts and weapons; the sniper rifle, gatling gun and rocket launcher only come from crates.
- **Teams and raids:** players found their own teams with `/ff team`, and a supply crate only opens for a team that holds the ground around it. Every player and every team has a home to return to (`/ff home`, `/ff team home`), but not in the middle of a fight. The server announces raid windows, `/ff status` says when the next crate and raid come, and both sides get a report after a missile attack.
- **Rocket launcher:** hold aim on a player to lock on; the rocket homes on them but can be dodged. Only players with a tactical helmet and threat-warning implant, a MekaSuit with our threat-warning unit, or a charged handheld radar are warned.
- **Missiles** for raiding other teams' bases: explosive, breaching (breaks obsidian), EMP and incendiary, in three tiers. Mark the target with a designator and fire from a missile launcher (tiers I–II) or a missile silo you build: it fires salvos of up to six missiles of any tier (tier III comes from legendary crates) and only breaks to breaching missiles. Launches can be limited to raid windows.
- **Counterplay:** a radar alerts your team about incoming missiles and where they were launched from, even when nobody is home, and about players of other teams nearby; interceptor turrets fire bursts of rockets at them; and players can shoot them out of the sky. One turret stops a light missile; heavy ones and a silo's salvo take several.
- **Industry, together with [Mekanism](https://github.com/mekanism/Mekanism) and [GregTech](https://github.com/GregTechCEu/GregTech-Modern):** bauxite, niter, rare earth and lithium ores (the rare ones only in some biomes) that Mekanism's machines turn into aluminum, silicon and rocket fuel. GregTech's aluminium, saltpeter, silicon and steel work as well. A circuit fabricator builds chips from them and from Mekanism's control circuits, and an assembler builds airframes, batteries, weapon parts, missile blocks and missiles. Combustion generators, solar panels and FE cables get a base started.
- Everything runs on FE, so power from Mekanism, GregTech and other tech mods works too. An EMP missile cuts all of it off for a while. With [JEI](https://www.curseforge.com/minecraft/mc-mods/jei) installed, all machine recipes show up there.

## Controls

| Key | Action |
|---|---|
| Left click | Fire |
| Right click (hold) | Aim down sights |
| R | Reload |
| Z or mouse wheel (while scoped) | Switch the sniper scope between 3× and 6× |

Keys can be changed under Controls → Fusion Factions; firing and aiming follow the attack and use keys.

## For server admins

Install the jar on the server and on every client (the next version needs Minecraft 26.4.1 with NeoForge 26.4.1.5-beta or newer, our build of [Mekanism](https://github.com/mekanism/Mekanism) 10.8.0 and our port of [GregTech](https://github.com/GregTechCEu/GregTech-Modern) 8.0.0, see [docs/SERVER.md](docs/SERVER.md); 0.4.0 needs the same without GregTech; 0.3.1 runs on Minecraft 26.4 with NeoForge 26.4.0.34-beta or newer, 0.3.0 on Minecraft 26.3 with NeoForge 26.3.0.86 or newer). Config options, crate loot, recipes and the commands for players, moderators and admins are described in [docs/SERVER.md](docs/SERVER.md).

## Development

- Design and roadmap: [DESIGN.md](DESIGN.md)
- Mekanism is a required dependency, but no build of it for Minecraft 26.x is published yet. Build it from source once (needs Java 25, git and Python 3, and takes a few minutes): `python3 tools/build_mekanism.py`
- GregTech is required, too, and there is no build for Minecraft 26.x either. We use a port of our own, whose source has to be next to this project (or wherever `GREGTECH_SOURCE` points to). Build it once: `python3 tools/build_gregtech.py`
- Build: `./gradlew build` (Java 25). The jar ends up in `build/libs/`.
- License: [MIT](LICENSE). `TEMPLATE_LICENSE.txt` covers the files taken from the NeoForge MDK.
