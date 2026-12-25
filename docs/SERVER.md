# Fusion Factions: server guide

For server admins. This guide describes version 0.5.0. It needs Minecraft 26.4.1, NeoForge 26.4.1.5-beta or newer, Mekanism 10.8.0.89 and GregTech 8.0.0 in our own port. Older versions need something else; their guides are in their tags, for example `v0.4.0`.

Install three jars on the server **and** on every client: this mod, [Mekanism](#mekanism) and [GregTech](#gregtech). A server with all three takes about 3 GB of memory with one player on it. Give it at least 6 GB, and players' games at least 4 GB.

**JEI** is optional, but with three mods full of recipes players will want it. It shows the recipes of our machines, too, with the machine as the place to make them. Its transfer button, which moves the ingredients into a machine, needs JEI on the server as well.

## Mekanism

[Mekanism](https://modrinth.com/mod/mekanism) is required on the server and on every client, in exactly this build: **10.8.0.89** for Minecraft 26.4.1, the file `Mekanism-26.4.1-10.8.0.89.jar`. With another one the game stops at the start and says so. In the list of mods every build of it is called just "10.8.0", so go by the file's name.

- **It is an alpha version.** Its authors warn that going from one alpha to the next can delete blocks or what is in them. That is why our mod insists on this one, and why it is better to wait with a live server until they release a version that isn't an alpha.
- **Mekanism: Generators, Additions and Tools** are optional. Take the same version, 10.8.0.89. If the server has one of them, every player needs it too.

### What we change in Mekanism

Mekanism would otherwise get around parts of the game. All of this is in data files, which a datapack can replace:

| Change | File |
|---|---|
| A charged MekaSuit absorbs 75% of a bullet's damage, 50% of a rocket's and 15% of a missile's, instead of everything | `data/mekanism/data_maps/damage_type/mekasuit_absorption.json` |
| The Digital Miner leaves our blocks, all machines, cables and storage of Mekanism and GregTech, obsidian, chests, barrels and shulker boxes alone | `data/mekanism/tags/block/miner_blacklist.json` |
| Cardboard boxes don't pick up missile blocks, the parts of Mekanism's multiblocks and GregTech's power substation | `data/c/tags/block/relocation_not_supported.json`, `data/mekanism/tags/block/cardboard_blacklist.json` |
| Teleporters don't move falling crates, missiles, rockets and bullets | `data/c/tags/entity_type/teleporting_not_supported.json` |

Its recipes are all as its authors made them. If you switch some of them off in a datapack, also switch off the advancement that unlocks each of them (`data/mekanism/advancement/recipes/…`). Otherwise the server doesn't start.

### Settings worth a look

In the folder `config/Mekanism`:

| Option | File | Why |
|---|---|---|
| `security.allowProtection` | `general.toml` | Leave it `true`. Mekanism's screens only check whether a block is locked, not how far away the player is. Without locks, a modified client could empty every Mekanism block in loaded land. |
| `radiation.enabled` | `general.toml` | A missile that hits a full barrel of nuclear waste poisons up to 80 blocks around it for hours. `false` switches radiation off. |
| `aestheticWorldDamage` | `general.toml` | Charged lasers cut through any wall, obsidian included. `false` stops them from breaking blocks. |
| `allowChunkloading` | `general.toml` | Anchor upgrades and dimensional stabilizers keep bases running while nobody is near. `false` stops that. |
| `digital_miner.maxRadius` | `general.toml` | How far a Digital Miner reaches (32 blocks). |
| `cardboard_box.modBlacklist` | `general.toml` | Mods whose blocks can't be boxed at all, for example `["mekanism"]`. |
| `portable_teleporter.delay` | `gear.toml` | Ticks until a portable teleporter takes its user out of a fight. Only the player's own game enforces it, so a modified client can ignore it. |
| `mekasuit.geothermalChargingRate` | `generators-gear.toml` | Fire charges a MekaSuit with geothermal units, also the fire of an incendiary missile. |
| `fission_reactor.meltdowns.enabled` | `generators.toml` | A fission reactor whose cooling fails can blow up a minute or two later, for example because an EMP stopped its pumps. With `false` it shuts down instead. |
| `obsidian_tnt.blastRadius` | `additions.toml` | Obsidian TNT has three times the blast radius of TNT (12 instead of 4) and, unlike missiles, keeps to no raid times. |

### What players should know about it

- Mekanism's blocks, QIO networks and teleporters are open to everyone until their owner locks them. An open QIO drive array can be emptied in seconds.
- What is set at a Security Desk can get lost at a server restart in this version of Mekanism.
- Our cables, generators and machines work with Mekanism's, in both directions.

## GregTech

GregTech CEu: Modern 8.0.0 is required on the server and on every client, new in 0.5.0. Nobody publishes it for Minecraft 26.x, so we use a port of our own, built from one fixed commit (`2197f72e`). As with Mekanism, our mod accepts exactly that build and says so at the start if another one is installed.

- **Where to get it:** on a computer with git, Python 3 and Java 25, run `python3 tools/build_gregtech.py` in a copy of this project. It fetches the port's source code and builds it, which takes about ten minutes the first time. The file for the server and the players is then `.gregtech/maven/com/gregtechceu/gtceu/gtceu-26.4.1/8.0.0-2197f72e/gtceu-26.4.1-8.0.0-2197f72e.jar`. Its libraries are inside. A jar from the port's own build calls itself `8.0.0` and isn't accepted, although it does the same.
- **License:** the LGPL allows you to pass the jar on to your players. They must be able to get its source code, too. It is on GitHub, in [Gregtech](https://github.com/Cornspies/Gregtech), [ModularUI](https://github.com/Cornspies/ModularUI) and [Registrate](https://github.com/Cornspies/Registrate).
- **Start with a new world.** In land that is generated from now on, GregTech replaces all of Minecraft's ores with its own large veins. Land that already exists gets none of them, only the ores it has.

### What we change in GregTech

| Change | Where |
|---|---|
| An EMP cuts off its machines, generators, batteries and power substations for a while | see [Missiles](#missiles-missiles) |
| A charged energy shield absorbs 75% of a bullet's damage, 50% of a rocket's and 10% of a missile's, instead of everything | `data/fusionfactions/data_maps/damage_type/energy_shield_absorption.json` |
| Against our weapons, its suits protect like netherite, although they have more armor points | fixed; the same goes for every mod's armor |
| World accelerators don't speed up supply crates and missile blocks | block tag `data/fusionfactions/tags/block/not_accelerated.json` |
| Its chests, tanks, drums and taped crates drop with their contents when a missile hits them | block tag `data/fusionfactions/tags/block/missile_drops.json` |

### What GregTech changes for our recipes

With its default settings, GregTech also changes recipes of vanilla's that ours build on:

| Thing | Where it comes from now | Needed for | Setting that brings it back |
|---|---|---|---|
| TNT | GregTech's chemical reactor: toluene and sulfuric acid | all missiles but EMPs, guided rockets | `recipes.removeVanillaTNTRecipe: false` |
| Iron trapdoor, glass panes | Crafting table, with GregTech's plates and tools | silo hatch; solar panel, tactical helmet, handheld radar | `recipes.hardAdvancedIronRecipes: false`, `recipes.hardGlassRecipes: false` |

GregTech also leaves vanilla's storage blocks, such as blocks of iron, gold and coal, to its compressor (`recipes.disableManualCompression`). For redstone we have put the recipe at the crafting table back, in both directions, because the assembler takes a block of it.

### Settings worth a look

In the file `config/gtceu.yaml`. Restart the server after changing it.

| Option | Why |
|---|---|
| `tools.nanoSaber.nanoSaberDamageBoost` | A charged NanoSaber does 25 damage per hit (5 without the boost of 20). A diamond sword does 7, a sniper rifle 18. |
| `tools.nanoSaber.zombieSpawnWithSabers` | On hard difficulty, zombies can carry charged NanoSabers. `false` stops that. |
| `gameplay.universalHazards`, `gameplay.hazardsEnabled` | Dangerous materials make whoever carries them without protection ill. `universalHazards` counts other mods' items too, such as Mekanism's lead and uranium. |
| `machines.doesExplosionDamagesTerrain` | Machines explode when they get too much voltage, and the explosion breaks blocks. `false` spares the blocks. |
| `machines.harmlessActiveTransformers` | An active transformer that is broken while it works explodes, also when a missile breaks it. `true` stops that. |
| `machines.onlyOwnerGUI`, `machines.onlyOwnerBreak` | Leave them `false` if raiders are supposed to loot and break machines. |
| `compat.energy.enableFEConverters` | Off by default: GregTech's power runs our machines and Mekanism's, but not the other way around. |
| `worldgen.increaseDungeonLoot`, `worldgen.addLoot` | Chests in structures hold much more than in vanilla. |

### What players should know about it

- **After an EMP, multiblocks have to be switched on again.** They switch themselves off after about half a minute without power. Single machines go on by themselves. A machine controller cover that prevents power fails keeps a multiblock on.
- GregTech's cables give power to our blocks and Mekanism's, 4 FE for each EU. They fill the first block on the line before the next one gets anything, so give radars and interceptors a line of their own.
- Guns and ammo need nothing of GregTech's. Missiles, rockets, launchers, silos, radars and interceptors do (see [Machines and recipes](#machines-and-recipes)).
- When the controller of a power substation breaks, the energy in it is lost.

## Updating from 0.4.0

Back up the world first. This update changes a lot, and it is best to start a new world with it.

- **GregTech is required**, in exactly the build this version was made with (see [GregTech](#gregtech)). It changes the world generation and many vanilla recipes. If you keep your world, its ores are only found in land nobody has visited yet.
- **Mekanism is its authors' own build now**, 10.8.0.89 (see [Mekanism](#mekanism)). Replace the jar on the server and on every client; the one we built for 0.4.0 isn't accepted any more.
- **Empty every crusher and chemical mixer of ours before the update.** Both are gone. Placed ones turn into Mekanism's crusher and GregTech's LV mixer, but **what is in them is lost**.
- **Our ores and materials are gone, too.** GregTech and Mekanism have all of them. What is left of ours in a world turns into theirs by itself: bauxite, aluminum, silicon and wafers into GregTech's, niter into saltpeter, rare earth ore into monazite ore, batteries into LV lithium batteries, lithium dust and ingots into Mekanism's lithium dust.
- **Recipes changed.** Guns, their parts and ammo now only take things of vanilla's and Mekanism's: steel, a basic control circuit, gunpowder. Missiles, rockets, launchers, silos, radars and interceptors take plates, circuits and components of GregTech's (see [Machines and recipes](#machines-and-recipes)). Mekanism's recipes for gunpowder and lithium, which 0.4.0 had switched off, work again.
- **Datapacks:** the recipe types `fusionfactions:crushing` and `mixing` and the biome tags `fusionfactions:has_ore/…` don't exist any more.
- **New: warps, money and shops** (see [Warps](#warps-warps) and [Money and shops](#money-and-shops-shop)). There are none until you make some.
- **No armor protects better against our weapons than a full set of netherite**, whatever mod it comes from. Vanilla's armor never did, so nothing changes for it.
- **Every player can have a home of their own** besides their team's, with `/ff sethome` and `/ff home` (see [Homes of single players](#homes-of-single-players-playerhomes)). `[playerHomes] maxHomes = 0` turns them off.
- **`/ff home` now goes to the player's own home.** In 0.4.0 it went to the team's, which is `/ff team home`, or `/ff t home` for short. Tell your players; whoever has no home of their own yet is reminded by the command. Homes that teams have set stay where they are.
- The new sections `[playerHomes]`, `[warps]` and `[shop]` are added to your config file with their defaults. The options in `[teams]` stay as you set them and only count for the teams' homes.

## Updating from 0.3.1

Back up the world first. This update changes a lot.

- **Minecraft 26.4.1 and NeoForge 26.4.1.5-beta or newer** are needed on the server and on every client (0.3.1 ran on Minecraft 26.4). Players with 0.3.1 can't join.
- **Mekanism and GregTech are required**, in exactly the builds this version was made with (see [Mekanism](#mekanism) and [GregTech](#gregtech)). GregTech replaces Minecraft's ores in new land and changes many recipes, so it is best to start a new world.
- **If you keep your world, let Mekanism add its ores to the land that already exists before the first start.** Otherwise osmium, tin, lead, uranium and fluorite only generate in land that nobody has visited yet, and Mekanism's machines need all of them. Create the file `config/Mekanism/world.toml` with these two lines (Mekanism adds the rest at the start):

  ```toml
  enableRegeneration = true
  userWorldGenVersion = 1
  ```

  Every old chunk gets the ores when it is loaded the next time, once, with a line in the log. They replace natural stone, also where players used it in walls. If you do this later instead, land that was generated with Mekanism in the meantime gets the ores twice. GregTech's ores can't be added this way.
- **Empty every crusher and chemical mixer before the update.** Both are gone. Placed ones turn into Mekanism's crusher and GregTech's LV mixer, but **what is in them is lost**.
- **Our ores and materials are gone**, and what is left of them turns into GregTech's and Mekanism's. Nearly every recipe has changed. The section [Updating from 0.4.0](#updating-from-040) has the details of both.
- **Missiles hurt people now.** Up to 0.3.1 a missile that hit the block it was aimed at did next to no damage to anyone around it. If they are too strong for your server, lower `explosivePower`, `breachingPower` and `incendiaryPower`.
- **EMPs cut off all power** in their radius for a while, Mekanism's machines and generators included, and drain what players carry. `empDisableSeconds` counts for all of it now, not only for launchers, silos, radars and interceptors.
- **Freshly placed launchers, silos, radars and interceptors wait** before they work, so breaking and placing one no longer clears its cooldown.
- **Supply crates have to be held:** a team has to stand around a crate for 30 seconds, without enemies nearby, before it opens. `[supplyCrates] holdSeconds = 0` brings back crates that open at once.
- **Players can make their own teams** with `/ff team`, and each team can have a home that its members go to with `/ff team home` (see [Teams](#teams-teams)). If you or another mod manage the teams, set `[teams] playerTeams = false`. `[teams] maxHomes = 0` turns their homes off.
- **Every player can have a home of their own**, with `/ff sethome` and `/ff home` (see [Homes of single players](#homes-of-single-players-playerhomes)). `[playerHomes] maxHomes = 0` turns them off.
- **Nobody teleports out of a fight or near a supply drop**, neither with Mekanism's teleporters nor home (see [Fights and teleporting](#fights-and-teleporting-combat)).
- **New options** are added to your config file with their defaults: the sections `[teams]`, `[playerHomes]`, `[combat]`, `[warps]` and `[shop]`, `[supplyCrates] holdSeconds` and `holdRadius`, `[weapons] switchTicks` and `shieldDurabilityPerBullet`, `[missiles] startupSeconds`, `empGearDrainPercent`, `announceRaids`, `battleReports` and `radar.intruderRange`. The rocket launcher accepts upgrade parts now (`[weaponUpgrades.fields] rocket_launcher`).
- **Edits of `fusionfactions-synced.toml` apply as soon as you save the file.** Earlier guides asked for a restart.

## Updating from 0.3.0

- **Minecraft 26.4 and NeoForge 26.4.0.34-beta or newer** are needed on the server and on every client (0.3.0 ran on Minecraft 26.3 with NeoForge 26.3.0.86 or newer). Players with 0.3.0 can't join.
- **Interceptors are turrets now:** they fire bursts of rockets that can miss. Their options `cooldownTicks` and `damage` are gone; `hitChancePercent`, `rocketDamage`, `burstTicks` and `reloadTicks` are added with their defaults (see `[missiles]`). They need open sky above them: anything over them, glass included, keeps them from firing, and their menu says so.
- **Silos fire salvos:** existing silos keep working. They hold up to six missiles, count down before a launch, and while they are complete only breaching missiles break them.
- **Radars and interceptors work with nobody near:** missiles load the ones they concern. Ones placed before the update join in as soon as their chunk has been loaded once. Interceptors placed before 0.3.1 don't know who placed them: break and place them again to get their kill reports.

## Updating from 0.2.0

- **NeoForge 26.3.0.86 or newer** is needed, on the server and on every client (0.2.0 ran on 26.3.0.52-beta).
- **Power:** an existing config keeps `requirePower = false`. Set it to `true` to make launchers, silos, radars and the new machines need FE (see `[missiles]`). Interceptors always need FE now.
- **Interceptors need ammo:** every shot uses one interceptor rocket from its menu (right click it). Existing interceptors stay quiet until someone loads them.
- **Recipes moved into machines:** weapon parts (barrel, grip, fusion core), missiles and the missile blocks are built in the assembler; the old crafting recipes are gone. Players who had parts keep them.
- New config sections `[power]` and `[rocketLauncher]` are added with their defaults when the server first starts with 0.3.0.

## Config files

| File | What's in it | When changes apply |
|---|---|---|
| `config/fusionfactions-synced.toml` | Supply crates, teams, homes, warps, teleporting in fights, money, weapon stats, weapon upgrades, missiles, power and the rocket launcher | At once when you save the file. Connected players get the new values too. |
| `<world>/syncedconfig/fusionfactions-synced.toml` | Optional per-world copy of the file above; overrides it for that world | At once when you save the file. |
| `config/fusionfactions-startup.toml` | Heavy weapon recipes | Restart the server. Also applies to the whole server, not per world. |
| `<world>/fusionfactions/shops/<name>.json` | What a shop sells and buys (see [Money and shops](#money-and-shops-shop)) | With `/ff shop reload`. |

Every option is commented in the file itself. Delete a file (or a section) to get the defaults back. Take care when editing while the server runs: a file that can't be read, for example because of a missing quotation mark, is put aside as `.bak` and replaced with the defaults at once.

### Supply crates: `[supplyCrates]`

| Option | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Drop crates automatically on a timer. The admin commands work either way. |
| `intervalMinutes` | `90` | Minutes between automatic drops. |
| `minPlayersOnline` | `2` | The timer only runs while at least this many players are online. Downtime and empty hours don't count. |
| `zoneMode` | `SPAWN` | `SPAWN`: crates land within `zoneRadius` of the world spawn. `CENTER`: around `zoneCenterX` / `zoneCenterZ`. |
| `zoneCenterX`, `zoneCenterZ` | `0`, `0` | Zone center for `CENTER` mode. |
| `zoneRadius` | `250` | Crates land at most this many blocks from the center, on X and on Z (a square). |
| `countdownSeconds` | `60` | Time between the announcement and the crate starting to fall. |
| `despawnMinutes` | `30` | A landed crate that nobody empties disappears after this long, with its contents. |
| `holdSeconds` | `30` | How long one team has to stand around a landed crate, without enemies nearby, before anyone can open it. `0`: crates open at once. |
| `holdRadius` | `5` | How close to the crate they have to be, in blocks. |
| `announcePrecision` | `EXACT` | `EXACT` coordinates, `ROUNDED` to 50 blocks, or `DIRECTION` (compass direction and rough distance from spawn). |
| `dimension` | `minecraft:overworld` | Dimension crates drop in. Dimensions with a roof, like the Nether, get no crates. |
| `rarityWeights.common` / `.rare` / `.legendary` | `60` / `30` / `10` | Relative chance of each crate rarity. `0` disables a rarity. |

**Holding a crate:** a bar at the top of the screen shows everyone nearby who holds it and how long it still takes. An enemy in the circle stops the clock; if nobody is there it runs back, and if another team takes over it starts again. Players without a team hold it alone. Once a crate has been secured, anyone can open it. Players in creative mode can always open crates.

Crates are unbreakable until emptied or despawned. While a crate is falling or waiting, its chunk is kept loaded.

### Teams: `[teams]`

Radar alerts, reports, friendly fire and holding a crate all go by vanilla's teams, which only operators can create with `/team`. With `/ff team` (or `/fusionfactions team`) players do it themselves; the commands are [below](#commands-for-players). Teams made this way have friendly fire off and are ordinary vanilla teams, so `/team` works on them too.

| Option | Default | Meaning |
|---|---|---|
| `playerTeams` | `true` | Whether players can make, join and leave teams. |
| `maxMembers` | `0` | Most members a team can have. `0`: any number. |
| `maxHomes` | `1` | Most homes a team can have. `0`: no homes. |
| `homeWarmupSeconds` | `5` | How long players have to stand still before they go to their team's home. |
| `homeCooldownSeconds` | `60` | How long players have to wait after going there until they can do it again. |

A team that an operator made with `/team` has no leader. Its members can leave it, and a moderator can give it a leader with `/ff team appoint <team> <player>`.

**A team's home.** Its leader sets it with `/ff team sethome` where they stand, in any dimension, and the members go there with `/ff team home`. Moving or being hurt while they wait interrupts it, and so does everything that keeps players from teleporting (see `[combat]` below). A home can't be set close to another team's radar (`[missiles] radar.intruderRange`), so a radar also keeps raiders from putting their home into a base. A home that was set while no radar was there stays. If the place is blocked later, the command says so until it is free again or the leader sets the home anew.

To give teams more homes, raise `maxHomes`. They then have names, for example `/ff team sethome outpost` and `/ff team home outpost`; the first one is called `base` if its leader gave it no name. If you lower the number again, a team that has too many can't go home until its leader has removed some.

### Homes of single players: `[playerHomes]`

Every player can also have a home of their own, with or without a team: `/ff sethome` where they stand, `/ff home` to go there and `/ff delhome` to remove it. What is said about a team's home above counts for it too, also the names if there can be more than one. Nobody else can go there or sees where it is. It stays when the player dies or leaves their team.

| Option | Default | Meaning |
|---|---|---|
| `maxHomes` | `1` | Most homes every player can have. `0`: no homes of their own. |
| `homeWarmupSeconds` | `5` | How long players have to stand still before they go to a home of their own. |
| `homeCooldownSeconds` | `60` | How long players have to wait after going there until they can do it again. The wait for their team's home is separate. |

### Warps: `[warps]`

Warps are places that every player can go to, such as a hub or a marketplace. A moderator stands there, looks the way players shall look when they arrive, and enters `/ff setwarp hub`. From then on `/warp hub` takes everyone there, and `/warp` lists all warps to click on. `/ff delwarp hub` removes one, and `/ff setwarp hub` somewhere else moves it. There can be any number of them, in any dimension.

The same rules count as for going home: players stand still for a moment, being hurt interrupts it, and nobody leaves a fight or a supply drop this way (see `[combat]` below). If another mod has a command `/warp` as well, that one stays, and ours is `/ff warp`.

| Option | Default | Meaning |
|---|---|---|
| `warpWarmupSeconds` | `5` | How long players have to stand still before they go to a warp. |
| `warpCooldownSeconds` | `10` | How long players have to wait after going to a warp until they can go to the next one. |

### Fights and teleporting: `[combat]`

This is about Mekanism's teleporters (the block, the portable one and the Meka-Tool's Teleportation Unit), about going home with `/ff home` or `/ff team home`, and about warps. Ender pearls and other mods' commands, such as a `/home` of their own, aren't affected, nor are players in creative mode.

| Option | Default | Meaning |
|---|---|---|
| `teleportLockSeconds` | `15` | How long players can't teleport after they hurt another player or were hurt by one. `0`: off. |
| `crateTeleportRadius` | `64` | Nobody can teleport from or to within this many blocks of a supply drop, from its announcement until the crate is gone. `0`: off. |

### Money and shops: `[shop]`

Every player has an account. Money comes onto it when they sell something in a shop, when another player pays them (`/ff pay`) and when you give them some, for example as a prize:

- `/ff money give Alex 500` gives one player 500, also when they aren't online.
- `/ff money give @a[team=red] 500` gives 500 to every member of the team red who is online. Command blocks can do this, too.

| Option | Default | Meaning |
|---|---|---|
| `moneyFormat` | `"%s Credits"` | How amounts are written. `%s` is the number, for example `"$%s"`. |
| `startingMoney` | `0` | What every player has at the beginning. |

**Making a shop:**

1. `/ff shop create market Marketplace` makes a shop. `market` is its name in commands, `Marketplace` the title that players see.
2. `/ff shop terminal market` gives you a terminal for it. Place it wherever players should trade, as many as you like. Players can't break terminals, and nothing blows them up or moves them.
3. Right click the terminal and then the pencil at the top right. Click an item in your inventory, or drag one from JEI into the green display. Enter how many items the offer is about, what players pay for them and what players get for them, and press **Add**. Leave a price empty if the shop doesn't sell the item, or doesn't buy it.

Choose an offer in the list to change, move or remove it. Every change counts at once, also for players who have the shop open.

**As a file:** a shop with many offers is quicker to write. Each one is a file in the folder `fusionfactions/shops` of the world, here `market.json`:

```json
{
  "title": "Marketplace",
  "offers": [
    { "item": "minecraft:diamond", "buy": 950, "sell": 300 },
    { "item": { "id": "minecraft:iron_ingot", "count": 16 }, "buy": 40, "sell": 12 },
    { "item": "gtceu:lv_machine_hull", "buy": 1200 }
  ]
}
```

`buy` is what players pay, `sell` is what they get. `/ff shop reload` reads all files again and tells you what is wrong in them. An offer with a mistake is left out but stays in its file, and a file that can't be read at all isn't touched. To take your shops along to a new world, copy the folder.

**Good to know:**

- **Shops never run out**, neither of goods nor of money. What players can farm without end is money without end, so pay little for it, or nothing.
- The server warns you if a shop sells something for less than a shop pays for it. It doesn't notice if players can buy ingredients, craft something and sell it for more.
- Shops only buy exactly what the offer shows. A used or enchanted tool isn't the same as a new one.
- Terminals work for everyone within the server's spawn protection too, where only operators can use other blocks.
- Every trade and every payment is in the server's log.

### Weapon stats: `[weapons]`

Two options count for all guns:

| Option | Default | Meaning |
|---|---|---|
| `switchTicks` | `8` | Ticks after a shot before a different kind of gun can fire (20 ticks = 1 s). Guns of the same kind share the pause between their shots, so a hotbar full of shotguns fires no faster than one. |
| `shieldDurabilityPerBullet` | `5` | Durability every bullet costs the shield that stops it, at least. A new shield has 336. With `0`, a shield stops small bullets forever, as in vanilla. |

Every weapon has its own section, `[weapons.pistol]`, `[weapons.auto_pistol]`, `[weapons.smg]`, `[weapons.shotgun]`, `[weapons.sniper_rifle]`, `[weapons.gatling_gun]` and `[weapons.rocket_launcher]`, with these options. Upgrade parts change the values further (see `[weaponUpgrades]`).

| Option | Meaning |
|---|---|
| `damage` | Damage of each pellet that hits, in health points (20 = a full health bar), before armor. Headshots do 1.5×. For the rocket launcher: the damage at the centre of the rocket's blast. |
| `pellets` | Pellets per shot, each with the full damage. |
| `magazineSize` | Rounds in a full magazine. New weapons come with a full magazine of this size. |
| `fireIntervalTicks` | Ticks between two shots, at least (20 ticks = 1 s). |
| `automatic` | `true`: keeps firing while the trigger is held. `false`: one shot per click. |
| `spinUpTicks` | Ticks the trigger has to be held before the first shot (the gatling's barrels). `0` = none. |
| `reloadTicksPerRound` | Ticks to load one round; weapons reload one round at a time. |
| `ammoPerRound` | Ammo items (rockets for the rocket launcher) used per round loaded. `0` makes reloading free. |
| `spreadDegrees` | How far each pellet may stray from the crosshair when firing from the hip, in degrees. |
| `aimSpreadPercent` | Spread while aiming down sights, in percent of the hip-fire spread. |
| `aimZoom` | Zoom while aiming down sights without a sight part (`1.1` = 1.1×). Not on the sniper rifle, whose scope has fixed 3× / 6×. |
| `recoilDegrees` | How far each shot kicks the view up. |
| `bulletSpeed`, `bulletLifetimeTicks` | Bullet speed in blocks per tick, and how long a bullet flies if it hits nothing. Speed × lifetime is the reach. |
| `rocketSpeed`, `rocketLifetimeTicks` | The same for the rocket launcher's rockets. The rocket turn rate (`[rocketLauncher] turnDegrees`) is tuned to the default speed. |
| `knockback` | Knockback of each pellet that hits (a sword hit is 0.4). |
| `armorPiercingPercent` | Share of the target's armor that bullets ignore. Protection enchantments still count in full. Against our weapons, armor counts for no more than 20 armor points and 12 toughness, a full set of netherite. |
| `hearingRange` | Blocks within which other players hear a shot. |

The rocket launcher has no `pellets`, `automatic`, `spinUpTicks`, spread, `knockback` or `armorPiercingPercent`: its rocket flies where the launcher points and its blast is an explosion.

Defaults:

| Weapon | Damage | Pellets | Magazine | Ticks between shots | Auto | Spin-up | Reload (ticks/round) | Ammo/round | Spread | Aimed spread | Recoil | Speed | Lifetime (ticks) | Knockback | Piercing | Hearing range |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Pistol | 6 | 1 | 12 | 4 | no | 0 | 5 | 1 | 1° | 50% | 3° | 4 | 50 | 0.4 | 30% | 48 |
| Auto pistol | 4 | 1 | 20 | 3 | yes | 0 | 3 | 1 | 2.5° | 50% | 1.5° | 4 | 40 | 0.25 | 30% | 48 |
| SMG | 3.5 | 1 | 30 | 2 | yes | 0 | 3 | 1 | 3° | 50% | 1° | 4 | 30 | 0.15 | 30% | 48 |
| Shotgun | 2.5 | 8 | 6 | 16 | no | 0 | 10 | 2 | 6° | 50% | 10° | 3.5 | 12 | 0.2 | 30% | 48 |
| Sniper rifle | 18 | 1 | 5 | 30 | no | 0 | 20 | 2 | 4° | 0% | 12° | 8 | 40 | 0.8 | 50% | 96 |
| Gatling gun | 2.5 | 1 | 120 | 1 | yes | 20 | 1 | 1 | 3.5° | 50% | 0.4° | 4 | 40 | 0.05 | 30% | 48 |
| Rocket launcher | 16 | – | 1 | 20 | – | – | 60 | 1 | – | – | 8° | 1.5 | 200 | – | – | 64 |

`aimZoom` is `1.1` for every weapon that has it.

### Weapon upgrades: `[weaponUpgrades]`

`[weaponUpgrades.tiers]` sets the effect of tiers I, II and III of each upgrade type, as a list of three numbers:

| Type | Default | Unit |
|---|---|---|
| `penetration` | `[10, 20, 30]` | Extra armor piercing, percentage points (max 100%) |
| `magazine` | `[20, 40, 60]` | Extra rounds, percent of the magazine |
| `noise` | `[25, 50, 75]` | Shorter hearing range of shots, percent |
| `recoil` | `[20, 35, 50]` | Less recoil, percent |
| `reload` | `[15, 30, 45]` | Less reload time per round, percent |
| `accuracy` | `[20, 35, 50]` | Less spread, percent |
| `range` | `[15, 30, 50]` | Faster bullets (so more range, less drop), percent |
| `sight` | `[25, 50, 100]` | Extra zoom while aiming, percent (25 = 1.25×) |

Reductions are capped at 95%.

`[weaponUpgrades.fields]` lists, per weapon, which upgrade types it accepts: these are the open fields around it in the weapon workbench. Remove a type to disallow it. A part that is already installed stays on the weapon, shows "no effect on this server" and can still be taken out.

**Updating from an older version:** a config written by an older version keeps its old field lists. When a version adds a new upgrade type, add it to the lists yourself, or delete the `[weaponUpgrades.fields]` section to get the new defaults.

### Missiles: `[missiles]`

New in 0.2.0. A config file from 0.1.0 gets this section with its defaults when the server first starts with 0.2.0.

| Option | Default | Meaning |
|---|---|---|
| `raidWindows` | `[]` | When missiles can be launched. Entries like `"SAT 18:00-23:00"`, `"MON-FRI 20:00-22:00"`, `"SAT,SUN 14:00-02:00"` or `"DAILY 20:00-22:00"`. An end before the start runs past midnight. Empty: any time. Missiles already in the air still land. |
| `raidTimeZone` | `""` | Time zone for the raid windows, e.g. `Europe/Berlin`. Empty: the server's time zone. |
| `announceRaids` | `true` | Tell everyone when raids open and close, and ten minutes before. |
| `battleReports` | `true` | Tell both sides what an attack has done once it is over (see below). |
| `requirePower` | `true` | Whether launchers, silos, radars and machines need FE, from our generators or any other mod's. Interceptors always need it. **A config file from 0.2.0 keeps `false`**: set it to `true` by hand to make power matter. |
| `range` | `[500, 1000, 2000]` | Maximum distance to the target for missile tiers I, II and III, in blocks. |
| `minRange` | `64` | Minimum distance to the target, in blocks. |
| `flightSpeed` | `25.0` | Blocks per second on the way to the target. Flight time is this plus a 3 s climb and a 4 s descent. |
| `launcherCooldownSeconds` | `60` | Time a launcher needs between launches, and after it was placed. |
| `launchEnergy` | `[50000, 100000, 200000]` | FE per launch by tier, if `requirePower` is on. |
| `designatorRange` | `256` | How far away the target designator can mark a block. |
| `hardBlockResistance` | `600.0` | Blocks with at least this blast resistance (obsidian is 1200) stop missile blasts. |
| `explosivePower` | `[6, 9, 12]` | Blast power of explosive missiles by tier (TNT is 4). |
| `siloCooldownSeconds` | `120` | Time a missile silo needs after a salvo, and after its controller was placed. |
| `startupSeconds` | `30` | Time a radar or interceptor needs to start up after a player has placed it. Blocks placed in creative mode work at once. |
| `siloCountdownSeconds` | `5` | How long a silo counts down, with an alarm and its doors opening, before its first missile leaves. |
| `siloSalvoTicks` | `20` | Ticks (20 = 1 s) between two missiles of a silo's salvo. |
| `breachingPower` | `[4, 5, 6]` | Blast power of breaching missiles by tier. They also break hard blocks like obsidian. |
| `empRadius` | `[8, 12, 16]` | Radius in which EMP missiles cut off all power, by tier. |
| `empDisableSeconds` | `[30, 60, 90]` | How long everything of ours, of Mekanism and of GregTech in that radius stays without power, by tier. |
| `empGearDrainPercent` | `[25, 50, 75]` | How much of its charge everything loses that players in the radius wear and carry, by tier, in percent. |
| `incendiaryPower` | `[2, 3, 4]` | Blast power of incendiary missiles by tier. |
| `incendiaryFireRadius` | `[6, 8, 10]` | Radius incendiary missiles set on fire, by tier. |
| `missileHealth` | `[10, 20, 40]` | Health of a missile on its way down, by tier. Bullets and interceptors damage it. |
| `radar.range` | `256` | How far a radar sees missiles (horizontal). |
| `radar.intruderRange` | `64` | How far a radar notices players who aren't on its owner's team (horizontal). They can't set a home there, either. `0`: off. |
| `radar.launchAreaSize` | `100` | Half the size of the square a radar reports as the launch area. |
| `radar.energyPerTick` | `20` | FE a radar uses per tick, if `requirePower` is on. |
| `interceptor.range` | `96` | How far an interceptor reaches. It needs open sky above it and a clear line of sight. |
| `interceptor.hitChancePercent` | `50` | How likely each interceptor rocket is to hit. `100`: they never miss. |
| `interceptor.rocketDamage` | `10.0` | Damage of a rocket that hits. Compare with `missileHealth`: by default it takes 1, 2 or 4 hits. |
| `interceptor.burstTicks` | `6` | Ticks between two rockets of a burst. An interceptor has four launch tubes. |
| `interceptor.reloadTicks` | `40` | Ticks an interceptor needs to load one of its tubes. |
| `interceptor.energyPerShot` | `10000` | FE per interceptor rocket. Interceptors always need it, and one interceptor rocket per shot. |

Missile blasts break blocks without dropping them. Containers and the machines of Mekanism and GregTech spill their contents; items that lie on the ground survive the blast, but not fire. Storage blocks in the block tag `fusionfactions:missile_drops` drop as an item with everything in them: shulker boxes, Mekanism's bins, tanks, energy cubes, personal chests and barrels, cardboard boxes and QIO drive arrays, and GregTech's chests, tanks, drums and taped crates by default. If you use another storage mod, add its blocks with a datapack at `data/fusionfactions/tags/block/missile_drops.json`, or missiles may delete what is in them.

Blocks in the block tag `fusionfactions:missile_immune` never break (bedrock, barriers, portals, command blocks and supply crates by default). Add your own with a datapack at `data/fusionfactions/tags/block/missile_immune.json`. Protection and claim mods that stop explosions also stop missiles, EMPs included.

**EMP missiles** break nothing. They empty every block of ours, of Mekanism and of GregTech in their radius that holds energy, and no energy gets in or out of these blocks until `empDisableSeconds` are over, also if they are broken and placed again. An induction matrix and a power substation keep their store but give nothing for that time. A GregTech multiblock whose energy hatches are outside the radius goes on. Blocks of other mods lose the FE they hold, once. **Lead** between the impact and a block, or a player, keeps the EMP out: any mod's block of lead, or whatever you put into the block tag `fusionfactions:emp_shielding`. A server restart ends the blackout for Mekanism's and GregTech's blocks, not for ours.

Tier III missiles only come from legendary supply crates and need a **missile silo**: a 3×3 shaft, 4 blocks deep. Bottom layer: 9 silo casing. The two layers above: 8 casing around an empty middle. Top layer: 8 casing around a silo hatch. Replace any one casing of the three upper layers with the silo controller. The sky above the hatch must be open. In game, place the controller first and hold a silo block: outlines show where the others go. Right click on any block of the finished silo opens its menu.

A silo holds six missiles of any tier and fires all of them one after another, in the order of its slots, after a countdown that the launch button can also stop. A finished silo's blocks stand up to explosions like obsidian; only breaching missiles (and pickaxes) break them.

**Counterplay.** A radar alerts the team of the player who placed it (their vanilla `/team`, or just them without one) about every missile that enters its range, with a launch area that contains the launch spot. It gives a redstone signal while it sees missiles. Interceptors turn towards missiles coming down near them and fire rockets that may miss, so a tier I or II missile rarely gets past one, but a tier III missile and a silo's salvo take several. They report their kills to the team of the player who placed them. Players can shoot missiles down with weapons, too.

Shortly before a missile comes down, interceptors that can't fire at it (no rockets, no power, something above them, an EMP) tell their team so. A radar also reports players of other teams nearby, with distance and direction but without a name. Invisible players and those in creative mode go unnoticed.

**Battle reports.** 15 seconds after the last missile of an attack, both sides read in the chat who fired what, how many missiles hit, what broke and who was hurt. The defenders are the teams whose radars or interceptors reach the place, and the teams of players who were hurt. Those who aren't online get the report when they join, up to five of them and for up to 14 days. **A base without a radar or an interceptor gets no report** if nobody was hurt, because the server can't know whose it is.

Missiles in flight are saved with the world and keep flying after a restart. Their launch and target areas are kept loaded, and so are the radars and interceptors they concern, so all of it works with nobody nearby.

### Power: `[power]`

New in 0.3.0. Generators, cables and the charging station.

| Option | Default | Meaning |
|---|---|---|
| `generatorOutput` | `40` | FE per tick a combustion generator makes while it burns. Fuel lasts as long as in a furnace. |
| `solarOutput` | `8` | FE per tick a solar panel makes under open sky by day. Half in rain, nothing at night. |
| `cableThroughput` | `2000` | FE per tick one network of connected cables carries in total. |
| `chargingRate` | `500` | FE per tick the charging station puts into the item in its slot. |

### Rocket launcher: `[rocketLauncher]`

New in 0.3.0. How the rocket launcher locks on, how its rockets steer and what the handheld radar uses. The launcher's own numbers (16 damage at the blast's centre, one rocket per load, 3 s reload, rockets at 1.5 blocks per tick for 10 s) are in `[weapons.rocket_launcher]` like every weapon's.

| Option | Default | Meaning |
|---|---|---|
| `lockTicks` | `30` | Ticks (20 = 1 s) a player has to stay near the crosshair while aiming before the launcher locks on. |
| `lockGraceTicks` | `10` | Ticks the target may leave the crosshair or go behind cover before the lock is lost. |
| `lockRange` | `96` | Blocks within which the launcher can lock on. The range upgrade raises it. |
| `lockConeDegrees` | `5.0` | How far from the crosshair a player may be and still count as aimed at. |
| `turnDegrees` | `6.0` | How far a guided rocket can turn per tick. Lower makes it easier to dodge. |
| `blastRadius` | `3.0` | Blocks over which a rocket's damage falls off to nothing. Rockets never break blocks. |
| `radarDrain` | `10` | FE per tick a handheld radar uses while held. |

### Machines and recipes

All raw materials come from GregTech and Mekanism; our mod has no ores of its own. Two machines of ours build what is ours: the **circuit fabricator** makes the three chips, the **assembler** makes missiles, rockets, the missile blocks and the weapons' parts (barrel, grip, fusion core). Both can be set to one recipe with the button in their menu. Then they build only that, and hoppers and pipes bring only what it needs. Without a choice they build whatever fits, so with pipes a machine that runs out of one ingredient may turn the rest into something else.

Fights can start on the first evening, raids take industry. This is how far a team has to be:

| To make | A team needs |
|---|---|
| Guns, their parts, ammo, the weapon workbench, our two machines | Nothing of GregTech's: steel and basic control circuits from Mekanism's first machines, gunpowder |
| Tier I missiles, rockets, interceptor rockets, the target designator | GregTech's **LV** age: steel plates and frames, LV circuits, emitters and batteries, a mixer, an electrolyzer and a chemical reactor for fuel and TNT |
| Missile launcher, radar, interceptor, silo casing and hatch, tier II missiles, tactical helmet, handheld radar | **MV:** aluminium plates, for which GregTech needs an electric blast furnace, and MV circuits |
| Silo controller | **HV:** an HV circuit |

| Material | Made in | From |
|---|---|---|
| Rocket fuel (2) | GregTech's mixer | 1 aluminium dust, 2 saltpeter dust |
| Composite fuel, for tier II missiles | Mekanism's pressurized reaction chamber | Rocket fuel, 100 mB ethene, 100 mB oxygen |
| Basic chip | Circuit fabricator | GregTech's LV circuit, Mekanism's basic control circuit, copper |
| Advanced chip | Circuit fabricator | Basic chip, MV circuit, advanced control circuit, rare earth dust |
| Military chip | Circuit fabricator | Advanced chip, HV circuit, elite control circuit, 2 lithium dust |
| Airframe | Assembler | 4 steel plates, steel frame |

JEI shows every way to get GregTech's materials. The easy ones: aluminium dust comes from sapphire dust in an electrolyzer, saltpeter from an ore in the Nether or andesite dust in a centrifuge, rare earth from monazite (an ore in the Nether) in an electrolyzer. Mekanism makes lithium dust from salt water.

All of ours are datapack recipes: `fusionfactions:fabricating` and `assembling` for our machines, GregTech's type `gtceu:mixer` and Mekanism's `mekanism:reaction` for the two fuels. Replace or add them with a datapack in `data/<namespace>/recipe/`, for example:

```json
{
  "type": "fusionfactions:assembling",
  "inputs": [
    { "ingredient": "#c:plates/steel", "count": 4 },
    { "ingredient": "#c:frames/steel", "count": 1 }
  ],
  "result": { "id": "fusionfactions:airframe" },
  "ticks": 100,
  "energy_per_tick": 40
}
```

A recipe matches when the machine's input slots hold at least its inputs and nothing else. `ticks` and `energy_per_tick` are optional (each machine has a default).

### Heavy weapon recipes: `fusionfactions-startup.toml`

`heavyWeaponRecipes = false` (default): the sniper rifle and gatling gun can't be crafted and only come from supply crates. Set it to `true` to enable their recipes.

## Crate loot

Each rarity has a loot table: `fusionfactions:supply_crate/common`, `/rare` and `/legendary`. To change what crates hold, override them in a datapack at `data/fusionfactions/loot_table/supply_crate/<rarity>.json`. The default tables are a good starting point; they're in the mod jar at the same path.

Default contents:

| Rarity | Always | Chances |
|---|---|---|
| Common | 16–32 ammo, 1–2 stacks of weapon parts, 1–2 tier I upgrades | 50%: pistol or auto pistol |
| Rare | 32–48 ammo, 2–3 stacks of weapon parts, 1–2 tier II upgrades | 50%: an extra tier I upgrade. 70%: SMG, shotgun or auto pistol |
| Legendary | 48–64 ammo, 1–2 tier III upgrades, 1–2 tier II upgrades | 50%: sniper rifle or gatling gun. 33%: SMG or shotgun. 25%: a tier III missile. 25%: the rocket launcher with 4–8 rockets |

Weapons in crates come loaded.

## Commands for players

Every command also works with `/fusionfactions` instead of `/ff`, and `team` can be shortened to `t`: `/ff t home`. `/ff warp` also works as `/warp`, unless another mod has a command of that name.

| Command | What it does |
|---|---|
| `/ff status` | When the next supply crate comes, where one is now, and whether raids are open. |
| `/ff home` | Takes you to your own home, once you have stood still for five seconds. |
| `/ff sethome`, `/ff delhome` | Makes the place where you stand your own home, or removes it. |
| `/ff warp` | Lists the server's warps, to click on. |
| `/ff warp <name>` | Takes you to a warp, the same way as home. |
| `/ff money` | How much money you have. |
| `/ff pay <player> <amount>` | Gives a player who is online some of your money. |
| `/ff team create <name> [<color>]` | Founds a team, with you as its leader. |
| `/ff team invite <player>` | Invites a player (leader). They have five minutes to accept, with a click in the chat or `/ff team join <team>`. |
| `/ff team leave` | Leaves your team. If the leader leaves, another member takes their place. |
| `/ff team home` | Takes you to your team's home, the same way as to your own. |
| `/ff team sethome`, `delhome` | Makes the place where you stand your team's home, or removes it (leader). |
| `/ff team kick <player>`, `leader <player>`, `color <color>`, `disband` | For the leader. |
| `/ff team info [<team>]`, `/ff team list` | Who is in a team, and which teams there are. For your own team also where its home is. |

If the server allows more than one home, put its name behind `home`, `sethome` and `delhome`. `/tm <message>` is vanilla's team chat.

## Moderator commands

For operators (permission level 2) and for moderators. **Moderators** can use these commands, but none of vanilla's operator commands. An admin (permission level 3) appoints them with `/ff moderator add <player>`; `remove <player>` and `list` do the rest. With a permission mod, give them the permission `fusionfactions.moderate` instead.

| Command | What it does |
|---|---|
| `/ff raid close [<minutes>]` | Stops raids at once, for that long or until you change it. Missiles in the air still land, and a silo finishes a salvo it has begun. |
| `/ff raid open [<minutes>]` | Opens raids at once, whatever the raid windows say. |
| `/ff raid auto` | Back to the raid windows. |
| `/ff goto <dimension> <x> <y> <z>` | Takes you to a place. Click on the coordinates in a list of drops or missiles, then press Enter. |
| `/ff setwarp <name>`, `/ff delwarp <name>` | Makes the place where you stand a warp, or removes one. |
| `/ff team appoint <team> <player>` | Makes a member the leader of a team. |
| `/ff team info <team>` | Also shows you where the team's home is. |
| `/ff drop now` | Drops a crate of a random rarity at a random spot in the zone, after the countdown. |
| `/ff drop now <common\|rare\|legendary\|random> [<x> <z>]` | Same, with a chosen rarity and, optionally, a position. |
| `/ff drop next` | Shows when the next automatic drop is due. |
| `/ff drop list` | Lists active crates. |
| `/ff drop clear` | Removes all active crates (their contents are deleted). |
| `/ff missile launch <type> <tier> <x> <z> [<from x> <from z>]` | Launches a missile at the surface of a column, from another column or from where you are. Ignores raid windows, range and power. |
| `/ff missile list` | Lists missiles in flight with their target and time to impact. |
| `/ff missile clear [<id>]` | Removes all missiles in flight, or one, without detonating them. |

## Commands for money and shops

For operators (permission level 2), command blocks and the console. **Moderators can't use them**, because with money or a shop of their own they could give themselves anything. With a permission mod, whoever has the permission `fusionfactions.economy` can. The same people see the pencil in a shop.

| Command | What it does |
|---|---|
| `/ff money give <players> <amount>` | Gives them money. They are told, and so are the other operators. |
| `/ff money take <players> <amount>`, `set <players> <amount>` | Takes money away, or sets how much they have. |
| `/ff money show <players>` | How much money they have. |
| `/ff shop create <name> [<title>]` | Makes a shop. Names have small letters, digits, `_` and `-`. |
| `/ff shop title <name> <title>` | Changes the title that players see. |
| `/ff shop terminal <name> [<players>]` | Gives you, or these players, a terminal for the shop. |
| `/ff shop open <name> [<players>]` | Opens the shop for you, or for these players, without a terminal: in a command block behind a button, for example. |
| `/ff shop delete <name>` | Removes a shop. Its terminals stay, but open nothing. |
| `/ff shop list` | Lists all shops. |
| `/ff shop reload` | Reads the shops' files again. |

## Things players should know

- **Left click** fires, **right click** (hold) aims down sights, **R** reloads, **Z** or the mouse wheel switches the sniper's zoom while scoped. Keys can be changed under Controls → Fusion Factions.
- With a gun in hand, left click doesn't hit or break blocks. Guns don't fire while you hold up a shield or eat.
- Shields stop bullets, but every bullet wears them down: a new one holds off a gatling gun for about three seconds.
- Supply crates open once your team has stood around them for 30 seconds without enemies nearby. The bar at the top of the screen shows how long it still takes.
- You can have a home of your own: set it with `/ff sethome`, and `/ff home` takes you there after five seconds of standing still. Your team can have one too: its leader sets it with `/ff team sethome`, and `/ff team home` takes you there.
- `/warp` shows where else you can go, for example to a hub or a marketplace, if the server has such places.
- For 15 seconds after a fight, and close to a supply drop, you can't go home or to a warp, nor do Mekanism's teleporters work.
- Money: `/ff money` shows how much you have. You get it for what you sell, from other players, and from operators, for example as a prize. Shops open with a right click on a shop terminal. Choose something on the left to buy it, or click an item in your inventory to see what the shop pays for it. It buys only new things, nothing used or enchanted.
- Weapon damage counts as the shooter's attack, so vanilla team friendly-fire settings and PvP-protection mods apply. With friendly fire off, bullets fly through team mates. The rocket launcher never locks on to team mates.
- Missiles: mark a target with the target designator (right click a block, up to 256 blocks away), put it and a missile into a missile launcher under open sky, and press Launch. Anyone can use any launcher. Explosive missiles blow craters, breaching missiles also break obsidian, EMP missiles cut off all power around them for 30 to 90 seconds and take part of the charge of what people there wear and carry (blocks of lead keep that out), incendiary missiles set fires.
- Power: combustion generators burn anything a furnace burns, solar panels work by day. FE cables carry the power to launchers, radars, interceptors and machines, split evenly between them. GregTech's cables and any mod's FE cables work too.
- Production: for guns, steel and basic control circuits from Mekanism are enough. The assembler makes their parts, and ammo is copper, gunpowder and redstone at a crafting table. For missiles you need GregTech as well. Its mixer makes rocket fuel (aluminium dust with saltpeter, which also burns well in generators), the circuit fabricator the three chips from circuits of both mods, and the assembler airframes, missile blocks and missiles. Choose a recipe in the menu of these two if pipes feed them. Tier II missiles burn composite fuel from Mekanism's pressurized reaction chamber.
- Rocket launcher (from legendary crates): hold right click on a player to lock on (a tone, then brackets that close in and turn red), then left click. The rocket homes on them but turns slowly, so a sharp dodge or cover can beat it. It hurts players and mobs, never blocks. Rockets are its ammo, built in the assembler.
- Lock warnings: only a tactical helmet with a threat-warning implant (installed at the weapon workbench, like an upgrade part) or a charged handheld radar held in either hand warns you that someone is locking on, has locked on, or that a rocket is coming, with tones and an arrow pointing at the threat. The radar is charged at the charging station. A MekaSuit's helmet does the same with a Threat Warning Unit, built in the assembler from the implant and a module base, as long as the suit has power. GregTech's suits have no such unit; their wearers can hold the radar. Without the gear, all you get is the rocket's sound and smoke.
- Defense: a radar alerts your `/team` in chat when a missile comes into its range, with the area it was launched from; its dish stops turning while it is shut down. Interceptors shoot down missiles coming down near them, one interceptor rocket per shot (built in the assembler; load them in the interceptor's menu or with a hopper), and a missile on its way down can be shot with any weapon.
