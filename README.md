# Fusion Factions

A NeoForge mod for Minecraft 26.4.1 that adds sci-fi weapons, weapon upgrades, falling supply crates and missiles for faction PvP servers, and an economy with shops. It builds on Mekanism and GregTech.

## Features

- **Seven weapons:** pistol, auto pistol, SMG, shotgun, sniper rifle, gatling gun and a guided rocket launcher. They fire small, light blue fusion pellets. All shots are fired by the server; headshots do extra damage, and bullets pierce part of the armor. Every weapon's stats can be changed in the server config.
- **Aim down sights** on every weapon. The sniper has a 3× / 6× scope.
- **Weapon workbench:** install upgrade parts in three tiers: penetration, magazine, suppressor, recoil, reload speed, accuracy, range and sights (red dot, holographic, 2× optic). Installed parts show on the gun.
- **Supply crates** fall from the sky on a timer, announced to the whole server, in three rarities. They hold ammo, weapon parts, upgrade parts and weapons; the sniper rifle, gatling gun and rocket launcher only come from crates.
- **Teams and raids:** players found their own teams with `/ff team`, and a supply crate only opens for a team that holds the ground around it. Every player and every team has a home to return to (`/ff home`, `/ff team home`), but not in the middle of a fight. The server announces raid windows, `/ff status` says when the next crate and raid come, and both sides get a report after a missile attack.
- **Rocket launcher:** hold aim on a player to lock on; the rocket homes on them but can be dodged. Only players with a tactical helmet and threat-warning implant, a MekaSuit with our threat-warning unit, or a charged handheld radar are warned.
- **Missiles** for raiding other teams' bases: explosive, breaching (breaks obsidian), EMP and incendiary, in three tiers. Mark the target with a designator and fire from a missile launcher (tiers I–II) or a missile silo you build: it fires salvos of up to six missiles of any tier (tier III comes from legendary crates) and only breaks to breaching missiles. Launches can be limited to raid windows.
- **Counterplay:** a radar alerts your team about incoming missiles and where they were launched from, even when nobody is home, and about players of other teams nearby; interceptor turrets fire bursts of rockets at them; and players can shoot them out of the sky. One turret stops a light missile; heavy ones and a silo's salvo take several.
- **Money and shops:** players sell what they have for money, win it in tournaments or pay each other, and buy other things for it. Operators set up shops in the game or in files, with terminals that open them.
- **Warps** such as `/warp hub` and `/warp marketplace`, set by moderators.
- **Industry, together with [Mekanism](https://github.com/mekanism/Mekanism) and [GregTech](https://github.com/GregTechCEu/GregTech-Modern):** guns and ammo only take steel and a few circuits from Mekanism, so fights can start on the first evening. Missiles, rockets and the blocks for them take plates, circuits and components from GregTech: raids are the work of a whole team. A circuit fabricator and an assembler of ours put it all together. Combustion generators, solar panels and FE cables get a base started.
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

Install three jars on the server and on every client: this mod, [Mekanism](https://modrinth.com/mod/mekanism) 10.8.0.89 and our port of [GregTech](https://github.com/Cornspies/Gregtech) 8.0.0. Version 0.5.0 needs Minecraft 26.4.1 with NeoForge 26.4.1.5-beta or newer, and exactly these builds of the other two. [docs/SERVER.md](docs/SERVER.md) says where to get them, and describes config options, shops, crate loot, recipes and the commands for players, moderators and admins.

Older versions: 0.4.0 needs a build of Mekanism of our own and no GregTech. 0.3.1 runs on Minecraft 26.4 with NeoForge 26.4.0.34-beta or newer, 0.3.0 on Minecraft 26.3 with NeoForge 26.3.0.86 or newer, both without other mods.

## Development

- Design and roadmap: [DESIGN.md](DESIGN.md)
- Mekanism and GregTech are required dependencies. Gradle downloads Mekanism. Nobody publishes GregTech for Minecraft 26.x, so we use a port of our own. Build it from source once (needs Java 25, git and Python 3, and takes about ten minutes the first time): `python3 tools/build_gregtech.py`
- Build: `./gradlew build` (Java 25). The jar ends up in `build/libs/`.
- License: [MIT](LICENSE). `TEMPLATE_LICENSE.txt` covers the files taken from the NeoForge MDK.
