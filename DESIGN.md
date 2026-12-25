# Fusion Factions — Design Document

> **Mod ID:** `fusionfactions` · **Package:** `com.cornspies.fusionfactions` · **License:** MIT
> **Status:** Phase 1 released as v0.1.0; Phase 2 released as v0.2.0; Phase 3 released as v0.3.0; v0.3.1 released (M16, weapon config/pellets/sounds, Minecraft 26.4); v0.4.0 released (M17 Mekanism and fixes, M18 teams, raids and fair fights), not playtested yet; v0.5.0 released (homes of single players, M19 GregTech, M20 materials, warps, money and shops), not playtested yet · **Last updated:** 2026-12-25
> **Audience:** the project owner and the coding agent (Claude Code). Read together with `CLAUDE.md`.

---

## 0. How to use this document

| Section | What it means for the agent |
|---|---|
| §2 Decided | Fixed. Do not change without the owner's approval. |
| §3 Technical baseline | Agreed during planning. Treat as decided unless the owner overrides it. |
| §4–§6d Feature specs | What to build. Anything marked *(OD-xx)* depends on an open decision. |
| §7 Open decisions | **Do not decide these silently.** If an open decision blocks the current task, ask the owner. If it doesn't block, implement the listed recommendation as a default (behind a constant or config option) and record it in §10. |
| §9 Technical notes | Facts about Minecraft 26.x / NeoForge that may be newer than the agent's training data. |
| §10 Decision log | Append a row whenever something gets decided. |

---

## 1. Vision

A NeoForge mod for a **faction server, where teams fight each other**:

- **Phase 1:** sci-fi "fusion" style firearms, and **supply crates** that fall from the sky at intervals, announced to the whole server, so teams converge and fight over the loot.
- **Phase 2:** a **missile launcher** for long-range raiding, designed to sit alongside Mekanism.
- **Phase 3:** **industry** (ores, power, machines, materials) that missiles and weapons are built from, and a guided **rocket launcher**.
- **Since M17, Mekanism is part of the game** (D81): its machines process our materials, and its power, machines and storage are what raids are about.
- **Since M19, so is GregTech** (D108), in our own port of it. Our mod has no ores and materials of its own any more: guns are built from Mekanism's, missiles and what belongs to them from GregTech's (D115, D116).
- **Since M20 there is an economy** (D119–D121): money, shops and warps, so that a server can have a marketplace and prizes for tournaments.

**Inspiration:** *Fusion Warfare* by TeamMonumental (Minecraft 1.7.10, last updated April 2016, GPLv2), <https://github.com/TeamMonumental/FusionWarfare>. We take the *feel* of its weapons and its falling supply crate. This is **not a port**: no code is copied and models are not reproduced 1:1. Appendix A summarizes what the original did, as reference only.

---

## 2. Decided

| ID | Decision | Notes |
|---|---|---|
| D1 | Purpose: faction / team-vs-team PvP server | Multiplayer and dedicated server first. |
| D2 | **Minecraft Java 26.4.1** (updated from 26.3 on 2026-12-19 and from 26.4 on 2026-12-22) | Newest version with JEI support; performance improvements; Mekanism has moved to a `26.4` branch. |
| D3 | **NeoForge** only | Mekanism is NeoForge-only. No Fabric or multi-loader setup. |
| D4 | **Java 25** | Required by Minecraft 26.1 and newer. |
| D5 | Fusion Warfare is **inspiration only** | No code copied. New textures and models in a similar style, not 1:1 copies. |
| D6 | **Phase 1 scope:** weapons in a similar style + falling, publicly announced supply crate | |
| D7 | **Phase 2 scope:** missile launcher | |
| D8 | Phase 2 is **partially based on Mekanism** | How deep the integration goes is OD-24. |
| D9 | Everything else from Fusion Warfare is **out of scope** | Machines, generators, reactors, cables and beacons, auras and turrets, team GUI, reinforced blocks, scuba gear, tools and armor, ore generation. Can be revisited later. **Amended by D60:** Phase 3 adds our own ores, machines, generators, cables and one helmet. |
| D10 | Name **Fusion Factions**, mod ID **`fusionfactions`**, Java package and group ID **`com.cornspies.fusionfactions`** | Was OD-01. |
| D11 | License: **MIT** | Was OD-02. |
| D12 | Crate schedule: **fixed interval** (default 90 min), only while at least `minPlayersOnline` players are online (default 2) | Was OD-15. Both values are config options. See §10 for how the player minimum is applied. |
| D13 | Crate claim: **instant open** in v1 | Was OD-16. **Replaced by D99:** crates have to be held. |
| D14 | Announcement precision: **exact coordinates** by default | Was OD-14. Configurable (`announcePrecision`). |
| D15 | **3 rarity tiers**: common / rare / legendary (blue / orange / red), weights 60 / 30 / 10 | Was OD-17. Weights are configurable. |
| D16 | Drop zone: random X/Z within **±250 blocks of world spawn** (square) | Was OD-18. Configurable. |
| D17 | Crates are **unbreakable and immovable** until emptied or despawned (default 30 min) | Was OD-20. |
| D18 | Crates drop in the **overworld only** | Was OD-21. The dimension is a config option. |
| D19 | Ballistics: **fast projectile entities** for all v1 weapons | Was OD-04. Revisit for the sniper. |
| D20 | Ammo: **one shared ammo item** for every weapon | Was OD-05. |
| D21 | Weapon damage **bypasses the hurt cooldown** (i-frames), via the `minecraft:bypasses_cooldown` damage-type tag on our damage type only | Was OD-07. Other damage keeps vanilla i-frames. Since D85 also for rockets. |
| D22 | Latency: **server authority plus a cosmetic client tracer** (muzzle flash, tracer, recoil) on the shooter's client | Was OD-12. **Amended by D76:** no muzzle flash or tracer any more; the client still plays the recoil and the fire sound right away. |
| D23 | v1 roster: **pistol, auto pistol, SMG, shotgun, sniper rifle, gatling gun** | Was OD-03. Rocket launcher and grenades later. |
| D24 | Damage is **rebalanced around vanilla armor, with partial armor piercing**: bullets ignore part of the armor | Was OD-06. Numbers are in §4.3 and §10. |
| D25 | **Headshots do bonus damage** | Was OD-11. Amended by D103 for swimming and gliding players. |
| D26 | Pistol, auto pistol, SMG and shotgun are **craftable**; the **sniper and gatling are crate-only** by default, with a config option to enable their recipes | Was OD-08. |
| D27 | Recipes use **vanilla items plus our own parts** (barrel, core, grip) | Was OD-09. |
| D28 | **Hip-fire** for all weapons; the **sniper has a zoom key** that cycles zoom levels | Was OD-10. Superseded by D38–D41. |
| D29 | **Static 3D item models** with a simple held pose, no animations, in v1 | Was OD-13. |
| D30 | Phase 1 adds **weapon modification**: a craftable **weapon workbench** with the weapon in a center field and **upgrade fields around it, depending on the weapon** | Owner idea, 2026-10-08. Spec in §4.5. |
| D31 | Upgrades are **tiered pure upgrades**: tiers **I / II / III**, each improves one stat with no downside | Higher tiers are rarer. |
| D32 | Upgrade types: **penetration, magazine size, noise, recoil, reload speed, accuracy, range**. **No damage upgrade** | Owner named the first four and picked the next three; damage was left out to keep time-to-kill readable. |
| D33 | Upgrade parts are **crate-only** | No recipes. The workbench itself is craftable. |
| D34 | Installed parts are **visible on the weapon model** | First and third person, so enemies can read a loadout. |
| D35 | Parts can be **removed at the workbench and are returned** intact. Installing is **free** apart from the part | |
| D36 | Weapon modification is the **new M4**, before crate loot and the v0.1.0 release (now M5) | So the crate loot (OD-19) includes parts from the start. |
| D37 | **Left click (attack) fires**; with a weapon in hand it no longer hits or mines | Owner, 2026-10-08. The client sends trigger pressed / released only. |
| D38 | **Every weapon aims down sights** while **right click is held**: the weapon moves to the middle of the view, the crosshair goes, the view zooms a little (1.1×) | Owner, 2026-10-08. Like first-person shooters. |
| D39 | **Aiming halves the spread and slows the player** (no sprinting). The **sniper is inaccurate from the hip** and only fully accurate when scoped | Owner, 2026-10-08. |
| D40 | **Sights are an upgrade field** on every weapon but the sniper, tiered: **I red dot (1.25×), II holographic (1.5×), III 2× optic**, each with its own reticle | Owner, 2026-10-08. |
| D41 | The **sniper scopes in** with right click; **zoom key and mouse wheel** switch 3× / 6× while scoped | Owner, 2026-10-08. |
| D42 | Aiming and controls are the **new M5**, before crate loot and the release (now M6) | Agent, following D36's reasoning: sights go into the crate loot. *Provisional.* |
| D43 | Supply crates hold **only mod items**: ammo, weapon parts, upgrade parts of the crate's tier, and weapons | Was OD-19. Contents in §5.6. |
| D44 | Heavy weapons (sniper, gatling) are a **chance in legendary crates**, not guaranteed | Owner, 2026-10-08. Default 50%. |
| D45 | **No claims-mod integration** in v0.1.0 | Was OD-22. Revisit later (OPAC remains the candidate). |
| D46 | **Raid windows**: missiles can only be launched during days and hours set in the config. An empty schedule means always | Was OD-23. Missiles already in the air still land; radars and interceptors always work. |
| D47 | **Soft Mekanism integration**: standard FE and common `c:` tags, no dependency. Deeper optional compat once Mekanism 10.8.0 for 26.x is out | Was OD-24. **Replaced by D81.** |
| D48 | **Four missile types**: explosive, breaching, EMP, incendiary, each in **tiers I / II / III** | Was OD-25. |
| D49 | Targets are set with a **designator item** | Was OD-26. Someone has to scout the target. |
| D50 | **Range by tier**, configurable (default 500 / 1000 / 2000 blocks) | Was OD-26. |
| D51 | **Blast resistance counts**: missiles are stronger than TNT, but obsidian-class blocks only break to breaching missiles. Bedrock and a configurable block tag never break | Was OD-27. Claim mods that block explosions keep working (§6.6). |
| D52 | Destroyed blocks **drop nothing**, but **containers spill their contents** | Was OD-27. No lag from item floods; raiding still pays. **Amended by D88.** |
| D53 | Counterplay: **launch cooldown**, **interceptor block**, missiles can be **shot down** with weapons, and a **radar block** instead of a plain warning | Was OD-28. |
| D54 | The **radar** sees every missile whose route enters its range, reports the launch spot as a **fixed-size area** (default ±100 blocks) that contains it, and alerts the **team of the player who placed it** | Owner, 2026-10-08. |
| D55 | **Missile launcher block** for tiers I–II, **missile silo multiblock** for tier III | Owner, 2026-10-08. |
| D56 | **Flight: up, then down.** The missile climbs out of the sky, flies "off-screen" for a time based on distance, then comes down on the target as an entity | Owner, 2026-10-08. Only the launch and target areas are loaded. |
| D57 | Missiles of **tier I–II are crafted**, **tier III comes only from legendary crates** | Owner, 2026-10-08. Matches the weapons. |
| D58 | **Anyone can use** a launcher, silo, radar or interceptor | Owner, 2026-10-08. Capturing an enemy launcher is part of the game. |
| D59 | Power: the blocks take **FE**, but `requirePower` is **off by default** until the server has a tech mod | Owner, 2026-10-08. Vanilla has no power source and D9 rules out our own generators. |
| D60 | **Phase 3 scope:** a guided rocket launcher, resources generated in the world, materials made from them, machines to process them and the power to run them | Owner, 2026-10-16. Amends D9 (ore generation, machines, generators, cables, armor). |
| D61 | Rocket launcher **locks on by aiming**: hold aim on a player to lock, then the rocket homes on them with a **limited turn rate** | Owner, 2026-10-16. **Amended by D83.** |
| D62 | **Lock warning** only for players with gear: a **helmet with a threat-warning implant**, or a **handheld radar** held in a hand that **needs FE** | Owner, 2026-10-16. Without the gear, no warning. |
| D63 | The warning helmet is **strong armor** (diamond-level); the implant is installed into it at the weapon workbench | Owner, 2026-10-16. OD-30 (weapon knockback) stays open. |
| D64 | Rockets **damage entities only**, no blocks | Owner, 2026-10-16. |
| D65 | Rocket launcher **legendary-crate-only**; its **rockets are crafted** and are **their own ammo item** | Owner, 2026-10-16. Amends D20 (one shared ammo item). |
| D66 | The **interceptor needs FE and ammo**: its own crafted **interceptor rockets** | Owner, 2026-10-16. |
| D67 | Power: **combustion generator and solar panel**, our **own FE cable**, a **charging station**; `requirePower` **defaults to true** for every missile block and machine | Owner, 2026-10-16. Amends D59. |
| D68 | Missile inventory icons redrawn, clearer: at **32×32**, in a Minecraft pixel style | Owner, 2026-10-16; 32×32 instead of the first 64×64 on 2026-10-17. |
| D69 | Ores: **bauxite** (aluminum), **niter** (oxidizer), **rare earth**, **lithium**. Bauxite and niter everywhere; rare earth and lithium only in some biomes | Owner, 2026-10-16. Contested regions. **Replaced by D116.** |
| D70 | Machines: **crusher, chemical mixer, circuit fabricator, assembler** | Owner, 2026-10-16. **Amended by D92:** Mekanism's and GregTech's machines do the work of crusher and chemical mixer, which are gone since M20. |
| D71 | **Three chip tiers**: basic, advanced, military, for missile tiers I / II / III | Owner, 2026-10-16. Built on Mekanism's control circuits since D92, and on GregTech's circuits since D115. |
| D72 | The new materials are needed by **missiles, missile blocks and weapons, every part** (barrel, grip, core and ammo) | Owner, 2026-10-16. **Amended by D115:** guns and ammo take only vanilla's and Mekanism's things. |
| D73 | Build order: **industry first** (M11–M13), then the rocket launcher (M14), then interceptor ammo, icons and the release (M15) | Owner, 2026-10-16. |
| D74 | Missiles, rockets and missile blocks are built in the **assembler** instead of the crafting table | Owner, 2026-10-16 (part of D70). |
| D75 | **Weapon stats are in the synced server config**, one section per weapon (`[weapons.<weapon>]`); the table in `weapon/Weapons.java` holds the defaults | Was OD-29. Owner, 2026-11-07. Upgrade parts apply on top of the configured values. |
| D76 | **Bullets are small pellets in the guns' fusion cyan**, like paintballs, with **no other effect** in the air: no spark trail, tracer, muzzle flash or impact smoke | Owner, 2026-11-07, after the look of Fusion Warfare's bullets. Amends D22. The bubbles underwater stay. |
| D77 | **Gun shots sound like futuristic pellet launches**, not like real guns | Owner, 2026-11-07. The reload sounds already fit the pellets and stay. |
| D78 | **Radars and interceptors work when nobody is near**: an approaching missile wakes (loads) the ones it concerns | Owner, 2026-12-11. They used to sleep with their chunks, so an empty base got no warning and next to no air defense. |
| D79 | **The missile silo fires salvos**: up to six missiles of any tier, one after another, after a countdown with an alarm and opening doors. A complete silo's walls **only break to breaching missiles** | Owner, 2026-12-11. Gives the silo a purpose besides tier III (D57 stays): a salvo gets through air defense that would stop single missiles. |
| D80 | **The interceptor is a turret**: it turns towards missiles and fires bursts of rockets, which **can miss**, and it reports its kills | Owner, 2026-12-11. One turret stops a single missile, several stop a salvo. |
| D81 | **Mekanism is a required dependency.** Until it is published for Minecraft 26.x we build it from source, from one pinned commit, and our mod accepts exactly that build. Its optional modules (Generators, Additions, Tools) stay optional | Owner, 2026-12-23. Replaces D47. **Amended by D114:** there is a published build now. |
| D82 | **Guns of the same kind share the pause between shots.** Another kind of gun has to wait 0.4 s after a shot | Owner, 2026-12-23. The pause belonged to each gun, so a hotbar full of loaded shotguns fired without one. `[weapons] switchTicks`. |
| D83 | **No lock and no bullets on people the shooter can't hurt:** the rocket launcher doesn't lock on to team mates, creative players and invisible ones, and with friendly fire off bullets fly through team mates | Owner, 2026-12-23. |
| D84 | **Every bullet a shield stops costs it at least 5 durability**, small ones too | Owner, 2026-12-23: a simple vanilla item shouldn't stop an expensive weapon for long. A new shield (336) holds off a gatling for about 3.4 s. `[weapons] shieldDurabilityPerBullet`. |
| D85 | **Rockets ignore the short protection after a hit**, like bullets (D21) | Owner, 2026-12-23. |
| D86 | **Freshly placed missile blocks wait:** launchers and silos their normal cooldown, radars and interceptors a start-up of 30 s | Owner, 2026-12-23. Breaking and placing one again cleared its cooldown and an EMP. Not for creative players. `[missiles] startupSeconds`. |
| D87 | **The assembler and the circuit fabricator can be set to one recipe.** Then they build nothing else, and hoppers and pipes bring only its ingredients | Owner, 2026-12-23. A machine that ran out of one ingredient turned the rest into something else. |
| D88 | **Storage blocks of other mods come out of a missile's blast as an item with their contents**, like shulker boxes; Mekanism's machines spill their items. Blasts no longer destroy items on the ground | Owner, 2026-12-23 (the last part is the agent's, *provisional*). Amends D52. Block tag `fusionfactions:missile_drops`; since M19 with GregTech's chests, tanks, drums and crates. |
| D89 | **An EMP is a blackout.** For 30 / 60 / 90 s nothing in its radius has power, Mekanism's machines, generators and storage included, and it takes 25 / 50 / 75% of the charge of what players there wear and carry. **Lead** keeps it out | Owner, 2026-12-23. An induction matrix keeps its store but gives nothing for that time (agent, *provisional*). |
| D90 | **A charged MekaSuit is very good armor, not immunity:** it absorbs 75% of what a bullet does after armor, 50% of a rocket and 15% of a missile, whose direct hit still kills | Owner, 2026-12-23. A data map (`data/mekanism/data_maps/damage_type/mekasuit_absorption.json`), so a datapack can change it. |
| D91 | **Mekanism's machines leave what a raid is about alone.** The Digital Miner takes none of our blocks, and no obsidian, chests, barrels or shulker boxes; the cardboard box picks up no missile block and no part of Mekanism's multiblocks; teleporters don't move crates, missiles, rockets and bullets | Owner, 2026-12-23. Block and entity tags, so a datapack can change them. Since M19 the miner leaves every machine of Mekanism and GregTech alone, too. |
| D92 | **One chain of materials with Mekanism.** Our chips are built on its control circuits; airframes, launchers and silos need its steel and refined obsidian; tier II missiles burn a fuel from its reaction chamber. Our crusher and chemical mixer retire (placed ones work for one more version). Lithium dust only comes from ore, gunpowder from niter, sulfur and charcoal | Owner, 2026-12-23. Without it the dependency would have done nothing for the players. §6b.2–§6b.5. **Amended by D115 and D116:** GregTech is part of the chain, and lithium and gunpowder come from wherever the two mods make them. |
| D93 | **Players make their own teams:** a command to found a team, invite, join, leave and lead. They are vanilla teams, like before | Owner, 2026-12-23. Radar alerts, reports and friendly fire go by vanilla teams, which only operators could create. §6c.1. |
| D94 | **Battle reports:** once an attack is over, both sides are told who launched what, what was hit and broken and who was hurt; defenders who are away get it at their next login | Owner, 2026-12-23. §6.9. |
| D95 | **The server announces raids** when they open and close, and **a status command** tells everyone when the next crate and the next raid come | Owner, 2026-12-23. §6.5, §6c.2. |
| D96 | **A raid switch and moderators:** raids can be opened or stopped at once, coordinates in lists can be clicked, and our commands can be used without being an operator | Owner, 2026-12-23. §6c.2, §6c.3. |
| D97 | **Air defense asks for help:** the team hears when an interceptor has no rockets, no power or a roof above it while a missile is coming | Owner, 2026-12-23. §6.9. |
| D98 | **Intruder alarm:** radars also notice players of other teams nearby | Owner, 2026-12-23. §6.9. |
| D99 | **Supply crates have to be held:** one opens after a team has stood next to it for 30 seconds; an enemy in the circle stops the clock | Owner, 2026-12-23. Replaces D13. §5.2. |
| D100 | **No teleporting out of a fight**, and none from or to the area around a supply crate, with Mekanism's teleporters | Owner, 2026-12-23. §6c.4. Also counts for homes (D106, D107) and warps (D119). |
| D101 | **A threat-warning unit for the MekaSuit's helmet**, the same as our implant | Owner, 2026-12-23. §6b.7. |
| D102 | **Weapon tooltips show numbers:** damage, piercing, magazine and range | Owner, 2026-12-23. §4.2. |
| D103 | **Against swimming and gliding players only the front counts as the head** | Owner, 2026-12-23. Before, most hits on them were headshots. §4.2. |
| D104 | **One energy scale with Mekanism**, later | Owner, 2026-12-23: do it last, when Mekanism's numbers are final (its 10.8.0 release). OD-31. |
| D105 | **The guide for players will be quests in FTB Quests**, once it is out for Minecraft 26.4.1 | Owner, 2026-12-23. OD-32. |
| D106 | **A team has a home:** its leader sets it and its members can go there. One per team; a setting allows more | Owner, 2026-12-23. §6c.5. |
| D107 | **Every player has a home of their own** besides their team's, with settings of its own | Owner, 2026-12-23. §6c.5. |
| D108 | **GregTech is a required dependency as well**, in our own port of it to Minecraft 26.4.1. It is built from source, from pinned commits, and our mod accepts exactly that build | Owner, 2026-12-25. §6d. |
| D109 | **An EMP is a blackout for GregTech's machines, too:** machines, generators, battery buffers and power substations, and what players there wear and carry | Agent, *provisional*. Follows D89. §6.6. |
| D110 | **GregTech's suits are no better against our weapons than a MekaSuit.** No armor counts for more than netherite, and energy shields, however many somebody wears, absorb 75% of a bullet, 50% of a rocket and 10% of a missile | Agent, *provisional*. Follows D90; without it a charged suit made its wearer immune, and one without a shield still took only 9 damage from a missile that hit (netherite 24). §6d.2. |
| D111 | **GregTech's world accelerator leaves supply crates and missile blocks alone** | Agent, *provisional*. Follows D91; next to one a crate opened at once and an interceptor never had to reload. Block tag `fusionfactions:not_accelerated`. |
| D112 | **The rare earth and lithium of our chips and batteries only come from our own ores**, so their biomes stay worth a fight (D69). GregTech's aluminium, saltpeter and silicon work in our recipes; our materials don't work in its | Agent, *provisional*. **Replaced by D116.** |
| D113 | **A radar keeps other teams from *setting* a home in its range, and nothing more.** Whoever has one there already can still go to it: raiders who set one while the radar was broken, and somebody who has left the team | Owner, 2026-12-25 (was OD-33). §6c.5. |
| D114 | **Mekanism is its authors' published build 10.8.0.89**, although that is an alpha. Our mod accepts exactly this one | Owner, 2026-12-25 (was OD-41). Amends D81. §6.3. |
| D115 | **Missiles, rockets and the missile blocks need GregTech's parts, guns and ammo don't:** fights can start on the first evening, raids take industry | Owner, 2026-12-25 (was OD-35). Amends D72. §6b.5. |
| D116 | **Our ores and materials are gone;** GregTech's and Mekanism's take their place. The less this mod has to do itself, the better | Owner, 2026-12-25 (was OD-38). Replaces D69 and D112, amends D92. Left are the three chips, the airframe, two fuels, the circuit fabricator and the assembler (OD-42). §6b.2. |
| D117 | **Blocks of redstone are crafted by hand again** | Owner, 2026-12-25 (was OD-36). GregTech takes vanilla's recipe away, so we bring our own. §6b.2. |
| D118 | **Our port of GregTech is published on GitHub**, only there for now, and our build fetches it from there | Owner, 2026-12-25 (was OD-34). §6d.1. |
| D119 | **Warps:** places that everyone can go to, such as `/warp hub`, set by moderators | Owner, 2026-12-25. §6c.6. |
| D120 | **Money:** every player has an account. Money comes from selling, from other players and as a prize | Owner, 2026-12-25. §6c.7. |
| D121 | **Shops:** operators set what a shop sells and buys, and players trade at its terminals | Owner, 2026-12-25. §6c.7. |

---

## 3. Technical baseline (adopted)

### 3.1 Toolchain

- Start from the official NeoForge MDK for 26.3 (ModDevGradle): <https://github.com/NeoForgeMDKs/MDK-26.3-ModDevGradle>.
  - As of 2026-09-27 the MDK ships ModDevGradle `2.0.147`, Gradle `9.2.1`, Java toolchain `25`, and `neo_version=26.3.0.23-beta`.
- At project start, **bump `neo_version` to the newest `26.3.0.x` build**. Mekanism builds against `26.3.0.52-beta` as of 2026-10-06.
  - Done in M0: pinned to **`26.3.0.52-beta`**, the newest build on 2026-10-06.
  - Bumped on 2026-10-17 (owner) to **`26.3.0.86`**, the newest build; NeoForge 26.3 left beta with `26.3.0.76`. Mekanism's `26.3` branch requires `[26.3.0.76,)`.
  - Bumped on 2026-11-06 (owner) to **`26.3.0.101`**, the newest build, together with JEI `31.17.0.109`.
  - Updated on 2026-12-19 (owner) to **Minecraft 26.4**, NeoForge **`26.4.0.34-beta`** (<https://github.com/NeoForgeMDKs/MDK-26.4-ModDevGradle>), ModDevGradle `2.0.151`, and JEI `32.5.0.14`. (NeoForge `26.4.1.3-beta` was published 2026-12-18, but JEI `32.5.0.14` pins Minecraft strictly to `[26.4]` and has no `26.4.1` build yet.)
  - Updated on 2026-12-22 (owner) to **Minecraft 26.4.1**, NeoForge **`26.4.1.5-beta`**, JEI `32.5.0.18` (the first builds for 26.4.1 came out on 2026-12-20) and Gradle `9.9.4`; ModDevGradle `2.0.151` is still the newest. No code had to change.
- **Pin the NeoForge version and only bump it on purpose.** NeoForge for 26.4 is still beta and breaking changes are still landing. Read the changelog when bumping.
- IDE: IntelliJ IDEA **2025.3 or newer** (needed for full Java 25 support).
- Gradle run tasks from the MDK: `runClient`, `runServer`, `runGameTestServer`, `runData`.

### 3.2 Multiplayer & security

These rules exist because the original mod broke all of them (see Appendix A.4).

1. **The server is authoritative.** The client never sends damage, weapon stats, ammo counts, results, or coordinates of blocks to act on. Client→server packets carry **intent only** (e.g. "reload pressed"). The server re-checks everything: held item, ammo, cooldown, reach/distance, ownership.
2. **Typed packets.** Use NeoForge's payload system (`CustomPacketPayload` + `StreamCodec`). Validate every field, clamp numbers, and range-check positions and slots. Make sure handlers that touch the world run on the main server thread.
3. **Client/common separation.** Code that touches client-only classes lives in a `client` package. It is reached only from the client entry point (the MDK pattern `@Mod(value = MODID, dist = Dist.CLIENT)`). Run `runServer` at every milestone to catch leaks.
4. **Damage attribution.** All weapon damage uses a **custom damage type**. The *causing* entity is the shooting player and the *direct* entity is the projectile. That way vanilla team friendly-fire settings, kill messages, and claim/PvP-protection mods work without extra code.
5. **Chunk loading.** Anything that must keep running with no players nearby (the falling crate now, missiles later) holds a forced-chunk ticket through NeoForge's chunk-ticket API. Release it as soon as it's no longer needed.
6. **Performance.** No per-block entities for destruction effects. Batch block changes. Keep per-tick work small.

### 3.3 Data and config

- Item state such as ammo and reload progress lives in **data components**, not NBT.
- Supply-crate loot lives in **loot table JSON** files, one per rarity. Generate them with `runData` where practical.
- Gameplay numbers (schedules, weights, ranges, toggles) go in a **server-side config** (`ModConfigSpec`). In FML 12 (26.x) that is the `SYNCED` config type: `config/fusionfactions-synced.toml`, overridable per world in `<world>/syncedconfig`.
- Weapon stats: the defaults are one table in code (`weapon/Weapons.java`); servers change any of them per weapon in the synced config, `[weapons.<weapon>]` (D75, `config.WeaponConfig`).

### 3.4 Integration policy

- **Mekanism is required** (D81, D114), exactly the build that `gradle.properties` pins. Recipes, tags and data files may use its items and chemicals freely. Code uses its API (`mekanism.api`) where that is enough; whatever has to reach into its internals (`mekanism.common`) stays in the `compat.mekanism` package, and mixins into it in `mixin.mekanism`, so an update of Mekanism can only break things there. Game tests and data generation may use its internals.
- **GregTech is required** as well (D108), exactly the build that `gradle.properties` pins. The same rules: whatever has to reach into its internals stays in `compat.gregtech` and `mixin.gregtech`. What it shares with Mekanism (`StoppableEnergy`) is in `compat`.
- Every other third-party mod is an **optional (soft) dependency**. Its code lives in an isolated `compat` package that is loaded only when the other mod is present. Our mod must work without it.
- Prefer NeoForge's standard **energy capability (FE)** and common `c:` item tags. Mekanism and most tech mods interoperate through these.

### 3.5 Definition of done (every feature)

- `./gradlew build` passes.
- A dedicated server (`runServer`) starts with the mod and the feature works there.
- Tested with **at least two players** (two clients on `runServer`).
- New config options are commented. All player-facing text is in `assets/fusionfactions/lang/en_us.json`.
- No client classes are referenced from common code.
- §10 is updated if any decision was made along the way.

---

## 4. Phase 1 — Weapons

### 4.1 Goals

- A handful of weapons with clearly different roles, fun in team fights.
- Cheat-resistant (see §3.2).
- The best weapons come from supply crates, which gives teams a reason to fight over drops.

### 4.2 Behaviour (baseline)

- **Firing** *(D37)*: the attack button (left click, or whatever it is bound to) is the trigger. The client sends only "trigger pressed" / "trigger released" (`TriggerPayload`); the **server** fires on its own ticks while the trigger is held (`Trigger`), at the weapon's fire rate. Weapons are either semi-auto (one shot per pull) or full-auto (fires while held). With a weapon in hand the attack button no longer hits or mines. Guns don't fire while the off hand is busy (a raised shield, eating).
  - **Pauses** *(D82)*: the pause after a shot belongs to the player, not to the gun. Guns of the same kind share it, and a gun of another kind has to wait `switchTicks` (8 ticks).
  - **Spin-up** (the gatling): its spin-up sound plays only while the trigger is held. Releasing it during the spin-up crossfades into a spin-down sound: the same whine gliding smoothly down while the rattle slows, as the barrels coast to a stop. It starts at the pitch the spin-up's whine had reached and is quieter after a short spin; the spin-up fades to silence over 3 ticks under it. A tap too short to turn the barrels (under about 0.2 s) just fades. Pulling again starts a new spin-up, so tapping never stacks full-length sounds. The shooter's client follows its own trigger; others hear it through `SpinPayload` (start with the spin-up, stop on release), within 32 blocks. The sound is pitched to the configured `spinUpTicks` (made for 20), between 0.5× and 2× (`client.SpinSounds`).
- **Ammo:** the magazine count is a data component on the weapon. **Reload** is a keybind (default **R**). The client sends a "reload" intent and the server consumes ammo from the player's inventory over the reload time. *(One shared ammo item: D20.)*
  - **26.3 caveat:** input moved from GLFW to SDL and key codes changed. Define default keys with the `InputConstants` constants, not raw numbers.
- **Projectiles:** fast server-side entities with an owner and slight gravity. Hits apply the custom damage type (§3.2.4). *(Projectile entities: D19.)* In water they slow down like arrows, which gives roughly 9 blocks of range, then curve down and sink harmlessly to the ground. A bullet that leaves the water keeps its lost speed and drops in a short arc (§10).
  - **Look** *(D76)*: clients draw a bullet as a small pellet in the guns' fusion cyan and nothing else: a round, shaded quad that faces the camera (`client.BulletRenderer`, texture from `tools/bullet_texture.py`, colors from the weapon palette), at full brightness, 0.0625 blocks across (half its hitbox; hits still use the whole hitbox). No trail, tracer, muzzle flash or impact smoke; underwater the bubbles stay. Pellets closer than 1 block to the camera aren't drawn, and closer than 4 blocks they are drawn smaller, so one passing the camera never fills the view. In first person the shooter's own pellets start at the muzzle and join their real path within 6 blocks (not while aiming, when the gun is in the middle).
- **Spread** is calculated on the server. **Recoil** is a cosmetic camera kick on the client.
- **Invulnerability frames:** vanilla's hurt cooldown would swallow rapid-fire hits, so our damage type bypasses it *(D21)*.
- **Team mates** *(D83)*: if a team has friendly fire off, bullets fly through its members instead of stopping at them.
- **Shields** *(D84)*: every bullet a shield stops costs it at least `shieldDurabilityPerBullet` (5) durability. Vanilla doesn't count hits of less than 3 damage, so a gatling never wore one down.
- **HUD:** ammo counter while a weapon is held. The item durability bar shows the magazine level (Fusion Warfare did this).
- **Knockback:** a per-weapon value (§4.3); knockback resistance reduces it. Armor that reduces or removes it is OD-30.
- **Headshots** *(D25)* do 1.5× damage. A hit counts as a headshot if it lands no more than 0.3 blocks below the target's eyes. The shooter hears a hit marker on every hit, and a different one for headshots.
  - Swimming, crawling and gliding players lie flat *(D103)*, so nearly every hit is at the height of their eyes. On them, only the front part of the hitbox counts: from a fifth of its width in front of the middle, in the direction they face.
- **Tooltip** *(D102)*: damage (per pellet) and armor piercing, magazine and range (speed × lifetime), for the rocket launcher its blast damage and lock range. The numbers are this server's, with the installed parts.
- **Armor piercing** *(D24)*: bullets ignore 30% of the armor's protection (the sniper 50%). Enchantments such as Protection and Projectile Protection still count in full.
- **No armor counts for more than netherite** *(D110, `weapon.ArmorRules`)*, against bullets, rockets and missiles: other mods' armor has more points than vanilla knows (GregTech's best suit 42, and 20 toughness).
- **Aiming down sights** *(D38–D41)*: holding the use button (right click) aims. It is vanilla's item use, so the server knows who aims.
  - First person: the weapon moves from the hip to the middle of the view in 4 ticks, so the iron sights (or the sight) line up with the middle of the screen. The crosshair is hidden; the view zooms 1.1×, or by the sight (§4.5). Each shot kicks the weapon back a little.
  - Aiming halves the spread and slows the player to 80% of walking speed, no sprinting. The sniper has ±4° hip-fire spread and none when scoped.
  - Once the weapon is raised, a sight replaces it with a sight picture drawn on the HUD, so it frames the target instead of covering it:
    - red dot (I) and holographic (II): a thin frame around a large, faintly tinted window on a short base with the tier color, and a glowing reticle in the middle (red dot; red ring with a dot and four ticks). The holographic window is bigger and has a hood.
    - 2× optic (III): a scope view (black around a round lens) with an amber chevron whose tip is the aim point, a post with range marks below it and thin lines in from the sides.
  - The reticles are textures from `tools/scope_overlay.py` with a soft glow, sized by the screen height.
  - The sniper shows a scope instead: black around a round lens, a duplex mil-dot reticle and the zoom level. Zoom key (default **Z**) or mouse wheel switch 3× / 6×. The weapon is hidden while scoped.
  - Zoom slows the mouse to match. Third person: players hold every weapon with both arms raised (the crossbow aiming pose).
  - Right clicking a block that has an action (door, chest, workbench) still uses the block instead of aiming, as in vanilla.
- **Melee:** none: the attack button fires (D37).

### 4.3 Roster (D23)

| Weapon | Role | Source (D26) |
|---|---|---|
| Pistol | Semi-auto sidearm | Craftable |
| Auto pistol | Full-auto sidearm | Craftable |
| SMG | Full-auto, close range | Craftable |
| Shotgun | Pellet burst, close range | Craftable |
| Sniper rifle | High damage, long range, scope (D41) | **Crate-only** (recipe behind a config option) |
| Gatling gun | Spins up before firing, very high rate of fire | **Crate-only** (recipe behind a config option) |

**Later candidates:** rocket launcher (explosive), grenades (frag / flash / gas). Fusion Warfare's numbers are in Appendix A.1 as inspiration only.

**First balance pass (M3, provisional).** These are the defaults in `weapon/Weapons.java`; servers change them per weapon in the synced config, `[weapons.<weapon>]` (D75, `docs/SERVER.md`). Damage is per pellet, in HP. Speed is in blocks per tick.

| Weapon | Damage | Pellets | Magazine | Ticks between shots | Auto | Reload (ticks/round) | Ammo/round | Spread | Speed | Range (ticks) | Knockback | Piercing |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Pistol | 6 | 1 | 12 | 4 | no | 5 | 1 | ±1° | 4 | 50 | 0.4 | 30% |
| Auto pistol | 4 | 1 | 20 | 3 | yes | 3 | 1 | ±2.5° | 4 | 40 | 0.25 | 30% |
| SMG | 3.5 | 1 | 30 | 2 | yes | 3 | 1 | ±3° | 4 | 30 | 0.15 | 30% |
| Shotgun | 2.5 | 8 | 6 | 16 | no | 10 | 2 | ±6° | 3.5 | 12 | 0.2 | 30% |
| Sniper rifle | 18 | 1 | 5 | 30 | no | 20 | 2 | ±4° (0° scoped) | 8 | 40 | 0.8 | 50% |
| Gatling gun | 2.5 | 1 | 120 | 1 (after 20 ticks spin-up) | yes | 1 | 1 | ±3.5° | 4 | 40 | 0.05 | 30% |

Body-shot hits to kill a full-health player at the fastest fire rate. Time to kill is in brackets: from the first hit, without the gatling's spin-up. Armor sets are full sets without enchantments. Shotgun numbers assume all 8 pellets hit.

| Weapon | No armor | Iron | Diamond | Netherite |
|---|---|---|---|---|
| Pistol | 4 (0.6 s) | 6 (1.0 s) | 7 (1.2 s) | 8 (1.4 s) |
| Auto pistol | 5 (0.6 s) | 8 (1.05 s) | 11 (1.5 s) | 11 (1.5 s) |
| SMG | 6 (0.5 s) | 10 (0.9 s) | 13 (1.2 s) | 13 (1.2 s) |
| Shotgun | 1 | 2 (0.8 s) | 3 (1.6 s) | 3 (1.6 s) |
| Sniper rifle | 2 (1.5 s) | 2 (1.5 s) | 2 (1.5 s) | 2 (1.5 s) |
| Gatling gun | 8 (0.35 s) | 14 (0.65 s) | 18 (0.85 s) | 18 (0.85 s) |

A sniper headshot kills an unarmored or iron-armored player in one hit.

**Recipes** *(D27)*. Weapons are built from three parts (barrel, fusion core, grip). Up to v0.2.0 the parts were crafted from vanilla items; since Phase 3 they come out of the assembler (§6b.5):

- Weapons are shapeless. Pistol = barrel + core + grip. Auto pistol = pistol + core. SMG = auto pistol + barrel + grip. Shotgun = 2 barrels + core + grip. A gun made from another gun keeps its upgrade parts (recipe type `fusionfactions:weapon_upgrade`).
- Sniper rifle = 2 barrels + 2 cores + grip + spyglass, and gatling gun = 4 barrels + 2 cores + grip + a block of steel. These two only load when `heavyWeaponRecipes = true` in `config/fusionfactions-startup.toml` *(D26)*. It's a startup config, so changing it needs a server restart.

### 4.4 Assets

- Own models and textures in a sci-fi "fusion" style, using Fusion Warfare's look as a reference. Not 1:1 copies (D5).
  - v1: the weapon models are built from boxes by `tools/weapon_models.py`, which writes `models/item/<weapon>.json` and a shared palette texture. Edit the script, not the JSON. Blockbench models can replace them later.
- Sounds: self-made or CC0/CC-BY. Keep an `ATTRIBUTION.md` listing sources.
  - Every sound is synthesized by `tools/sound_effects.py` (numpy and ffmpeg) from oscillators, noise and filters, so all of them are our own and there is nothing to attribute. The script writes the `.ogg` files (mono, so they are positional) and `sounds.json`; edit the script, not the files. Up to v0.3.0 `sounds.json` pointed at vanilla sound files as placeholders.
  - Guns fire pellets, so a shot is a futuristic pellet launch, not a gunshot (D77): a soft pneumatic pop, a sweeping "pew" that opens bright and electric (frequency modulated) and settles into a clean tone, a light thump, a short hiss and a faint energy shimmer, in a small room tail. The shotgun fires a cluster of seven pews, the sniper adds the ring of a magnetic coil, the gatling is a short "pip". Each gun has its own numbers and three variants, and is about as loud as its old gunshot. Explosions, missiles and rockets have their own; the shooter's lock tones are soft sines and the target's warnings harsher squares.
  - Guided and interceptor rockets loop a motor sound while they fly, started by the client (`client.LoopingSounds`). The supply crate's landing, the silo forming and unforming and the designator have their own sounds too.
  - Blocks make no running sounds for now (owner, 2026-10-18). Their loops (the four machines, the combustion generator and the charging station) are shelved: the script's `SHELVED` table still makes them, into `tools/shelved_sounds/`, outside the game and the jar. Bringing them back means moving them to `EVENTS`, registering their events again and restoring the block loops in `client.LoopingSounds` (commit `cb96f6e`).

---

### 4.5 Weapon modification (D30–D35)

**Goal:** a reason to keep fighting over crates after a team has its guns, and a way to make a weapon your own.

**Weapon workbench** (block, craftable):

- Right-click opens a menu: the weapon goes in a center field, with up to 8 upgrade fields around it (a 3×3 grid).
- Each field is one upgrade type, always in the same position, so the layout is familiar across weapons. Only the fields the weapon supports are open; the others are locked and drawn greyed out.
- Placing a part in a field installs it on the weapon right away; taking it out removes it and gives it back (D35). Taking the weapon out keeps its parts on it.
- The workbench stores nothing. Closing the menu returns anything still in it to the player, like a crafting table, so nothing can be stolen from it.
- Every change happens through the server-side menu, which validates the weapon, the field and the part (§3.2).

**Upgrade types and fields.** Field position in the 3×3 grid, where the part shows on the model, and the default effect per tier (I / II / III). The weapon is drawn with its muzzle to the left, like its inventory icon, so muzzle parts sit on the left and the stock on the right. The sight sits on top, like on the gun. On the model, every part has a glowing accent in its tier color (blue / orange / red).

| Type | Field | On the model | Effect per tier |
|---|---|---|---|
| Penetration | top right | glowing core in a different color | +10 / +20 / +30 percentage points of armor piercing |
| Magazine | bottom | bigger magazine | +20 / +40 / +60% rounds |
| Noise (suppressor) | left | suppressor on the muzzle | fire sound carries 25 / 50 / 75% less far |
| Recoil | right | recoil pad (a brace on the pistols) | −20 / −35 / −50% camera kick |
| Reload speed | bottom right | magazine coupler | −15 / −30 / −45% reload time per round |
| Accuracy | top left | stabilizer under the barrel | −20 / −35 / −50% spread |
| Sight (D40) | top | I red dot, II holographic, III 2× optic, on the top rail | zoom while aiming 1.25× / 1.5× / 2× (+25 / +50 / +100%) |
| Range | bottom left | accelerator rings on the barrel | +15 / +30 / +50% bullet speed, so the same lifetime carries that much further, with less drop |

**Fields per weapon (default).** Upgrades that would do nothing are left out, e.g. a sight on the sniper, which has its scope.

| Weapon | Penetration | Magazine | Noise | Recoil | Reload | Accuracy | Range | Sight |
|---|---|---|---|---|---|---|---|---|
| Pistol | ✓ | ✓ | ✓ | | ✓ | ✓ | ✓ | ✓ |
| Auto pistol | | ✓ | ✓ | ✓ | ✓ | ✓ | | ✓ |
| SMG | | ✓ | ✓ | ✓ | ✓ | ✓ | | ✓ |
| Shotgun | | ✓ | | ✓ | ✓ | ✓ | ✓ | ✓ |
| Sniper rifle | ✓ | ✓ | ✓ | ✓ | ✓ | | ✓ | |
| Gatling gun | ✓ | ✓ | | ✓ | ✓ | ✓ | | ✓ |

**Parts** are items, one per type and tier (8 × 3 = 24), named like "Magazine Upgrade II"; the sights are "Red Dot Sight", "Holographic Sight" and "2x Optic". Their icons (`tools/upgrade_icons.py`) show what the part does (an armor-piercing round, a magazine, a suppressor, a spring, a circular arrow around a magazine, a reticle, a round with speed lines, and per tier the red dot, holographic sight and optic), with the tier color on the accent and one to three tier pips in the corner. They come only from supply crates (D33): tier I in common crates, II in rare, III in legendary (§5.6).

**Stats.** The installed parts are a data component on the weapon (`fusionfactions:upgrades`, type → tier). The server computes the effective stats from the base stats in `Weapons` plus the parts (`UpgradeRules`); the client uses the same calculation for cosmetic effects, the ammo HUD and tooltips. A weapon's tooltip lists its parts. Taking out a magazine upgrade drops the rounds that no longer fit.

**Tuning (owner request).** The tier values and the fields per weapon are in the synced server config, section `[weaponUpgrades]` of `config/fusionfactions-synced.toml` (per world: `<world>/syncedconfig/`). Changes apply as soon as the file is saved, for connected players too. A config written by an older version keeps its old field lists: when a new upgrade type is added (like `sight`), add it to the lists by hand or delete the `[weaponUpgrades.fields]` section to get the new defaults. A part whose type is removed from a weapon's list stays on the weapon, shown as "no effect on this server", and can still be taken out at the workbench. The defaults live in `UpgradeType` (values) and `UpgradeConfig` (fields).

**Noise and hearing range.** Every weapon has a hearing range (48 blocks; the sniper 96). Shots are sent to players within that range by our own packet, and the sound fades out at that distance. The suppressor shortens the range.

## 5. Phase 1 — Supply crate

### 5.1 Goals

- A recurring, server-wide event that pulls teams into contested fights.
- The main source of top-tier gear.

### 5.2 Flow

1. **Schedule** *(D12)*: a server-side manager decides when the next drop happens. Store the next drop time and any active drops in **SavedData**, so restarts don't reset the timer or lose an active crate.
2. **Pick a location** *(D16)* inside the drop zone:
   - Find the surface with a heightmap.
   - Reject water, lava and unsafe spots, and the server's spawn protection, where only operators could open the crate. (Claimed land isn't checked, D45.)
   - Chunks load in the background, so the search never stops the server.
   - No drops in a dimension with a roof, such as the Nether: the crate would land on top of it.
   - Retry up to N times; if nothing valid is found, skip this drop and log it.
3. **Announce** *(D14)* to all players: rarity, location, and a countdown (e.g. 60 seconds) with reminders. Optionally play a server-wide sound.
4. **Force-load the landing chunk** (§3.2.5).
5. **Drop:** spawn a falling-crate entity high above the target. It descends slowly (parachute look) with a visible smoke trail.
6. **Land:** place a crate block.
   - It is a block entity container, with the rarity stored in its block state.
   - Loot comes from the loot table `fusionfactions:supply_crate/<rarity>`.
   - Show a visible marker (smoke or beam) until it's opened.
   - Announce the landing.
7. **Hold and open** *(D99)*: a landed crate is locked until one side has held the area around it for `holdSeconds` (30), within `holdRadius` (5 blocks, 4 up and down).
   - A side is a team, or a player without one. Two sides in the circle stop the clock. With nobody there it runs back; another side starts from the beginning (`supplydrop.CrateHold`).
   - Everyone within 48 blocks sees a bar with who holds it and the seconds left, and a ring of particles shows the circle. Once it has been held, everybody is told, and anyone can open the crate.
   - The clock isn't saved: a restart starts it again. Players in creative mode can always open a crate. With `holdSeconds = 0`, crates open at once (D13).
8. **Clean up:** remove the crate when it's emptied or the despawn timer runs out *(default 30 min, like the original)*. Release the chunk ticket.

### 5.3 Moderator commands (§6c.3)

- `/fusionfactions drop now [<rarity>|random [<x z>]]` — force a drop now.
- `/fusionfactions drop next` — show when the next drop is due.
- `/fusionfactions drop list` — list active crates.
- `/fusionfactions drop clear` — remove all active crates.

### 5.4 Server config

- `enabled`
- `intervalMinutes`, `minPlayersOnline`
- `zoneMode` (`SPAWN` / `CENTER`), `zoneCenterX`, `zoneCenterZ`, `zoneRadius`
- `rarityWeights.common`, `.rare`, `.legendary`
- `countdownSeconds`, `despawnMinutes`
- `holdSeconds`, `holdRadius`
- `announcePrecision`
- `dimension`

### 5.5 26.3 caveat for loot tables

The loot table JSON format changed in 26.3: new loot data types, number providers split into int and float variants, and changes to loot conditions/functions. Write the tables for the 26.3 format (ideally generated with `runData`). Check the 26.3 migration primer (§9) instead of copying older examples.

---

### 5.6 Loot (D43, D44)

Generated by `client.datagen.SupplyCrateLoot`; one pool per kind of loot so the odds stay readable. Servers can override the tables with a datapack (`docs/SERVER.md`).

| Rarity | Always | Chances |
|---|---|---|
| Common | 16–32 ammo, 1–2 stacks of weapon parts (1–2 each), 1–2 tier I upgrades | 50%: pistol (30%) or auto pistol (20%) |
| Rare | 32–48 ammo, 2–3 stacks of weapon parts (1–3 each), 1–2 tier II upgrades | 50%: an extra tier I upgrade. 70%: SMG (30%), shotgun (30%) or auto pistol (10%) |
| Legendary | 48–64 ammo, 1–2 tier III upgrades, 1–2 tier II upgrades | 50%: sniper rifle or gatling gun (25% each). 33%: SMG or shotgun. 25%: a tier III missile of any type (D57). 25%: the rocket launcher with 4–8 rockets (D65) |

Every upgrade type is equally likely within a tier. Weapons come loaded.

## 6. Phase 2 — Missile launcher

Decided in D46–D59. The numbers below are first defaults, *provisional* until the Phase 2 playtests, and all of them are in the synced config (`[missiles]`).

### 6.1 Goals

- An expensive, long-range team-vs-team raiding tool, with counterplay.
- Powered and crafted in a way that fits a Mekanism tech progression (D47).

### 6.2 Baseline requirements

- Missiles keep flying and detonate correctly with **no players near the target** (chunk tickets at launch and at impact, D56).
- Explosions edit blocks in batches. No per-block entities.
- Targeting is validated on the server (range, raid window, cooldown, power).
- Raid windows (D46); claim mods are respected through the explosion event (§6.6), without direct integration (D45).
- Powered with FE (Mekanism-compatible), optional (D59).

### 6.3 Mekanism status (as of 2026-10-06, checked again 2026-10-17, 2026-12-19, 2026-12-22 and 2026-12-25)

- **Update (2026-12-25, D114):** we use the first published build for 26.4.1, 10.8.0.89, an alpha of 2026-12-24. Gradle downloads it from Mekanism's Maven (modmaven.dev), players get it on Modrinth, and the script that built Mekanism from source is gone.
  - Its authors warn that going from one alpha to the next may delete blocks or their contents, so our mod accepts only this one. Every build of 10.8.0 calls itself just `10.8.0`, so a range of versions can't tell them apart: the time in the jar's manifest does (`compat.mekanism.MekanismBuild`; `mekanism_built` in `gradle.properties`). With another build the game stops at the start and names the right one.
  - The live server waits for a version that isn't an alpha. The rest of this section is history.
- **Update (2026-12-23, D81):** Mekanism is a required dependency now. There is still no published build for 26.x, so `tools/build_mekanism.py` builds commit `5839cd90` of the `26.4` branch (2026-12-21, version 10.8.0) from source into a local Maven folder, and GitHub's build does the same and caches the result. The commit is part of the version number (`10.8.0-5839cd90`) and our mod accepts only that version, so a server and a client with different builds notice it at the start. Mekanism calls 10.8.0 an alpha: saved data can still change, so the live server gets it only after its release.
- **Not yet released for 26.x.** The latest public release is 10.7.19 for 1.21.1. On 2026-10-17 there was still no 26.3 build anywhere: not on Modrinth, GitHub releases or their Maven (modmaven.dev), and their CI only publishes from `release/**` branches.
- **Update (2026-12-19):** still no public 26.x release. Active development has moved to the `26.4` branch of <https://github.com/mekanism/Mekanism/tree/26.4>, targeting Minecraft `26.4.1`, NeoForge `26.4.1.3-beta`, Java 25, and JEI `32.4.0.8`.
- Earlier active development was on the `26.3` branch (mod version `10.8.0`, NeoForge `26.3.0.52-beta` → `[26.3.0.76,)`). Their 26.1, 26.2 and 26.3 branches stopped when the next drop came out, without a release.
- License: **MIT**, so their source is a good reference for block entities, menus, energy and models on 26.4. Keep attribution if anything is adapted.
- **Plan:** no hard dependency until 10.8.0 is released. Use FE and `c:` tags until then.

### 6.4 Items and blocks

| Thing | What it is | Source |
|---|---|---|
| Missiles (12) | One item per type and tier: "Explosive Missile I" … "Incendiary Missile III". Stack to 4 | I–II crafted, III legendary crates (D57) |
| Target designator | Right click a block up to 256 blocks away to store it as the target (position and dimension, shown in the tooltip). Sneak + right click clears it | Crafted |
| Missile launcher | Block with a menu: missile slot, designator slot, the target and distance, power bar, launch button and its status. Fires tiers I–II. The missile it is loaded with stands on top of it | Crafted |
| Missile silo | Multiblock (§6.8) that fires salvos of up to six missiles of every tier, including III | Crafted parts |
| Radar | Block that tracks missiles in its range and alerts its owner's team (§6.9) | Crafted |
| Interceptor | Turret that shoots down missiles coming down near it (§6.9) | Crafted |

Anyone can use the blocks (D58). Anyone can also break them; they are as hard as iron blocks. A complete silo stands up to explosions (§6.8).

### 6.5 Launch and flight (D46, D49, D50, D53, D56)

1. A player puts a missile and a designator into a launcher (or up to six missiles into a silo, §6.8) and presses **Launch**. The menu closes, so they see the launch.
2. The **server** checks: a missile and a target in the same dimension; the target within the tier's range (I 500, II 1000, III 2000 blocks, horizontal) and at least 64 blocks away; the launcher can fire that tier; open sky above the launcher; the launcher's cooldown is over (launcher 60 s, silo 120 s; one that was just placed waits as long, D86); the current time is inside a raid window; enough power if `requirePower` is on. The status line says which check failed.
3. **Launch:** the missile takes off as an entity with a smoke trail and climbs for 3 seconds, through anything in its way. The launch chunk is held by a chunk ticket meanwhile.
4. **Cruise:** above the sky the entity is removed and the flight becomes a record in SavedData (launch spot, target, type, tier, launching player, time of impact). Flight time is the 3 s climb, the distance at 25 blocks per second and the 4 s descent, so 1000 blocks take 47 s. Its position on the straight line between launch and target is what radars see. Flights survive a restart.
   - **Waking defenses** (D78): the missile force-loads every radar it comes in range of and, 10 s before impact, every interceptor within its range of the target, with the chunks between the two (its rockets fly through them). `AirDefenseData` (SavedData) knows where they all are. At most two chunks per tick, since forcing one loads it synchronously.
5. **Descent:** 10 s before impact the target chunks are force-loaded; 4 s before impact the missile appears 160 blocks above the target as an entity and falls onto it. It can be **shot**: health 10 / 20 / 40 by tier, bullets and interceptors damage it, and a missile destroyed in the air explodes harmlessly.
6. **Impact:** it detonates on the first block or entity it touches (§6.6), then the tickets are released.

**Raid windows** (D46): `raidWindows` is a list like `"SAT 18:00-23:00"` or `"DAILY 20:00-22:00"`, in the server's time zone (or `raidTimeZone`). Empty means always. The launcher shows when the next window opens. The server tells everyone when raids open and close, and ten minutes before (D95, `announceRaids`). Moderators can open or stop raids at once (§6c.2).

**Who did it:** the launching player is the causing entity of the missile's damage (custom damage type `fusionfactions:missile`), so kill messages and friendly-fire rules work as for weapons.

### 6.6 Block damage and EMP (D51, D52, D88, D89)

- The blast is computed like vanilla's explosion (rays from the center that lose strength through blocks by their blast resistance), with more power than TNT, so walls shield what's behind them.
- **Hard blocks** (blast resistance ≥ 600: obsidian, crying obsidian, netherite and ancient debris, reinforced deepslate …) stop the rays and don't break, except to **breaching** missiles, which treat them as stone.
- `#fusionfactions:missile_immune` (bedrock, barriers, portal frames, command blocks, …) never breaks, not even to breaching missiles. Admins can add blocks with a datapack.
- Destroyed blocks drop nothing. **Containers spill** their contents (chests, barrels, furnaces …), and so do Mekanism's machines; what else is in a machine (upgrades, fluids, chemicals) is lost.
- **Storage blocks** in the block tag `#fusionfactions:missile_drops` drop as an item with their contents instead (D88): shulker boxes, Mekanism's bins, tanks, energy cubes, personal chests and barrels, cardboard boxes and QIO drive arrays, and GregTech's super and quantum chests and tanks, drums and crates (a crate only if it is taped shut; the others spill). Somebody else's personal chest stays locked. `compat.mekanism.MekanismStorage` does what these blocks need before they go.
- A blast pushes items on the ground but doesn't destroy them, so a salvo's next missile leaves what the first one knocked out. Fire still burns them.
- The block list goes through NeoForge's explosion event before anything breaks, so **claim and protection mods that stop explosions** also stop missiles (D45 means no direct integration).
- Blocks change in one batch per tick (large blasts spread over a few ticks), no per-block entities.

| Type | Effect per tier I / II / III |
|---|---|
| Explosive | Blast power 6 / 9 / 12 (TNT is 4): craters roughly 5 / 7 / 9 blocks in radius. Hurts entities in range |
| Breaching | Blast power 4 / 5 / 6, also breaks hard blocks. For bunkers |
| EMP | No block damage. A blackout within 8 / 12 / 16 blocks for 30 / 60 / 90 s, and 25 / 50 / 75% of the charge of worn and carried gear (below) |
| Incendiary | Blast power 2 / 3 / 4, then sets fire on flammable surfaces within 6 / 8 / 10 blocks and ignites entities |

**EMP** (D89, `missile.EmpZone`): Mekanism's machines fill up again from their slots and cables within a tick, so draining them once would do nothing. An EMP leaves a zone behind instead:

- Our blocks with an FE buffer (launchers, silos, radars, interceptors, machines, generators, the charging station) and Mekanism's machines, generators and energy cubes lose their energy, and no energy gets in or out of them until the time is over. The zone looks every 10 ticks, so what is placed or loaded there meanwhile is hit too. Dead blocks crackle with sparks, and our menus count down the seconds.
- An **induction matrix** keeps its store, which can be a team's work of weeks, but gives and takes nothing. Mekanism's cables lose what is in them, and so does a quantum entangloporter's frequency; both go on working outside the zone.
- **GregTech** (D109, `compat.gregtech.GregTechEmp`): its machines, generators, converters and the hatches of its multiblocks lose their energy and get none, and so do the batteries in its battery buffers. Generators keep their fuel. A **power substation** keeps its store, like an induction matrix. A multiblock goes on if its energy hatches are outside the zone. More in §6d.2.
- Other mods' blocks only lose the FE they hold, once.
- **Gear:** everything worn and carried by players in the radius loses its share of charge, except for creative players and those the shooter's team spares.
- **Lead** between the impact and a block, or a player's eyes, keeps the EMP out: the block tag `#fusionfactions:emp_shielding`, by default the blocks of lead of any mod.
- NeoForge's explosion event hears of every block and player first, so claim mods can keep an EMP out.
- Zones aren't saved: a restart ends the blackout for Mekanism's blocks. Ours remember it (`power.EnergyBuffer`).
- Two small mixins stop Mekanism's energy containers (`mixin.mekanism`), five more GregTech's (`mixin.gregtech`).

### 6.7 Power (D47, D59)

- The launcher, silo controller, radar and interceptor have an FE buffer and accept FE from any side (NeoForge's energy capability, so Mekanism cables work).
- With `requirePower` (the default, D67): a launch costs 50k / 100k / 200k FE by tier, a silo's salvo the sum of its missiles (its buffer holds 1.2M FE, six tier III launches), the radar uses 20 FE per tick. An interceptor rocket always costs 10k FE (D66).
- EMP missiles empty the buffers either way (§6.6).

### 6.8 Missile silo (D55, D79)

- A 3×3 shaft, 4 blocks deep, built into the ground: a full floor of **silo casing**, three rings of casing above it with the shaft open in the middle, and a **silo hatch** in the middle of the top ring. One casing on a side is replaced by the **silo controller**, which has the menu.
- **Building it:** while a player holds a silo block, every incomplete silo's controller near them outlines what goes where, also through the ground (`client.SiloGuide`): casing in blue, the hatch in yellow, and in red what has to go from inside the shaft. The blocks' tooltips say so, and the menu shows how many blocks are missing or wrong.
- **Salvo** (D79): the silo holds **six missiles** of any tier, one per slot, numbered in the order they leave, and one designator for all of them. All of them must reach the target, and there must be power for all of them. So the order matters: an EMP first to shut down the interceptors, then breaching, then explosive missiles.
- **Launch:** pressing Launch closes the menu and starts a **5 s countdown**: an alarm once a second, the doors swing open, steam rises, and everyone within 32 blocks sees the seconds. Then the missiles leave one per second. Pressing the button again during the countdown stops it, and so does anything that goes wrong (a broken silo, an EMP, a roof over the hatch); what hasn't left stays in the magazine. The silo's cooldown (120 s) runs from the last missile.
- Missiles start at the bottom of the shaft. The sky above the hatch must be open; range is measured from the shaft. While the doors are open the hatch can be fallen through, and a missile's exhaust burns whoever is in the shaft or above it (10 damage and 5 s of fire).
- **Right click on any block** of a complete silo opens its menu.
- **Blast-proof:** a complete silo's blocks have the blast resistance of obsidian, so only breaching missiles break them (§6.6). Loose casing, and a silo that has lost a block, are no tougher than stone.
- Anyone can break the silo's blocks (D58); an incomplete silo can't fire.
- **Formed look** (owner request): once the silo is complete, the controller forms it layer by layer from the floor up (sparks and rising tones, then a beam of light out of the hatch). Formed blocks are darker and connect: the outside walls show one continuous panel with a warning band along the top, the top ring frames the hatch in warning stripes, the shaft is lined inside, the controller shows an animated control panel, and the hatch becomes a blinking rim around the open shaft, which **two large doors** over the whole 3×3 top close (`client.SiloRenderer`). As soon as a block is missing, the silo turns back to plain blocks. Textures, the doors and the per-position models come from `tools/silo_textures.py`.
- A missile is drawn smaller in the shaft and on a launcher (2.9 blocks, so it fits) and grows to its full size (5.5 blocks) on the way up.

### 6.9 Counterplay (D53, D54, D78, D80)

**Radar:**

- Scans a radius of 256 blocks (horizontal, any height) once a second.
- Sees every missile whose position is in range: on the launch climb, in cruise (its point on the line) and on descent.
- On the first contact with a missile it alerts the **team of the player who placed it** (vanilla scoreboard team; just that player if they have none), wherever they are, in chat and with a sound: the radar's position, whether the missile comes down inside the range and when, and the **launch area**: a ±100-block square that contains the launch spot, placed at random around it (not centered on it).
- Its menu shows a scope (north up) with a blip per contact and a list: distance, direction and the seconds to impact for missiles coming down in range (red), or "passing". While it has contacts it gives a redstone signal (for alarms).
- A radar placed without a player (e.g. by a command) has no owner and alerts nobody; its menu still works. The launch area is the same for every radar, so two radars can't narrow it down.
- It works with nobody near: a missile that comes in range loads it (D78, §6.5).
- An EMP shuts it down like a launcher, and one that was just placed needs 30 s to start (D86).
- **Intruders** (D98): while it works, it also notices players within `intruderRange` (64 blocks, horizontal) who aren't on its owner's team, and tells the team how far away and in which direction, but not who. Once per player until they have been gone for a minute, and at most one message every 30 s. Invisible, creative and spectating players go unnoticed. No redstone signal, which stays for missiles. They can't set a home in this range, either (§6c.5).
- Look: a low housing with a scope screen and a dish on a mast. The dish turns while the radar is online (faster while it sees missiles) and stops without power or after an EMP, so attackers can see that an EMP worked.

**Interceptor:**

- A turret with **four launch tubes** (D80). It turns towards the closest missile coming down within 96 blocks that it can see, which takes half a second, and fires a rocket every 0.3 s until enough are on their way. A tube takes 2 s to load.
- Every rocket **hits with a chance of 50%** and deals 10 damage, so tier I / II / III missiles take 1 / 2 / 4 hits. One that misses streaks past and bursts behind the missile. Rockets on their way count with the damage they can be expected to do, so several interceptors share the work and don't all fire at one missile. A missile that was hit but not brought down burns and drags black smoke.
- It **needs open sky** above it (anything in the way counts, glass and leaves too), power (D66) and rockets; its menu says what is missing. One that was just placed needs 30 s to start (D86).
- It works with nobody near: a missile loads the interceptors around its target (D78, §6.5).
- **Asks for help** (D97): 6 s before a missile comes down in its range, an interceptor without rockets, power or open sky, or shut down by an EMP, tells its owner's team where it is and what is missing; at most once a minute.
- **Reports:** a kill is announced in chat to the team of the player who placed it, and the player who launched the missile is told that it was shot down.
- Look: a base (the block) and a head drawn by `client.InterceptorRenderer`: a yoke that turns and a pod that tilts in it, with the tip of a rocket in every loaded tube. Waiting, it looks around slowly; without power, rockets or sky, or after an EMP, it hangs its head, so attackers can see that an EMP worked. Its rockets leave smoke trails that hang in the sky for a few seconds.

How it plays out (measured on a test server, interceptors about 18 blocks from the target, averages of 10 salvos):

| Attack | Interceptors | Stopped |
|---|---|---|
| 1 tier I | 1 | all (7 of 10 from 70 blocks away) |
| 1 tier II | 1 | 8 of 10 (none from 70 blocks away) |
| 1 tier III | 1 / 2 / 3 | none / 7 of 10 / all |
| salvo of 6 tier I | 1 / 2 / 3 | 3.2 / 4.5 / 5.8 missiles |
| salvo of 6 tier II | 2 / 4 | 2.4 / 5.5 missiles |

**Shooting down:** weapon bullets damage a descending missile like any entity (sniper 18, pistol 6 …). Its hitbox is the drawn missile, about 5.5 blocks long. A missile destroyed in the air bursts harmlessly and its flight ends; the player who brought it down sees "Missile shot down!".

**Battle reports** (D94, `missile.BattleReports`): the missiles that one player fires at one place (within 64 blocks of the first target), each less than 15 s after the last, are one battle. 15 s after its last missile both sides get the report in chat: who fired which missiles where, how many hit and how many were shot down, how many blocks broke (with up to five kinds that hold something, such as chests and machines), and who was hurt or killed.

- The attacker's side is their team. The defenders are the teams of the players who placed the radars and interceptors that reach the place, and the teams of players who were hurt. A base without either gets no report if nobody was hurt: nothing says whose it is.
- Defenders who aren't online get it when they join: at most five, for 14 days (`missile.BattleData`, SavedData).

### 6.10 Moderator commands (§6c.3)

- `/fusionfactions missile list`: missiles in flight, with launch spot, target and time to impact.
- `/fusionfactions missile clear [<id>]`: removes all missiles in flight, or one.
- `/fusionfactions missile launch <type> <tier> <x> <z> [<from x> <from z>]`: launches a missile without a launcher, for testing (ignores raid windows and power).

### 6.11 Reference

What Fusion Warfare's missiles did, and what to avoid, is in Appendix A.3.

---

## 6b. Phase 3 — Industry and the rocket launcher

Decided in D60–D74; the materials changed with Mekanism (D92) and GregTech (D115, D116). As in Phase 2, the numbers below are first defaults, *provisional* until the Phase 3 playtests, and go into the synced config where they are balance values.

### 6b.1 Goals

- Missiles become an industrial effort: materials mined from the world and processed in machines that need power. Teams have to build, defend and raid factories, not just crates.
- Guns don't: fights can start on the first evening (D115).
- A guided rocket launcher for fights between players, with counterplay for those who carry the right gear.
- Contested regions: what missiles need comes from GregTech's ore veins, aluminium from deep down in the Overworld or from the End, saltpeter and rare earth from the Nether. (Up to v0.4.0, two ores of ours only existed in mountains and in deserts, D69. That is over with D116.)

### 6b.2 Raw materials (D116, D117)

Our mod has no ores and no raw materials of its own. Up to v0.4.0 it had four ores (D69) and everything made from them; Mekanism's and GregTech's take their place. Recipes ask for common tags where there are any (`c:plates/steel`, `c:dusts/aluminium`), so it doesn't matter which mod has made something.

| Material | Where it comes from, the easy ways |
|---|---|
| Steel | Mekanism's metallurgic infuser, on the first evening (OD-39: we leave that shortcut), or GregTech's blast furnaces |
| Control circuits, refined obsidian, ethene | Mekanism |
| Gunpowder, lithium dust | Mekanism (from flint or sulfur; from salt water) and GregTech. Our own recipe for gunpowder is gone, and Mekanism's, which were switched off (D92), work again |
| Aluminium | GregTech's: dust from sapphire in an electrolyzer; bauxite is in the End and in a few veins of the Overworld. Ingots, and so plates, take an electric blast furnace |
| Saltpeter, rare earth | GregTech's: saltpeter from an ore in the Nether or from andesite, rare earth from monazite, also in the Nether, or from redstone ore |
| Circuits, plates, motors, sensors, emitters, batteries | GregTech |
| TNT | Only GregTech's chemical reactor: its default setting `removeVanillaTNTRecipe` stays on (OD-37). All missiles but EMPs and all guided rockets need it |
| Blocks of redstone | The crafting table (D117). GregTech's setting `disableManualCompression` leaves all of vanilla's storage blocks to its compressor, so we bring our own recipe for this one, `fusionfactions:redstone_block`, and `redstone` for the way back. The assembler takes one, and every gun begins with it |

**Worlds from before:** what is left of our ores and materials turns into the other mods' by itself. `registry.OldNames` has the list, as aliases in the registries: bauxite, aluminum, silicon and wafers become GregTech's, niter saltpeter, the ore of rare earth monazite, batteries GregTech's small lithium batteries, lithium dust Mekanism's.

### 6b.3 Power (D66, D67, D59 amended)

- **Combustion generator:** burns furnace fuels into FE, 40 FE/t, for as long as a furnace would burn them. Coal lasts 1600 ticks (64k FE); rocket fuel burns four times as long. Buffer 100k FE. It pauses while its buffer is full, so no fuel is wasted, and pushes up to 2000 FE/t into the blocks around it. A menu shows the fuel, the flame, its output and its energy.
- **Solar panel:** a low panel; 8 FE/t under open sky by day (sky light 15, so glass is fine), half in rain, nothing at night. Buffer 10k FE; pushes into the blocks around it. Right click shows its output.
- **FE cable:** one tier, connects automatically to cables and to any block with the energy capability (ours, Mekanism's, …), carries 2000 FE/t. Cables form a network; whatever is pushed into it is split evenly between the blocks on it that take FE, never back to the block it came from. Up to 4096 cables per network. Cables hold no FE.
- **Charging station:** charges the FE item in its slot (the handheld radar, or any FE item from other mods) at 500 FE/t, from a 50k FE buffer. Hoppers can take items out once they are full.
- `requirePower` now defaults to **true**: launchers, silo, radar, interceptor and all machines need FE. Existing config files keep their old value (`false`) until the admin changes it (`docs/SERVER.md` says so). The interceptor always needs FE (D66). Output, throughput and charging rate are in `[power]`.
- Recipes (crafting table, so power comes before the machines): generator from iron, copper, a furnace and redstone; solar panel from glass panes, steel, a daylight detector and iron; 8 cables from copper and dried kelp; charging station from iron, copper, steel and a redstone block.

### 6b.4 Machines (D70, D87)

Every machine is a block with a menu: input slots, an output slot, a progress arrow and an energy bar (50k FE buffer). It works only while powered (if `requirePower`), pausing without power. Hoppers and pipes insert from the top and sides and extract from the bottom; each input slot holds one kind of item, so a hopper can't fill every slot with the same thing. Machine recipes are datapack recipes (types `fusionfactions:fabricating` and `assembling`, generated with `runData`), so servers can change them.

A recipe is shapeless: its inputs (with counts) can be in any input slots, and **nothing else may be in them**. So recipes differ in the kinds of items they take, not only in amounts (the barrel takes copper, the airframe doesn't). Changing the inputs to another recipe restarts the progress. **Recipe choice** (D87): the button in the assembler and the circuit fabricator lists their recipes. With one chosen, the machine builds only that, and hoppers and pipes only bring its ingredients, each into one slot; "Anything that fits" is the old behavior. JEI's transfer button switches the choice along. The fabricator shows its state in a readout; the assembler's 3×3 grid leaves no room, so its arrow's tooltip shows it.

| Machine | Does | FE/t, ticks |
|---|---|---|
| Circuit fabricator | builds the three chips (below) | 60, 200 (advanced chip 300, military chip 400 at 100 FE/t) |
| Assembler | builds missiles, rockets, interceptor rockets, the missile blocks and the weapons' parts from 3×3 inputs, like a powered crafting table with its own recipes | 40, 100 (missile blocks 200–300; missiles 80 FE/t, 200 / 400 ticks by tier) |

**Gone** (D92): the crusher and the chemical mixer retired in v0.4.0 and were removed in M20, with the recipe types `crushing` and `mixing`. In a world from before, a placed crusher becomes Mekanism's and a chemical mixer GregTech's LV mixer, both empty: what was in them is lost (`docs/SERVER.md` says so).

### 6b.5 Chips, fuels and recipes (D71, D72, D115)

How far a team has to be:

| What | Takes |
|---|---|
| Guns, their parts, ammo, the workbench, our two machines, our power blocks | Vanilla's things and Mekanism's first machines: steel, basic control circuits |
| Tier I missiles, guided and interceptor rockets, designator | GregTech's **LV** age |
| Launcher, radar, interceptor, silo casing and hatch, tier II missiles, tactical helmet, handheld radar | **MV**, for the aluminium's electric blast furnace |
| Silo controller | **HV** circuits |

What only our mod has:

| Material | Recipe | Used for |
|---|---|---|
| Rocket fuel | GregTech's mixer: aluminium dust + 2 saltpeter dust → 2 (30 EU/t, 200 ticks) | tier I missiles, rockets, interceptor rockets, composite fuel; also burns in generators |
| Composite fuel | Mekanism's pressurized reaction chamber: rocket fuel + 100 mB ethene + 100 mB oxygen | tier II missiles (4 each) |
| Basic chip | fabricator: LV circuit + basic control circuit + copper ingot | tier I missiles, rockets, interceptor rockets, designator, advanced chip |
| Advanced chip | fabricator: basic chip + MV circuit + advanced control circuit + rare earth dust | tier II missiles, radar, interceptor, launcher, tactical helmet, handheld radar, implant, military chip |
| Military chip | fabricator: advanced chip + HV circuit + elite control circuit + 2 lithium dust | silo controller (tier III missiles stay crate-only, D57) |
| Airframe | assembler: 4 steel plates + steel frame | missiles (one per tier level), rockets |

Mekanism's control circuits come from the tags `c:circuits/basic`, `/advanced` and `/elite`, GregTech's circuits from `gtceu:circuits/lv`, `/mv` and `/hv`. Our chips aren't in any of them, or they would work as circuits in both mods' recipes. Whether we still need chips of our own is OD-42.

**Recipes:**

- **Missiles** (assembler). Tier I: an airframe, 2 rocket fuel, a basic chip and the payload; tier II: 2 airframes, 4 composite fuel, an advanced chip and a richer payload. Payloads I / II: explosive 2 / 4 TNT; breaching a diamond and TNT / 2 netherite scrap and 2 TNT; EMP 2 lightning rods / 2 lightning rods and 2 redstone blocks; incendiary 4 blaze powder and TNT / 4 blaze rods and 2 TNT. Tier III stays crate-only (D57) unless the owner decides otherwise.
- **Missile blocks** (assembler): designator = spyglass, basic chip, LV emitter, 2 steel plates; launcher = 4 aluminium plates, 2 obsidian, a steel casing (Mekanism's), an advanced chip, a dispenser; 8 silo casing = 4 refined obsidian, 4 steel plates, 4 aluminium plates (20 of each for a silo); silo hatch = 2 casing, an iron trapdoor, 2 aluminium plates, redstone; silo controller = 2 casing, a launcher, a military chip, a redstone block; radar = 4 aluminium plates, an LV sensor, an LV emitter, an advanced chip, a redstone block; interceptor = 4 aluminium plates, 2 LV motors, a dispenser, an advanced chip.
- **Machines** (crafting table): circuit fabricator from steel, redstone, comparators, a diamond and iron; assembler from steel, pistons, a crafting table, iron and a redstone block.
- **Guns** (assembler): barrel = 2 steel + iron + copper; grip = 2 leather + iron; fusion core = basic control circuit + amethyst shard + steel. Ammo (8) = copper ingot + gunpowder + redstone, shapeless at the crafting table. The guns themselves are crafted from the parts (§4.3).

### 6b.6 Rocket launcher (D61–D65)

- A seventh weapon, **legendary-crate-only** (like the sniper and gatling: 25% of legendary crates, on top of their other loot, M15). Its **rockets are their own ammo item** (D65, amends D20), built in the assembler from an airframe, rocket fuel, a basic chip, an LV battery of GregTech's and TNT → 4 rockets (60 FE/t, 200 ticks). Rockets stack to 16.
- **Lock-on** (D61), decided by the server (`weapon.LockOn`): while a player aims down sights, the nearest other player within 96 blocks, within 5° of the crosshair (to their middle or their eyes) and in sight becomes the target. After 1.5 s of keeping them there the launcher locks on. Losing them for more than 0.5 s drops the target; the progress holds meanwhile. The shooter sees brackets close in on the target with "LOCKING n%" and hears beeps that speed up; once locked, red brackets, "LOCKED" and a fast tone. Only players can be locked on to, and only those the shooter can hurt and see (D83): no team mates, creative or invisible players.
- Fire with a lock: the rocket homes on that player, flying 1.5 blocks/tick and turning at most 6° per tick, so dodging sideways at the last moment or getting behind cover beats it. Without a lock it flies straight. It lives for 10 s and bursts when its fuel runs out. Firing leaves a back blast of smoke behind the shooter instead of a tracer.
- **Blast:** entities only, no block damage (D64). 16 damage at the center, falling off over 3 blocks (measured to each entity's hitbox), reduced by cover like a vanilla explosion, and a push away from the center. Its own damage type `fusionfactions:rocket` (an explosion, so Blast Protection counts) with the shooter as the causing entity, so friendly fire rules apply. It ignores the short protection after a hit (D85). The shooter's own blast hurts them too.
- Magazine 1, reload 3 s (60 ticks), one shot per second at most. Workbench fields: reload speed, range (on the launcher it raises the **lock range**, not the rocket's speed), sight. The sights sit on a rail on the seeker unit, left of the tube like on real launchers, so the tube doesn't fill the view while aiming. Third-person pose like the other weapons.
- Lock-on numbers, the turn rate, the blast radius and the radar's use are in the synced config (`[rocketLauncher]`); the launcher's own stats (blast damage, magazine, reload, rocket speed and lifetime …) are in `[weapons.rocket_launcher]` like every weapon's (D75).

### 6b.7 Lock warning gear (D62, D63)

The target only gets a warning if they have one of these:

- **Tactical helmet** (D63): diamond-level protection (3 armor, 2 toughness, diamond durability, repaired with aluminium), built in the assembler from 3 aluminium plates, 2 diamonds, an advanced chip and a glass pane. It has one implant field at the weapon workbench, in the sight field's place; the weapons' fields are hidden while the helmet is in.
- **Threat-warning implant:** built in the assembler from an advanced chip, a gold ingot, 2 redstone and an amethyst shard, installed into the tactical helmet at the workbench (and taken out again there). The helmet's tooltip says whether it has one.
- **Handheld radar:** an FE item (100k FE), built in the assembler from an advanced chip, an LV battery, an LV sensor, 2 aluminium plates and a glass pane, charged at the charging station (or any FE charger). Held in either hand with charge left it warns like the implant and uses 10 FE/t while held, taken once a second. Empty, it does nothing.
- **Threat-warning unit** (D101): a module for the MekaSuit's helmet, built in the assembler from Mekanism's module base and our implant and installed at its modification station. It warns like the implant while it is switched on and the helmet has any charge (`compat.mekanism.MekaSuitModules`).
- **The warning** (`weapon.LockWarning`, `client.ThreatWarningHud`): "LOCK WARNING" with a slow tone while someone is locking on, "LOCKED ON" with a faster tone once they have, "ROCKET INCOMING" flashing with a fast tone while a guided rocket homes on the player. An arrow around the crosshair points towards the shooter (or the rocket).

Players without the gear get no warning: the rocket's sound and smoke trail are all they have.

### 6b.8 Interceptor changes (D66)

- The interceptor **always needs FE and ammo**: one **interceptor rocket** per shot (assembler: airframe, rocket fuel, basic chip → 4 rockets).
- It gets a menu: a rocket slot (stacks of 16, hoppers can fill it but not empty it), the energy gauge and its state (ready, reloading, no power, no rockets, no sky, shut down by an EMP with the seconds left), its loaded tubes, its kills and its range. Right click opens the menu instead of the status message. It runs on the machine base (`power.MachineBlockEntity`), so breaking it spills its rockets.
- Existing interceptors from 0.2.0 keep their FE and stay quiet until they are loaded.

### 6b.9 Missile icons (D68)

The 12 missile inventory icons are redrawn at **32×32** (`tools/missile_icons.py`) as pixel art in the style of vanilla items: a missile flying diagonally with a body in three flat tones and the type's band (as on the 3D model), the tier color on the nose and fins, one to three tier stripes and its flame, outlined in a darker shade of each color, and a round badge in the empty corner with a small pixel symbol for the type (explosive: blast, breaching: drill bit, EMP: lightning, incendiary: flame). The interceptor rocket's icon comes from the same script. Only the inventory icons change; the 3D model stays. (A first 64×64 version with smooth, supersampled edges looked too detailed next to vanilla items; the owner asked for 32×32 and a more Minecraft look.)

---

## 6c. Teams, raids, moderators and the economy

Decided in D93–D100, D106, D107 and D119–D121. The numbers are first defaults, *provisional* until the playtest, and in the synced config.

### 6c.1 Teams (D93)

- `/ff team create <name> [<color>]`, `invite <player>`, `join <team>`, `leave`, `info`, `list`; for the leader also `kick`, `leader`, `color` and `disband`. `/ff` is short for `/fusionfactions` and `t` for `team`, so `/ff t home` works, too.
- They are vanilla teams, so everything that goes by teams keeps working, and so do `/team` and `/tm`. We only store who leads them (`team.TeamData`).
- New teams have friendly fire off. Founding one is announced to everyone.
- Only the leader invites. An invitation lasts 5 minutes and is a message to click on. If the leader leaves, another member takes their place; the last member's leaving ends the team.
- A team that an operator made has no leader: members can leave, and a moderator can appoint one.
- `[teams]`: `playerTeams` (on) and `maxMembers` (0 = any number).

### 6c.2 Raids and status (D95, D96)

- `/ff raid open|close [<minutes>]` overrides the raid windows at once, for that long or until `/ff raid auto`. It is saved with the world (`missile.RaidData`). Missiles in the air still land and a salvo that has begun goes on; a silo that is still counting down stops.
- `/ff status`, for everyone: the next crate, crates that are falling or waiting (as precisely as they were announced), and whether raids are open and until when.

### 6c.3 Moderators (D96)

- The commands for drops, missiles, raids and `goto` need the permission `fusionfactions.moderate`. Operators (level 2) have it, and so do the players on our own list, which admins (level 3) edit with `/ff moderator add|remove|list`. A permission mod can give it instead. Moderators get none of vanilla's operator commands.
- Moderators also set the warps (§6c.6). Money and shops need another permission, which they don't have (§6c.7).
- Coordinates in the lists can be clicked. That puts `/ff goto …` into the chat line, as vanilla does with its own.

### 6c.4 Fights and teleporting (D100)

- For 15 s after hurting another player or being hurt by one, players can't teleport: neither with Mekanism (the teleporter, the portable one and the Meka-Tool's unit) nor home (§6c.5) or to a warp (§6c.6). This also counts for what they ride on.
- Nothing teleports from or to within 64 blocks (horizontal) of a supply drop, from its announcement until the crate is gone.
- Ender pearls, other commands and players in creative mode aren't affected. `[combat]`, `util.TeleportLock`; `compat.mekanism.MekanismTeleports` applies it to Mekanism's teleporters.

### 6c.5 Homes (D106, D107)

- **A team's home** (D106): the leader sets it where they stand with `/ff team sethome` and removes it with `/ff team delhome`. Every member goes there with `/ff team home`. Only members and moderators see where it is (`/ff team info`). It goes when the team goes, also if an operator removes the team, so a later team of the same name gets nothing of it.
- **A player's own home** (D107): `/ff sethome`, `/ff delhome` and `/ff home`, with or without a team. Nobody else can go there or sees where it is. It stays when the player dies or leaves their team.
- In 0.4.0, `/ff home` went to the team's home. Whoever has none of their own is told that the team's is `/ff team home`. There is no plain `/home`, so ours doesn't get in the way of another mod's.
- The rest is the same for both, but the settings are separate, in `[teams]` and in `[playerHomes]`, and so is the waiting time.
- **One of each** (`maxHomes`): setting it again moves it. If a server allows more, they are told apart by names (`/ff sethome <name>`); without a name it is "base". 0 turns them off. If the limit is lowered below what a team or a player has, none of them can be used until enough have been removed.
- **Going home** takes 5 s of standing still (`homeWarmupSeconds`), and then 60 s have to pass until the next time (`homeCooldownSeconds`). Moving more than a block or being hurt interrupts it. Others see particles around whoever is about to leave and hear them go. The rules about fights and supply drops (§6c.4) count from the command until the player leaves.
- **Where:** in any dimension, on solid and safe ground with room to stand. If the place is blocked later, nobody goes there until it is free again or the home is set anew. Not within `radar.intruderRange` (64 blocks) of another team's radar: raiders who got into a base once could otherwise come back whenever they like. The radar only matters when a home is set (D113).
- `home.Homes` has the rules, `team.TeamHomes` and `home.PlayerHomes` the two kinds, `home.HomeTrip` the way there. Teams' homes are saved with the teams' leaders in `team.TeamData`, players' own with the player (`registry.ModAttachments.HOMES`).

### 6c.6 Warps (D119)

- **Places of the server that everyone can go to**, such as a hub or a marketplace. A moderator sets one where they stand with `/ff setwarp <name>` and removes it with `/ff delwarp <name>`. Whoever arrives looks where the moderator looked.
- `/warp <name>` takes a player there, and `/warp` alone lists all of them, to click on. If another mod has a command `/warp`, that one stays and ours is `/ff warp`.
- There can be any number of them, in any dimension, saved with the world (`home.WarpData`).
- **The way there is the one of homes** (`home.HomeTrip`): 5 s of standing still (`warpWarmupSeconds`), then 10 s until the next one (`warpCooldownSeconds`), on safe ground, and not out of a fight or from or to a supply drop (§6c.4). Radars don't matter: moderators know what they do.

### 6c.7 Money and shops (D120, D121)

- **Money** is a number on every player's account, whole amounts only (`shop.Accounts`, saved with the world). It isn't an item, so nobody loses it with their life or in a raid, and nothing can duplicate it. It is also saved whenever a player leaves, together with what they carry, so that nobody has both the goods and the money after a crash. It comes from selling, from other players (`/ff pay <player> <amount>`, only to somebody who is online) and from operators (`/ff money give @a[team=red] 500`, also from a command block): prizes for a tournament, for example. `/ff money` tells players how much they have. `[shop]`: `moneyFormat` ("%s Credits") and `startingMoney` (0).
- **Shops** belong to the server (`shop.Shops`). A shop is a title and a list of offers: so many of an item, what players pay for them and what they get for them, one of the two or both. Shops never run out of goods or money.
  - Items count with their components: a used or enchanted tool isn't what the offer shows, so the shop doesn't buy it.
  - Each shop is a file, `<world>/fusionfactions/shops/<name>.json`. Operators change it in the game, in the shop's own screen (the pencil), or by hand, followed by `/ff shop reload`. What a file has wrong is named, left out and never overwritten. A deleted shop's file stays under another name.
  - The server warns when a shop sells something for less than a shop pays for it. It can't see that something crafted from cheap ingredients sells for more.
- **Terminals** open them: blocks for the hub or the marketplace, made with `/ff shop terminal <name>`. In survival nobody can break one, and nothing blows it up or moves it. They work for everyone within the server's spawn protection, too, where only operators can use other blocks (`mixin.ServerGamePacketListenerImplMixin`). `/ff shop open <name> [<players>]` opens a shop without one, for example from a command block.
- **The screen** (`client.ShopScreen`) has the offers on the left, searchable, and the chosen one on the right with the prices, how many the player has and how often to trade. Shift-clicking something in the inventory shows what the shop pays for it. JEI shows recipes for what a shop deals in, and operators can drag items from it into an offer.
- **Who may:** whoever has the permission `fusionfactions.economy`, which are operators (level 2). Our moderators don't have it: with money or a shop of their own, anybody could give themselves anything.
- **The server decides** (§3.2): the client only says which offer, buying or selling, and how often. The server checks the terminal's distance, the money, the items and the room for them. If the shop has changed since the client saw it, nothing is traded and the player sees the new prices. Every trade and every payment is in the log.
- The terminal's and the screen's textures come from `tools/shop_textures.py`. What the economy may still need is OD-43.

---

## 6d. GregTech

Decided in D108–D111 and D115–D118, built in M19 and M20. What admins and players have to know is in `docs/SERVER.md`.

### 6d.1 Our port (D108)

- Nobody publishes GregTech CEu: Modern for Minecraft 26.x, so we use the owner's port. It has three git repositories, GregTech itself and its libraries ModularUI and Registrate, which are on GitHub (D118). `tools/build_gregtech.py` fetches the commits that `gradle.properties` pins from there and builds them into `.gregtech/maven`; GitHub's build does the same. With `--from <folder>` it takes the port's working folder instead, for trying out what isn't published yet.
- The commit is part of the version (`8.0.0-2197f72e`) and our mod accepts only that one. A jar from the port's own build has the same content but calls itself `8.0.0`, so it is refused.
- License: LGPL-3.0. We depend on it and copy no code or assets. Whoever gets its jar from us must be able to get our port's source code, too, which is what the three repositories are for.

### 6d.2 In a raid (D109–D111)

- **EMP:** GregTech's machines run on an energy of their own, EU, which they keep in parts of the machine ("traits"). As long as they are in an EMP's zone, nothing gets in or out of them (§6.6).
  - Afterwards single machines go on by themselves. **Multiblocks switch themselves off after about half a minute without power, and somebody has to switch them on again.** That is GregTech's rule; its machine controller cover can prevent it.
  - A power substation keeps its store, but the store is lost when its controller breaks, by a missile or by hand (GregTech's rule, too).
- **Blasts:** its machines spill their items; upgrades, fluids and energy are lost. Its chests, tanks, drums and taped crates come out as an item with their contents (D88). None of its blocks is blast-proof (§6.6).
- **Armor** (D110): its suits count like netherite against our weapons (`weapon.ArmorRules`). Their energy shields absorb a part only, which is a data map (`data/fusionfactions/data_maps/damage_type/energy_shield_absorption.json`, `compat.gregtech.EnergyShields`). They work before the armor and a MekaSuit after it, so their 10% of a missile are its 15%. Damage of a missile that hits its target (measured, the last row calculated; a player has 20 health):

  | | Tier I | Tier II | Tier III |
  |---|---|---|---|
  | No armor | 44 | 76 | 108 |
  | Netherite, GregTech's suits without a shield | 24 | 61 | 90 |
  | MekaSuit | 21 | 52 | 77 |
  | QuarkTech with two shields | 20 | 51 | 81 |

- **Machines:** the world accelerator leaves our crates and missile blocks alone (D111). Mekanism's Digital Miner and cardboard box leave GregTech's machines and its power substation alone (D91). GregTech's own miners only take ores.

### 6d.3 Materials (D115–D117)

- Which of its things ours are made of is in §6b.2 and §6b.5: circuits, plates and components for missiles, rockets and the missile blocks, nothing for guns and ammo.
- **Its default settings change recipes that ours build on**, and stay as they are, except for redstone blocks (D117): TNT only comes from its chemical reactor, and iron trapdoors and glass panes take its tools; a furnace makes no charcoal.
- **Steel is one material:** Mekanism's works in GregTech's recipes and the other way around, and so do osmium and uranium. Mekanism makes steel without a blast furnace, which shortens GregTech's first age (OD-39: we leave that).
- **Ores:** in new land it replaces vanilla's ores with its own veins. Mekanism's generate as before.

### 6d.4 Power

- Its cables give FE to every block that takes some, ours and Mekanism's included: 4 FE for each EU. Ours take over from there. They fill the first block on the line before the next one gets anything.
- The other way needs its energy converters, which are switched off by default, so our generators and Mekanism's can't run its machines. GregTech switches them on in dev runs only.

---

## 7. Open decisions

**Blocks** = the milestone (§8) that needs the answer.

### Weapons

None open. All v1 weapon decisions are in §2 (D19–D29), the stats in the config is D75 (was OD-29); armor against weapons is OD-30 under "Later".

### Supply crate

None open (OD-19 → D43).

### Server and faction

None open (OD-23 → D46).

### Phase 2

None open (OD-24 to OD-28 → D47–D59).

### Phase 3

None open (D60–D74). Details in §6b are *provisional* (§10).

### GregTech, Mekanism and M20

None open (OD-33 to OD-41 → D113–D118). The owner left two things as they are: TNT only comes from GregTech's chemical reactor (OD-37), and Mekanism's quick way to steel stays (OD-39). A module for lock warnings in GregTech's helmets (OD-40) waits for OD-30.

### Later

| ID | Question | Options | Recommendation | Blocks |
|---|---|---|---|---|
| OD-30 | Armor against weapons: which armors the server allows, and whether some of them reduce or remove weapon knockback (D9 had armor out of scope) | Vanilla's armor and a few of our own / Mekanism's and GregTech's suits as well, as now (D90, D110) | The owner works on the balance and decides then. Until that, no work on GregTech's helmets (was OD-40) | Later |
| OD-31 | One energy scale with Mekanism (D104). Ours don't fit: a coal gives 64,000 FE in our generator, and Mekanism's best energy cube holds 75,000. GregTech's scale fits ours: our generator's 40 FE/t are 10 EU/t, a third of an LV machine's voltage | Scale our numbers to Mekanism's; our cable, solar panel and charging station could retire then | Wait for its 10.8.0 release, so the numbers are final. The owner looks into it | Later |
| OD-32 | A guide for players with FTB Quests (D105). Its newest NeoForge build is for 26.1.2 (2026-12-23) | — | Wait for its build for 26.4.1. It would be a new dependency, at least of the server's pack. The owner looks into it | Later |
| OD-42 | Our chips and the circuit fabricator (D70, D71). Since D115 a chip is little more than a circuit of GregTech's and one of Mekanism's put together | Leave them / recipes take the two mods' circuits directly, and chips and fabricator go / the assembler goes as well | The second, after the playtest: "if this mod has to do less, it is good" (owner). The assembler has to stay as long as guns shall not need GregTech, whose own assembler does | Later |
| OD-43 | What the economy may still need (D119–D121) | Players offer things to each other, not only to the server / a limit per player and day for what shops buy, against farms / a place without fights around the marketplace / prizes that are paid by themselves, for example for holding a crate | Wait for the playtest, and see how players come by their money | Later |

---

## 8. Milestones

### Phase 1

The supply crate comes first because it is self-contained and proves out the shared plumbing: SavedData, chunk tickets, loot tables, commands and config.

| Milestone | Deliverables |
|---|---|
| **M0 Setup** ✅ *done 2026-10-06* | OD-01 and OD-02 answered. Project created from the 26.3 MDK; NeoForge bumped and pinned; mod ID and package set; `.gitignore`; git repo. Builds, and runs on both `runClient` and `runServer`. |
| **M1 Supply crate MVP** ✅ *done 2026-10-08* | Crate block and block entity, three rarity loot tables (placeholder vanilla loot), falling-crate entity, scheduler with SavedData, location picking, announcements and countdown, chunk ticket, despawn, admin commands, server config. |
| **M2 Weapon framework** ✅ *done 2026-10-08* | Weapon base item, central stats record, ammo item, ammo/reload data components, reload keybind and packet, projectile entity, custom damage type, placeholder sounds, ammo HUD. One working test gun. |
| **M3 Weapon roster** ✅ *done 2026-10-08* | v1 roster (OD-03) with models and textures, recipes (OD-09), balance pass (OD-06). |
| **M4 Weapon modification** ✅ *done 2026-10-08* | Weapon workbench block, menu and screen; 21 upgrade parts; installed-parts data component and effective stats; visible parts on the weapon models; tooltips; game tests (§4.5, D30–D36). |
| **M5 Aiming and controls** ✅ *done 2026-10-08* | Left click fires (trigger packet, server-side firing), right click aims down sights for every weapon, aimed spread and movement, sight upgrade with three tiers and reticles, sniper scope on right click with 3× / 6× (D37–D42). |
| **M6 Integration & polish** ✅ *done 2026-10-08, released as v0.1.0* | Weapons and upgrade parts in crate loot (D43, D44), config documentation (`docs/SERVER.md`, README), version 0.1.0, two-player playtest on a dedicated server, release v0.1.0. No claims integration (D45). |

### Phase 2

| Milestone | Deliverables |
|---|---|
| **M7 Missile core** ✅ *done 2026-10-09* | Designator, missile launcher block and menu, explosive missiles I–II, flight (launch, cruise in SavedData, descent, chunk tickets), block damage rules (§6.6), raid windows, cooldown, optional FE, `[missiles]` config, admin commands, game tests. |
| **M8 Missile types and silo** ✅ *done 2026-10-09* | Breaching, EMP and incendiary missiles; tier III; missile silo multiblock; recipes; tier III missiles in legendary crates. |
| **M9 Counterplay** ✅ *done 2026-10-16* | Radar block with team alerts and launch area, interceptor block, shooting missiles down. |
| **M10 Integration & release** ✅ *done 2026-10-16, released as v0.2.0* | Models and textures pass, `docs/SERVER.md`, two-player playtest on a dedicated server, release v0.2.0. |

### Phase 3

| Milestone | Deliverables |
|---|---|
| **M11 Resources** ✅ *done 2026-10-16* | Bauxite, niter, rare earth and lithium ores (stone and deepslate), raw items, dusts, ingots, world generation with biome limits, `c:` tags, smelting, ore textures, game tests. |
| **M12 Power** ✅ *done 2026-10-16* | Combustion generator, solar panel, FE cable network, charging station, `requirePower` default true, game tests. |
| **M13 Machines and materials** ✅ *done 2026-10-17* | Crusher, chemical mixer, circuit fabricator, assembler with their recipe types; silicon, wafers, chips I–III, rocket fuel, battery, airframe; new recipes for missiles, missile blocks and weapon parts and ammo (D72). |
| **M14 Rocket launcher** ✅ *done 2026-10-17* | Rocket launcher weapon and model, rockets, lock-on, guided rocket, tactical helmet with implant, handheld radar, lock warning HUD and sounds. |
| **M15 Integration & release** ✅ *done 2026-10-17, released as v0.3.0* | Interceptor ammo and menu, 32×32 missile icons, clearer upgrade icons, crate loot, `docs/SERVER.md`, two-player playtest, release v0.3.0. |

### After Phase 3

| Milestone | Deliverables |
|---|---|
| **M16 Silo and air defense** ✅ *done, released in v0.3.1 (2026-12-19)* | Radars and interceptors that work with nobody near (D78); the silo's salvos, countdown, doors, blast-proof walls and building guide (D79); the interceptor as a turret that can miss (D80); loaded missiles visible on launchers; game tests. |
| **M17 Mekanism and the review** ✅ *done, released in v0.4.0 (2026-12-23)* | A review of the whole mod with 126 findings, all fixed; Mekanism 10.8.0 as a required dependency, built from source (D81); weapons against MekaSuits (D90), Mekanism's machines against our blocks (D91), storage in blasts (D88), the EMP blackout (D89) and one chain of materials (D92); game tests in GitHub's build. |
| **M18 Teams, raids and fair fights** ✅ *done, released in v0.4.0 (2026-12-23)* | Teams players make themselves (D93), battle reports (D94), announced raids and `/ff status` (D95), the raid switch and moderators (D96), calls for help from air defense (D97), the intruder alarm (D98), holding a crate (D99), the teleport lock (D100), the MekaSuit's threat-warning unit (D101), numbers in tooltips (D102), headshots on prone players (D103), team homes (D106); game tests. |
| **M19 GregTech** ✅ *done, released in v0.5.0 (2026-12-25)* | GregTech, in the owner's port, as a required dependency built from source (D108); what has to come with it: the EMP (D109), its energy shields (D110) and its world accelerator (D111), storage in blasts and the Digital Miner (D88, D91); game tests. |
| **M20 Materials, warps and shops** ✅ *done, released in v0.5.0 (2026-12-25)* | The published Mekanism (D114); our ores, materials, crusher and chemical mixer are gone, missiles take GregTech's parts and guns don't (D115, D116); redstone blocks by hand (D117); GregTech's port from GitHub (D118); warps (D119), money (D120) and shops with terminals (D121); game tests. Not playtested yet. |

---

## 9. Technical notes for Minecraft 26.x (for the coding agent)

**Your training data may predate these versions. Do not write 1.20 / 1.21.1-era API calls from memory without checking them against the actual 26.4 sources in the dev environment.**

### Versions

- Version scheme is `YY.D.H`: year, drop, hotfix. `26.4` is the fourth drop of 2026. `1.21.11` was the last `1.x` version.
- NeoForge versions follow it: `26.4.1.x(-beta)`.

### Code and mappings

- Since 26.1 the game ships **unobfuscated**, with Mojang's real names, including parameter and local-variable names. No Yarn or Parchment mappings are needed.
- `ResourceLocation` was renamed to **`Identifier`** in 1.21.11.
- Mods built for 1.21.11 or older do not work on 26.x, not even as compile-only dependencies.

### Documentation

- docs.neoforged.net currently only covers up to **26.1**.
- For anything changed since then, read the **migration primers** (one per version, 1.21.2 through 26.4): <https://github.com/neoforged/.github/tree/main/primers>. They are written against vanilla using official names.

### Primer highlights relevant to this project

- **26.1:** Java 25 and deobfuscation; data component initializers for items; item instances and stack templates; removal of the old block and item renderers; SavedData changes; container screen changes; loot type unrolling; validation overhaul.
- **26.2:** large rendering overhaul (Vulkan backend, vertex formats rewritten, GUI reorganization, feature rendering); more resource keys.
- **26.3:**
  - LWJGL now uses **SDL instead of GLFW**, so key codes changed; use `InputConstants`.
  - "Renderpearl" client rendering changes; item quads.
  - Reloadable datapack registries.
  - New loot data types; number providers split into int and float; loot condition and function changes.
  - Command response changes.

### Learned while building M1 (verified against 26.3 sources)

- **Config types:** FML 12 has `LOCAL`, `CLIENT`, `SYNCED` and `STARTUP`. There is no `SERVER` type any more; `SYNCED` is the per-server one.
- **SavedData** is codec-based (`SavedDataType` with an `Identifier`, a constructor and a `Codec`). Server-wide data lives in `MinecraftServer.getDataStorage()`, not in the overworld's storage. A namespaced ID is saved as `data/<namespace>/<path>.dat`.
- **Loot tables** are a reloadable registry. `LootTableProvider` is a `SingleRegistryBootstrap`; generate it with `GatherDataEvent.createReloadableRegistryObjects(new RegistrySetBuilder().add(Registries.LOOT_TABLE, ...))`. Counts use `ContextIntProviders`, and the JSON uses `modifier` instead of `functions`.
- **Chunk tickets:** `TicketController.forceChunk` uses vanilla's `FORCED` ticket (persists, loads and simulates). Mod tickets don't show up in `/forceload query`.
- **Dedicated server:** spawn chunks are no longer kept loaded, and the server stops ticking after `pause-when-empty-seconds` (default 60) with nobody online.
- **Renamed or moved:** `PushReaction.IMMOVEABLE` (no `BLOCK`), `BlockEntityTypes` / `EntityTypes` hold the vanilla constants, the world spawn is `server.getRespawnData().globalPos()`, `Player.playNotifySound` is gone (send a `ClientboundSoundPacket`), and `Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)` is permission level 2.
### Learned while building M2 (verified against 26.3 sources)

- **Keys:** the keyboard input type is `InputConstants.Type.KEYBOARD` (no `KEYSYM`). Key categories are `KeyMapping.Category` records, registered with `RegisterKeyMappingsEvent.registerCategory`; the label key is `key.category.<namespace>.<path>`.
- **HUD:** `GuiLayer` draws to a `GuiGraphicsExtractor` (`text(...)`, colors are ARGB and need the alpha byte). The F1 state is `Minecraft.gui.hud.isHidden()`, and mod layers are not hidden automatically.
- **Items:** the `minecraft:use_effects` component (`UseEffects`) controls the slowdown while an item is in use (default 20% speed, no sprinting). Data component types can be built with `ignoreSwapAnimation()`. NeoForge registers data component types before items, so `Item.Properties.component(...)` can use our own types.
- **Damage:** the `minecraft:bypasses_cooldown` damage-type tag exists and is checked in `LivingEntity`. `ServerPlayer.hurtServer` checks team friendly fire against `source.getEntity()`, so the shooter as causing entity is enough.
- **GameTests** are registry entries: functions in `Registries.TEST_FUNCTION` (a `DeferredRegister`), tests via `RegisterGameTestsEvent.registerTest` with a `FunctionGameTestInstance` and `TestData`. `minecraft:empty` is a 1×1×1 structure. Only the structure's chunks tick, so force-load any extra chunks a test uses (the runner un-forces them after the batch). Use `makeMockServerPlayer(GameType)`; mock players aren't ticked by the server.
- **Sounds:** our `sounds.json` can point at vanilla sound files, which is how the placeholder weapon sounds work.
### Learned while building M3 (verified against 26.3 sources)

- **Startup config:** the `STARTUP` config type loads as soon as it's registered, before datapacks. That makes it the right place for anything a recipe or loot condition reads. `SYNCED` only loads in `ServerLifecycleHooks.handleServerAboutToStart`, after the datapacks.
- **Recipes** are a reloadable registry like loot tables: generate them with `RecipeProvider.asBootstrap(...)` in `createReloadableRegistryObjects`. NeoForge conditions still work: `output.withConditions(ICondition)` writes `neoforge:conditions`, and custom conditions are a `MapCodec` registered in `NeoForgeRegistries.Keys.CONDITION_CODECS`.
- **Armor piercing:** `LivingIncomingDamageEvent` is the only event early enough to change the armor reduction, via `DamageContainer.addModifier(Reduction.ARMOR, ...)`. Vanilla armor: `realArmor = clamp(armor − damage / (2 + toughness / 4), 0.2 × armor, 20)`, reduction `realArmor / 25`. A newly equipped armor piece only counts after a tick.
- **Item models:** cuboid `elements` allow free rotation on any axis and `light_emission` from 0 to 15. The model must fit in −16..32 on every axis. Display transforms apply translation (in pixels), then rotation, then scale. First person looks along −z. A custom arm pose comes from `IClientItemExtensions.getArmPose`, registered with `RegisterClientExtensionsEvent`. `CROSSBOW_HOLD` turns the holding arm 0.3 rad inward (`AnimationUtils.animateCrossbowHold`).
- **Client input:** `ComputeFovModifierEvent` for zoom and `CalculatePlayerTurnEvent` for mouse sensitivity. Turn speed is `(sensitivity × 0.6 + 0.2)³ × 8` (`MouseHandler`). `RenderGuiLayerEvent.Pre` (cancel by layer name, e.g. `VanillaGuiLayers.CROSSHAIR`) hides vanilla HUD parts, and cancelling `RenderHandEvent` hides the first-person hand and item.
- **GameTests run concurrently in one world.** Give each test a backstop wall and filter projectiles by owner, or stray bullets from one test hit another test's targets.
### Learned while building M4 (verified against 26.3 sources)

- **Sounds:** a variable-range `SoundEvent` played with volume ≤ 1 is only sent to players within **16 blocks** (`SoundEvent.getRange`). The client fades a sound out linearly to `attenuation_distance` × max(volume, 1); a volume below 1 makes it quieter but does not shorten that distance. For a per-shot range, send your own payload and play a `SimpleSoundInstance` whose `getOrResolve` swaps in a `Sound` with a different attenuation distance.
- **Server-to-client payloads** can be registered in common code with `playToClient(type, codec)` and no handler; the client adds the handler with `RegisterClientPayloadHandlersEvent`. `PacketDistributor.sendToPlayersNear` sends by distance.
- **Menus and screens:** `MenuType` registers with `new MenuType<>(Constructor::new, FeatureFlags.VANILLA_SET)`, screens with `RegisterMenuScreensEvent`. Screens draw in `extractBackground` / `extractLabels` / `extractTooltip` (the 26.2 GUI rename). A slot's empty icon is `Slot.getNoItemIcon()`, a sprite under `textures/gui/sprites/`. A container can be a live view of an item's component (`workbench.UpgradeFields`): vanilla's click code only uses `setItem` / `removeItem`, so `getItem` may return a fresh copy.
- **Item model properties:** custom range-dispatch properties register with `RegisterRangeSelectItemModelPropertyEvent`, which also fires in the data run, so `ItemModelUtils.rangeSelect` / `composite` / `EmptyModel.Unbaked` can generate item definitions that use them.
- **Item names:** `Item.Properties` sets `item_name` after the component initializer, so a colored name needs an override of `Item.getName(ItemStack)`.
- **Config lists:** `defineList(path, default, newElement, validator, ModConfigSpec.Range.of(n, n))` checks the list length. Values can be read before the config is loaded through `getDefault()` (check `SPEC.isLoaded()`).
- **Block loot:** `BlockLootSubProvider` needs `getKnownBlocks()` overridden to the mod's own blocks. Its constructor takes the feature flags (`FeatureFlags.REGISTRY.allFlags()`).
- **GameTests:** `makeMockServerPlayer` players have no connection, so anything that sends them packets (e.g. putting items back in their inventory) crashes. Mark them removed to take the "drop at their feet" path instead.
### Learned while building M5 (verified against 26.3 sources)

- **Attack button:** `InputEvent.InteractionKeyMappingTriggered` (with `isAttack()`) fires for both the first click and continued mining; cancel it and `setSwingHand(false)` to stop hitting, mining and swinging. Read the key with `options.keyAttack.isDown()`. While the player uses an item, vanilla already skips mining and swallows attack clicks.
- **First-person item position:** `IClientItemExtensions.applyForgeHandTransform` replaces vanilla's arm transform and swing (return true). The item is then drawn at hand + display translation + scale × (model point / 16 − 0.5); the hand renders with a fixed 70° FOV, unaffected by zoom.
- **Renamed in 26.x:** `PlayerRenderState` is in `net.minecraft.client.renderer.state.level`; the open screen is `Minecraft.gui.screen()`.
- **Client resources:** reload listeners register through `AddClientReloadListenersEvent.addListener(id, listener)`.
- **Non-saved player state:** a NeoForge `AttachmentType` without a serializer lives on the entity and is gone after death or logout.
- **Never compare item stacks by identity on the client.** When the server changes a stack's components (every shot, every loaded round), the client gets a new `ItemStack` object, applied between render frames. `player.getUseItem()` only catches up on the next tick (`LivingEntity.updatingUsingItem`, which keeps the use going while the item type matches). Check the hand and the item type instead.
- If your knowledge stops around 1.21.1, also skim the 1.21.2 – 1.21.11 primers. Rendering, item models and GUIs changed a lot in that span.

### Learned while building M7 (verified against 26.3 sources)

- **Energy** moved to NeoForge's transfer API: `Capabilities.Energy.BLOCK` is a `BlockCapability<EnergyHandler, Direction>` (no `IEnergyStorage`). `SimpleEnergyHandler` is a ready buffer (`serialize` / `deserialize` to a `ValueOutput` child), and changes go through transactions (`Transaction.openRoot()`); `onEnergyChanged` fires on commit. Register with `RegisterCapabilitiesEvent.registerBlockEntity`.
- **Explosions:** `ServerExplosion` keeps its ray casting private. For a custom blast, compute the blocks yourself, but build a `ServerExplosion` anyway and pass it to `EventHooks.onExplosionStart` (cancellable) and `onExplosionDetonate` (mods edit the block and entity lists), so claim mods see it. `BlockState.onBlockExploded` sets air (container block entities spill their contents in `preRemoveSideEffects`, shulker boxes don't). Players get explosion knockback and effects through `ClientboundExplodePacket`.
- **Menus with extra data:** `IMenuTypeExtension.create((id, inventory, buffer) -> ...)` and `player.openMenu(provider, pos)` (writes the position). Menu data slots (`ContainerData`) are synced as **shorts**: clamp or scale larger numbers. Menu buttons: `clickMenuButton` on both sides, the screen sends `gameMode.handleInventoryButtonClick`.
- **Items in entity renderers:** `ItemModelResolver.updateForNonLiving(state, stack, ItemDisplayContext.NONE, entity)` and `ItemStackRenderState.submit`. An item definition can pick a flat model for inventories and a 3D one elsewhere with `ItemModelGenerators.createFlatModelDispatch`. Rotate a `PoseStack` with `rotateDegrees(Axis.XP, angle)`.
- **Entities are drawn only if their render section is compiled and visible** (`LevelExtractor.isEntityVisible`), on top of `shouldRenderAtSqrDistance`. Thin models are hard to see beyond ~30 blocks; trails of long-lived particles (`CAMPFIRE_COSY_SMOKE`) with `alwaysShow` carry the visibility.
- **Heightmaps** of unloaded chunks read as the world's bottom: load the chunk (`level.getChunk`) before `getHeightmapPos`.
- **Player messages:** `sendOverlayMessage` (action bar) and `sendSystemMessage`.
- **Config:** `defineListAllowEmpty` for lists that may be empty. Two config options with the same leaf name share one translation key (`fusionfactions.configuration.<name>`).
- **GameTests:** the framework's own test block sits at the test's origin; keep things that fall from the sky off that column.

### Learned while building M10 (verified against 26.3 sources)

- **Block models can only use block-atlas textures** (`textures/block/…`); a block model part with an item texture is rejected (`SimpleModelWrapper.findNonBlockSprites`). The block and item atlases are separate since 1.21.11.
- **Models drawn by a renderer:** register them with `ModelEvent.RegisterStandalone` (`StandaloneModelKey` plus `SimpleUnbakedStandaloneModel.simpleModelWrapper(id)` for a `BlockStateModelPart`), get them with `ModelManager.getStandaloneModel(key)`, and draw them with `SubmitNodeCollector.submitBlockModel(pose, Sheets.cutoutBlockItemSheet(), parts, tints, light, overlay, outline)`. This works in entity and block entity renderers.
- **Block entity renderers** have the same extract/submit split as entity renderers (`createRenderState`, `extractRenderState`, `submit`), register with `EntityRenderersEvent.RegisterRenderers.registerBlockEntityRenderer`. Animation state that the server doesn't need (the radar dish's angle) can live in a field of the block entity, updated by a client ticker.
- **Blocks smaller than a cube** need `Properties.noOcclusion()` and a `getShape` override.

### Learned while building M11 (verified against 26.3 sources)

- **Configured features are gone as a separate type:** `Registries.FEATURE` (`worldgen/feature`) holds the configured feature itself, e.g. `new OreFeature(List<BlockReplacement>, size)`; `PlacedFeature` points at a `Holder<Feature>`. Generate them, the placed features and NeoForge biome modifiers (`BiomeModifiers.AddFeaturesBiomeModifier`) with `GatherDataEvent.createWorldRegistryObjects`.
- **Render layers come from the texture:** each quad picks solid, cutout or translucent from its sprite's transparency. A two-element model (vanilla stone or deepslate, then a transparent overlay) makes an ore without copying vanilla's textures, like the grass block's side overlay.
- **Recipe IDs:** `RecipeBuilder.save(output, String)` parses the id in the `minecraft` namespace, which the mod-filtered datagen drops. Save with a `ResourceKey` in our namespace.
- NeoForge applies biome modifiers before game tests run, so `Biome.getGenerationSettings().features()` shows the added features.

### Learned while building M12 (verified against 26.3 sources)

- **Fuel is a data component:** `DataComponents.COOKING_FUEL` (`CookingFuel`, with a `ResolvableInt` burn time resolved against a loot context, `BaseContainerBlockEntity.getLootContext(level, stack)`). There is no fuel map any more; an item becomes fuel by having the component.
- **Transaction-aware state:** extend `SnapshotJournal` and call `updateSnapshots(transaction)` before changing the state (the cable network's per-tick throughput), so simulated transfers roll back.
- **Block capabilities without a block entity:** `RegisterCapabilitiesEvent.registerBlock(capability, (level, pos, state, blockEntity, side) -> …, blocks)`. Item energy: `ItemAccess.forStack(stack).getCapability(Capabilities.Energy.ITEM)`.
- **Time of day lives in world clocks** (`server.clockManager()`); `ServerLevel.setDayTime` is gone. `/time set noon` still works.
- `canSeeSky` is sky light 15, which the light engine updates a tick or so after a block changes.
- `BlockModelGenerators.createFurnace(block, TexturedModel.ORIENTABLE_ONLY_TOP)` makes a facing block with a lit front (`_front`, `_front_on`, `_side`, `_top`); `MultiPartGenerator` with `condition().term(...)` makes pipe-like blocks.



### Learned while building M13 (verified against 26.3 sources)

- **Recipes:** `RecipeSerializer` is a record of a `MapCodec` and a `StreamCodec`; `RecipeType.simple(id)` makes a type (register both with `DeferredRegister`). A recipe returns an `ItemStackTemplate` result (`create()` makes the stack), a `PlacementInfo` (`NOT_PLACEABLE`) and a `RecipeBookCategory`, which is a registry entry (`Registries.RECIPE_BOOK_CATEGORY`). Machines look recipes up with `RecipeManager.createCheck(type)`; `ServerLevel.recipeAccess()` is the recipe manager.
- NeoForge's `SizedIngredient` (`NESTED_CODEC`: `{"ingredient": …, "count": n}`) is an ingredient with a count. `RecipeOutput.accept(key, recipe, null)` saves a recipe without an unlock advancement.
- The data run deletes generated files it no longer writes (old crafting recipes vanish when they move to a machine).

### Learned while building M15 (verified against 26.3 sources)

- **Loot:** a `group` entry (`EntryGroup`) only adds its children as candidates, of which a pool roll still picks one. To give several items together, use an inline table (`NestedLootTable.inlineLootTable(LootTable)`) with a pool each.
- **Game tests:** an entity that moves into a chunk that doesn't tick stops; force-load every chunk a test's entities cross, sideways too.
- Block entities that are a `Container` spill their items when broken (`BlockEntity.preRemoveSideEffects`), with no code of our own.

### Learned while building M14 (verified against 26.3 sources)

- **Armor:** an `ArmorMaterial` record (durability, defense per `ArmorType`, toughness, repair tag, `ResourceKey<EquipmentAsset>`) and `Item.Properties.humanoidArmor(material, type)`. The worn look is `assets/<ns>/equipment/<name>.json` (`{"layers": {"humanoid": [{"texture": "<ns>:<name>"}]}}`), whose texture is `textures/entity/equipment/humanoid/<name>.png` in the vanilla 64x32 layout. Enchanting and trims come from the `minecraft:head_armor` (etc.) item tag.
- **FE items:** `RegisterCapabilitiesEvent.registerItem(Capabilities.Energy.ITEM, (stack, access) -> new ItemAccessEnergyHandler(access, component, capacity, maxInsert, maxExtract), item)` keeps the energy in an `Integer` data component.
- **HUD markers on entities:** `GameRenderer.projectPointToScreen(point)` gives normalized screen coordinates (-1..1); check the camera's `forwardVector()` first, points behind the camera project mirrored. The GUI pose (`graphics.pose()`, a JOML `Matrix3x2fStack`) can rotate fills, e.g. an arrow.
- **Pushing entities:** `Entity.push` sets `needsSync`, which replaced `hurtMarked`, so players get the motion too. `ServerExplosion.getSeenPercent(center, entity)` is public for cover checks.
- **Entities moved only by the server** get their new positions between client ticks, so `x - xo` is zero on the client. Draw them from a synced rotation instead (set `yRot`/`xRot` on the server; `Projectile.updateRotation` eases them, so set them directly).
- **Hidden slots:** `Slot.isActive()` false hides a slot from drawing, hovering and clicks in the screen, so two slots can share a position (the implant field and the sight field).
- **Mock players** in game tests aren't in the level (`level.players()`, `getEntity`) and have no connection, so lock-on between players can only be checked geometrically there; the full chain needs two clients.
- **Trigger timing:** pressing and releasing the trigger within one client tick fires nothing, because the server fires from its player tick while the trigger is held. Real clicks span a tick.

### Learned while bumping NeoForge to 26.3.0.86 (2026-10-17)

- **Datapack registry entries** (loot tables, recipes, world gen, biome modifiers) are no longer generated from `GatherDataEvent.createReloadableRegistryObjects` / `createWorldRegistryObjects`. They come from `GatherDataRegistryEntriesEvent` (mod bus, fired before the providers), which has `add(registry, bootstrap)`, `lootTable(...)` and `recipe(...)` and sorts the layers itself. Only the mods given with `--mod` are written.
- **Recipes on the client:** since 1.21.2 recipes stay on the server. A mod asks NeoForge to send a recipe type with `OnDatapackSyncEvent.sendRecipes(type)`; the client gets them in `RecipesReceivedEvent` (also in single player). JEI listens to that event with the lowest priority and only starts afterwards, so a normal listener can store the recipes for a JEI plugin; JEI's API doesn't expose them.
- **JEI 31 on 26.3:** categories extend `AbstractRecipeCategory` with an `IRecipeHolderType.create(vanillaType)`; slots are placed at the item position (the background is drawn 1 px outside, like vanilla slots); `addAnimatedRecipeArrowWidget` replaces `addAnimatedRecipeArrow`. `Ingredient.items()` is deprecated in favour of `SlotDisplay`, which has no count, so a counted input still needs `items()`.
- **Shared block and item tags** moved to `Tags.BlockItems` (`BlockItemTagId`, `.item()` / `.block()`); the old `Tags.Items.SANDS`, `OBSIDIANS`, `STORAGE_BLOCKS_*`, `GLASS_*` are deprecated for removal in 26.4.

### Learned while building the weapon config and the pellets (2026-11-07, verified against 26.3 sources)

- **Small entities are only drawn close by:** `Entity.shouldRenderAtSqrDistance` allows the bounding box size × 64 blocks (× the entity distance setting), which is 8 blocks for a 0.125-block bullet. Override it.
- **Billboards:** rotate the pose by `CameraRenderState.orientation`, then `SubmitNodeCollector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(texture), (pose, buffer) -> …)` (like `DragonFireballRenderer`). `CameraRenderState.pos` is the camera's position; `EntityRenderState.x/y/z` the entity's interpolated one. `entityTranslucentEmissive` doesn't write depth (it is for overlay layers). `getBlockLightLevel` returning 15 makes an entity full bright.
- **Config in game tests:** `ModConfigSpec.getValues().get(List.of("section", "key"))` finds a value; `ConfigValue.set` changes the loaded value without saving the file or firing events, so a test can change one and put it back.
- The config screen shows an entry's comment as its tooltip when there is no `<key>.tooltip` translation.

### Learned while building M16 (2026-12-11, verified against 26.3 sources)

- **Block entities tick further out than entities:** around a forced chunk, block entities still tick one chunk further, but entities don't. A block there that spawns a projectile sees it freeze in place. `ServerLevel.isPositionEntityTicking(pos)` tells.
- **`TicketController.forceChunk` loads the chunk synchronously** (`level.getChunk`), so spread many of them over ticks. `BlockEntity.onLoad` (NeoForge) runs when a block entity is placed or loaded, `preRemoveSideEffects` only when its block really goes.
- **Syncing a block entity:** `getUpdatePacket` (`ClientboundBlockEntityDataPacket.create(this)`), `getUpdateTag`, and `level.sendBlockUpdated(...)` on a change. The client reads both with `loadAdditional`.
- **Block entity renderers** are culled by `getRenderBoundingBox` (the block itself by default) and hidden beyond `getViewDistance` (64). Inside an opaque block the light is 0: use `LightCoordsUtil.getLightCoords(level, pos.above())`. Items draw with `ItemModelResolver.updateForTopItem(state, stack, ItemDisplayContext.NONE, level, null, 0)`.
- **Outlines in the world:** `Gizmos.cuboid(pos, padding, GizmoStyle.strokeAndFill(...)).setAlwaysOnTop()`, called from a client tick, shows for that tick, also through blocks.
- **One particle with a direction:** `sendParticles` with a count of 0 takes the three spreads as direction and the speed as speed. Colored blobs: `DustParticleOptions(color, scale)`; `FLASH` needs a `ColorParticleOption`.
- **Location-dependent blast resistance:** override `getExplosionResistance(state, level, pos, explosion)` (NeoForge's `IBlockExtension`).
- **A client without a window:** `SDL_VIDEO_DRIVER=offscreen ALSOFT_DRIVERS=null ./gradlew runClient` renders off-screen on the GPU and is silent. With a temporary client tick hook that calls `Screenshot.grab`, and RCON for commands, the agent can look at the game without opening anything on the owner's desktop.

### Learned while updating to Minecraft 26.4 (2026-12-19, verified against 26.4 sources)

- **Block sounds:** `SoundType` is replaced by `BlockSoundSets` (`net.minecraft.world.level.block.sounds.BlockSoundSets`, e.g. `BlockSoundSets.METAL`, `BlockSoundSets.DEEPSLATE`).
- **Math:** `Mth.clamp` is removed; use standard Java `Math.clamp`.
- **Commands:** `Commands.LEVEL_GAMEMASTERS` moved to `CommandPermissionLevels.LEVEL_GAMEMASTERS`. Raw Brigadier argument types like `IntegerArgumentType` now fail at runtime inside `SerializableArgument.castOrThrow`; use Minecraft's wrapper (`net.minecraft.commands.arguments.IntegerArgument`).
- **Block entities & menus:** `BlockEntity.getUpdateTag` now takes `HolderGetter.Provider` instead of `HolderLookup.Provider`. `IPlayerExtension.openMenu(MenuProvider, BlockPos)` is gone; override `IMenuProviderExtension.writeClientSideData(AbstractContainerMenu, RegistryFriendlyByteBuf)` on the `MenuProvider` and call plain `player.openMenu(provider)`. `Slot` constructors now require a `Slot.Section` (`INPUT`, `RESULT`, `CONTAINER`, etc.).
- **Explosions:** `FluidState.getExplosionResistance()` takes no arguments. `ClientboundExplodePacket` dropped its `Optional<Vec3> playerKnockback` parameter (now 6 args with `Optional<ParticleOptions>` and `Optional<Holder<SoundEvent>>`); push players with `entity.isPushedByExplosions()` + `ClientboundAddEntityMotionPacket` to controlling `ServerPlayer`, matching vanilla `ServerExplosion`.
- **Client registries:** `EntityRenderersEvent.RegisterRenderers`, `RegisterMenuScreensEvent`, and `RegisterRangeSelectItemModelPropertyEvent` are replaced by client registries (`ClientRegistries` / `DependentDeferredRegister.createEntityRenderers`, `createBlockEntityRenderers`, `createMenuScreens`, and `DeferredRegister.create(ClientRegistries.RANGE_SELECT_ITEM_MODEL_PROPERTY_TYPE, MODID)`).
- **HUD & screens:** `RegisterGuiLayersEvent` / `RenderGuiLayerEvent` / `VanillaGuiLayers` / `GuiLayer` are renamed to `RegisterHudLayersEvent` / `RenderHudLayerEvent` / `VanillaHudLayers` / `HudLayer`. `HudLayer.render(GuiGraphicsExtractor)` drops `DeltaTracker` (read `graphics.deltaTracker()`). `RenderPipelines.GUI` / `GUI_TEXTURED` became `GuiPipeline.DEFAULT` / `GuiPipeline.TEXTURED`. `Screen` / `AbstractContainerScreen` use single-arg `extractBackground(graphics)`, `extractLabels(graphics)`, and `extractRenderState(graphics)` (read `graphics.mouseX()`/`mouseY()`), `extractTooltip` is gone, and `hoveredSlot` is replaced by `getHoveredSlot()` returning a `SlotWidget` (`slotWidget.slot()`).
- **Hand transforms & sounds:** `IClientItemExtensions.applyForgeHandTransform` was renamed to `applyCustomHandTransform`. `SimpleSoundInstance.forUI` requires `Holder<SoundEvent>`. `AbstractSoundInstance.getOrResolve` and `SoundManager.EMPTY_SOUND` were replaced by `resolveAndSelectSound(SoundManager)` returning `boolean`.
- **Datagen:** `GatherDataEvent.createProvider` was renamed to `addProvider`, and `ModelProvider` now takes only `(PackOutput)`.
- **JEI 32 on 26.4:** `jei-26.4-*` `32.5.0.14` required zero code changes to `client.compat.jei`, still initializes after `RecipesReceivedEvent`, and registers all 4 machine categories on a dedicated server.

### Learned while building M17 (2026-12-23, verified against the 26.4.1 and Mekanism sources)

- **Mixins:** `fusionfactions.mixins.json` is listed in `neoforge.mods.toml`; the names are readable, so there is no refmap. Mekanism's classes can be targets as well. `defaultRequire` 1 makes a mixin that no longer fits stop the game instead of doing nothing.
- **Mouse buttons are numbered by SDL:** left is **1**, not 0. Use `InputConstants.MOUSE_BUTTON_LEFT`.
- **Switching off another mod's recipe:** a file at the same path with `{"neoforge:conditions": [{"type": "neoforge:never"}]}`. Its unlock advancement is a hard reference to it, so that needs the same file, or the server refuses to start ("Unbound values in registry … recipe"). Our data files win because `neoforge.mods.toml` orders us `AFTER` Mekanism.
- **Generated data that refers to another mod's datapack entries** (Mekanism's chemicals): look the key up while the world layer is built (`context.<Chemical>lookup(MekanismRegistries.Keys.CHEMICAL).getOrThrow(ChemicalIds.OXYGEN)`, `DataGenerators.chemicals`); the recipes built after it can then refer to it.
- **Recipes that the recipe book can't show** should return `true` from `isSpecial()`, or the server logs a warning about each of them at the start.
- **Container screens:** `SlotGroup` takes mouse clicks before the screen's own widgets, and the clicked slot is looked up after the click has been handled. A list drawn over slots has to take the click first and hide the slots (`Slot.isActive`).
- **Held items are sent whole to every nearby client**, with all their components (`ClientboundSetEquipmentPacket`). What others shouldn't know (a designator's target, the rounds in a gun) has to be taken out there (`mixin.ClientboundSetEquipmentPacketMixin`).
- **Shields:** `LivingShieldBlockEvent.shieldDamage()` is −1 as long as nobody has set it.
- **Mekanism:**
  - Machines refill from their slots, cables and neighbors within the same tick, so taking their energy away does nothing by itself (§6.6).
  - Machines set by `/setblock` or `helper.setBlock` have no side settings, and larger machines lack their other parts: call the block's `setPlacedBy`. Personal storage is only placed while sneaking.
  - What it does to a block when it is moved, mined or broken is decided by tags: `c:relocation_not_supported`, `mekanism:miner_blacklist`, `mekanism:cardboard_blacklist`, `c:teleporting_not_supported` (entities).
  - Recipe builders for its machines are in `mekanism.api.datagen.recipe.builder` and need `unlockedBy`.
  - Its generators give power only in front, the solar generator only below, the advanced solar and the wind generator on both sides.
- **Dev server:** the whitelist is on by default since 26.4.1.

### Learned while building M18 (2026-12-23, verified against the 26.4.1 and Mekanism sources)

- **Commands:** `requires` only takes checks from `Commands.hasPermission(...)` or `PermissionAPI.requires(node)` ("Unsupported predicate" at the start otherwise). Suggestions of our own have to come from `SuggestionProviders.serverOnly(...)` ("Invalid suggestion type"). `SharedSuggestionProvider` is now `SuggestionContext`.
- **Clickable commands:** `ClickEvent.RunCommand` with a command that needs a permission opens a warning on the client. Vanilla uses `SuggestCommand` for its coordinates.
- **`PermissionNode`** default resolvers get a `PermissionSetSupplier`; that is where a list of our own can count.
- **Online test players:** `PlayerList.placeNewPlayer` with a `Connection` in an `EmbeddedChannel` makes a player who is really online (`gametest.TestPlayers`). It needs `NetworkRegistry.configureMockConnection(connection)`, or sending our payloads crashes the server. Joining gives it the abilities of the server's game mode. It can't be hurt for the first 60 ticks, until the server stops waiting for its client to load.
- **Mekanism modules:** a `ModuleData` in `MekanismRegistries.Keys.MODULES`, the data map `mekanism:supported_modules` for which gear takes it, `textures/item/module/<name>.png` in our namespace, and the texts `module.<namespace>.<name>` and `description.<namespace>.<name>`. The item is always `mekanism:module` with a component; `IModuleHelper.asTemplate` makes one for a recipe.
- **Mekanism's teleports** post `MekanismTeleportEvent` (cancellable), not for passengers. The teleporter block posts it again every tick while somebody stands in it.
- **Removed teams:** no event tells mods that a team is gone. Every way of removing one ends in `ServerScoreboard.onTeamRemoved` (`mixin.ServerScoreboardMixin`).
- **Safe places to arrive:** `DismountHelper.findSafeDismountLocation(EntityTypes.PLAYER, level, pos, true)` finds solid ground with room to stand and nothing that hurts in a block, or returns null. Vanilla uses it for beds and respawn anchors.
- **Loading a chunk without stopping the server:** `ServerChunkCache.addTicketAndLoadWithRadius(TicketType.PLAYER_SPAWN, chunkPos, 0)` returns a future.
- **Data that belongs to a player:** an `AttachmentType` built with `.serialize(mapCodec, shouldSerialize)` is saved in the player's file, and `.copyOnDeath()` keeps it when they respawn. Clients only get it with `.sync(...)`. In a game test, `PlayerList.respawn(player, false, RemovalReason.KILLED)` respawns a test player who is online.
- **Labels of config options** with the same last name are shared, unless they get their own with `builder.translation(key)`.
- **The game test server never waits between two ticks**, while light and chunks are worked out in the background. On a slow computer such as GitHub's, hundreds of ticks passed before a roof made it dark or a crate's chunk was ready, and tests failed that never do here. `gametest.TestServer` lets every tick wait for both, so tests can count ticks. The framework itself only makes sure of the chunk a test starts in, not of those next to it.

### Learned while building M19 (2026-12-25, verified against the port's and Mekanism's sources)

- **Machines** are block entities of the type `MetaMachine` with a list of traits; energy is in a `NotifiableEnergyContainer`. Block: `GTMachines.MACERATOR[GTValues.LV].getBlock()`. Tests place them with `GregTechGameTests.place`. A machine only notices what is put into it once it has been loaded, a tick after it was placed.
- **Tags for all of them:** `#gtceu:mineable/pickaxe_or_wrench` are the machines, `#gtceu:mineable/pickaxe_or_wire_cutter` the cables. Its highest tiers aren't registered by default (`highTierContent`), so entries for them in a tag need `"required": false`.
- **Materials:** items by form and material, `ChemicalHelper.get(TagPrefix.dust, GTMaterials.RareEarth)`. It spells the tag `c:ingots/aluminium`.
- **Electric items:** `GTCapabilityHelper.getElectricItem(stack)`. Its suits are empty shells: they have no charge without a battery module (`getModularItem(stack).attach(module, item, false)`).
- **Its armor modules change damage in `LivingIncomingDamageEvent`**, before armor. Vanilla's armor formula takes damage into account: strong hits beat 20 armor points, but not the 42 and 20 toughness of a full QuarkTech suit (attributes stop at 30 and 20).
- **The hurt cooldown** is `LivingEntity.damageCooldownTime` in 26.4.1; `Entity.invulnerableTime` is something else. Tests that hurt somebody twice have to reset it.
- **What a mob wears only counts once it has ticked**, and next to a test's starting point it may stand in a chunk that doesn't: a chunk border runs somewhere else in every test and every run. `TestServer.keepTicking` keeps its chunk going. A new test that uses mobs should be run some 30 times before it is trusted (`--repeatCount`).
- **Its recipes are made in code** whenever the server loads its data, depending on its settings, and vanilla's are removed there as well (`data/recipe/configurable/RecipeRemoval`). Its jar holds no recipe files.
- **Dev runs differ from a real server:** GregTech switches energy converters and low-quality gems on in them.
- Its library Registrate logs all it registers at DEBUG, 40,000 lines at every start; our runs log at INFO now.
- `Ingredient.of(DeferredHolder)` is ambiguous since then; use `.get()`.
- Private classes in classes are mixin targets by name: `@Mixin(targets = "…BatteryBufferMachine$EnergyBatteryTrait")`.

### Learned while building M20 (2026-12-25, verified against the 26.4.1, Mekanism and GregTech sources)

- **Old names:** `DeferredRegister.addAlias(old, new)` turns what a world has of a removed block or item into another one, also into another mod's. Block entities of a type that is gone are left out, with an error in the log, so what they held is lost. In a saved chunk, the name of a block state has the key `id` since 26.4.
- **GregTech's recipes in our data:** its builders (`GTRecipeTypes.MIXER_RECIPES.recipeBuilder(id)`) work in the data run, but `outputItems(ItemLike, int)` makes an item stack there and fails ("Components not bound yet"). `outputItems(Ingredient.of(…), int)` doesn't.
- **Telling two builds with the same version apart:** the jar's manifest, through `IModFile.getContents()` (`compat.mekanism.MekanismBuild`). An exception from our mod's constructor stops the game with nothing but its text on the screen, so the text has to say what to do.
- **Players by name:** `GameProfileArgument` also finds players who are away, but asks Mojang's server about names it doesn't know, on the server's thread. For things between players, `EntityArgument.player()` is enough.
- **Command suggestions:** the client gets the whole tree and hides what the player may not use; the suggestions of our own providers aren't checked, so they have to look at the permission themselves.
- **Operators in game tests:** `PlayerList.op(nameAndId)` gives level 0 on the test server. Use `op(nameAndId, Optional.of(LevelBasedPermissionSet.GAMEMASTER), Optional.empty())`.
- **Screens:** `AbstractWidget.visible` is protected, use `setVisible` and `isVisible`. An `EditBox` with the focus captures the keyboard (`Screen.isInputCaptured`), so an "e" in it doesn't close the inventory. `ComponentRenderUtils.clipText` always adds "…", also if the text fits. Overriding `slotClicked` gives clicks on slots another meaning.
- **Text in the world** (`client.ShopTerminalRenderer`): `submitText` with `Font.DisplayMode.POLYGON_OFFSET`, or it flickers in the block's surface.
- **`playToClient(type, codec, handler)`** is fine in common code as long as the handler touches no client class: `player.containerMenu` is enough for a menu's news.
- **Spawn protection** is checked in `ServerGamePacketListenerImpl.handleUseItemOn`, twice (the second time through `ServerLevel.mayInteract`), and only a dedicated server has one. Game tests can't check what we change about it.
- **MixinExtras** comes with NeoForge: `@WrapOperation` changes a call and leaves room for other mods' changes to it.

### Reference code

- **Mekanism `26.4` branch** (MIT): <https://github.com/mekanism/Mekanism/tree/26.4>. Real-world code for block entities, menus and screens, energy, models and data generation on 26.4.
- **Our port of GregTech** (LGPL-3.0): for looking things up only, nothing may be copied from it. Its sources jar is in `.gregtech/maven` after the build (`CLAUDE.md`).
- **NeoForge and vanilla sources** in the dev environment, now with readable names.
- **Fusion Warfare** (GPLv2): design ideas only. Its 1.7.10 code is useless on 26.4 anyway. Do not copy it.

### Ecosystem on 26.3 (as of 2026-10-06)

- JEI: beta builds.
- Open Parties and Claims: NeoForge beta `0.32.8`.
- Curios: `17.0.0-beta.2+26.3` (used by Mekanism's build).
- Mekanism: not released then. For what is there now, see §6.3.

---

## 10. Decision log

| Date | ID | Decision | By |
|---|---|---|---|
| 2026-10-06 | D1–D9 | Initial decisions from planning (see §2) | Owner |
| 2026-10-06 | OD-01 → D10 | Name Fusion Factions, mod ID `fusionfactions`, package `com.cornspies.fusionfactions` | Owner |
| 2026-10-06 | OD-02 → D11 | License MIT | Owner |
| 2026-10-07 | OD-15 → D12 | Fixed drop interval, default 90 min, with a minimum player count | Owner |
| 2026-10-07 | D12 detail | The countdown to the next drop only runs while at least `minPlayersOnline` (default 2) players are online, and it is saved across restarts. Server downtime and empty hours don't count. *Provisional.* | Agent |
| 2026-10-07 | OD-16 → D13 | Instant open | Owner |
| 2026-10-07 | OD-14 → D14 | Exact coordinates, configurable | Owner |
| 2026-10-07 | OD-17 → D15 | 3 tiers common / rare / legendary, 60 / 30 / 10, configurable | Owner |
| 2026-10-07 | OD-18 → D16 | ±250 blocks around world spawn, configurable | Owner |
| 2026-10-07 | OD-20 → D17 | Crates are unbreakable until emptied or despawned | Owner |
| 2026-10-07 | OD-21 → D18 | Overworld only, configurable | Owner |
| 2026-10-08 | M1 details | The crate falls from 100 blocks above the landing spot at 4 blocks/s with a smoke trail. Reminders come at 30 s and 10 s. Extra announcements when a crate is looted or despawns. A despawned or admin-removed crate deletes its contents instead of spilling them. Crates have no item form. *Provisional.* | Agent |
| 2026-10-08 | OD-04 → D19 | Projectile entities for all v1 weapons | Owner |
| 2026-10-08 | OD-05 → D20 | One shared ammo item | Owner |
| 2026-10-08 | OD-07 → D21 | Bypass the hurt cooldown for our damage type only | Owner |
| 2026-10-08 | OD-12 → D22 | Server authority plus a cosmetic client tracer | Owner |
| 2026-10-08 | M2 weapon handling | Test pistol: 5 HP per hit, 12 rounds, 4 ticks between shots, 6 ticks per round to reload (placeholder until OD-06). New weapons come loaded. Firing an empty magazine starts a reload. Holding the trigger doesn't interrupt a reload, pulling it again does, and switching items cancels it (rounds already loaded stay). Creative players reload for free, like bows. *Provisional.* | Agent |
| 2026-10-08 | M2 bullet damage | The bullet damage type is also tagged `minecraft:is_projectile`, so Projectile Protection reduces it. Vanilla knockback is kept for now; with the i-frame bypass, rapid fire knocks targets back a lot. Revisit both in the M3 balance pass (OD-06). Bullets are not saved with chunks. *Provisional.* | Agent |
| 2026-10-08 | Bullets underwater | Bullets keep flying in water but slow down like arrows (0.6 drag per tick), about 9 blocks of range. Same damage on a hit. Once spent (slower than 0.25 blocks/tick) they don't hurt anything; stronger water gravity makes them curve down and sink at about 2 blocks/s until they touch the ground and disappear (at most 30 s). Underwater the shooter sees a bubble puff and the bullet's dense bubble trail instead of the instant spark tracer (agent detail after owner feedback). | Owner |
| 2026-10-08 | Water exit | A bullet that has been in water keeps losing speed after it leaves the water (10% per tick) and uses the heavy water gravity, so it drops in a short arc. The more water it went through, the shorter the arc (about 15 / 9 / 5 blocks after 1 / 2 / 3 ticks in water). | Owner |
| 2026-10-08 | Knockback | Vanilla knockback on bullet hits is fine for now. Knockback becomes a per-weapon value in the M3 balance pass. The owner also wants armor that reduces or removes knockback later (OD-30). | Owner |
| 2026-10-08 | M1, M2 done | Two-player test on a dedicated server passed for both checklists. | Owner |
| 2026-10-08 | OD-03 → D23 | Six weapons: pistol, auto pistol, SMG, shotgun, sniper, gatling | Owner |
| 2026-10-08 | OD-06 → D24 | Rebalance around vanilla armor, with partial armor piercing | Owner |
| 2026-10-08 | OD-11 → D25 | Headshot bonus | Owner |
| 2026-10-08 | OD-08 → D26 | Low tier craftable, heavy weapons crate-only with a config toggle | Owner |
| 2026-10-08 | D26 detail | "Heavy weapons" read as the sniper **and** the gatling (as in Fusion Warfare). *Provisional.* | Agent |
| 2026-10-08 | OD-09 → D27 | Vanilla items plus own parts | Owner |
| 2026-10-08 | OD-10 → D28 | Hip-fire, sniper zoom | Owner |
| 2026-10-08 | OD-13 → D29 | Static 3D models | Owner |
| 2026-10-08 | M3 balance | First balance pass as in §4.3. Targets: craftable weapons kill full diamond in about 1.2–1.5 s of sustained hits, and the sniper kills in two body shots through any armor. Bullets ignore 30% of the armor's protection, the sniper 50%; enchantments count in full. Shotgun shells and sniper rounds cost 2 ammo each. The gatling needs 20 ticks of held trigger before it fires. *Provisional.* | Agent |
| 2026-10-08 | M3 headshots | Headshots do 1.5× damage. A hit counts as one if it lands no more than 0.3 blocks below the target's eyes. The shooter hears a hit marker on every hit, with a separate headshot sound. *Provisional.* | Agent |
| 2026-10-08 | M3 knockback | Per weapon: sniper 0.8, pistol 0.4, auto pistol 0.25, shotgun 0.2 per pellet, SMG 0.15, gatling 0.05 (a vanilla melee hit is 0.4). *Provisional.* | Agent |
| 2026-10-08 | M3 recipes | Parts and recipes as in §4.3. The auto pistol and SMG are upgrades of the previous weapon. The heavy-weapon recipe switch is a startup config (`heavyWeaponRecipes`, off), not a synced one, because recipes load before the synced config. So it is per server, not per world, and needs a restart. *Provisional.* | Agent |
| 2026-10-08 | M3 aiming and models | Zoom is 3× and 6× on the Z key, first person only, with slower mouse movement. The scope overlay was first the vanilla spyglass; after owner feedback it is a typical shooter sniper scope (§4.2), with its texture from `tools/scope_overlay.py`. Weapons are held in the crossbow aiming pose in third person. Models come from `tools/weapon_models.py`; sounds are vanilla placeholders. *Provisional.* | Agent |
| 2026-10-08 | M3 done | Two-player test on a dedicated server passed. The owner approved the sniper scope HUD. | Owner |
| 2026-10-08 | D30–D36 | Weapon modification: workbench with weapon-dependent upgrade fields; tiered pure upgrades (I/II/III); seven upgrade types, no damage; crate-only parts; visible on the model; removable and free to install; built as the new M4 before crate loot and release | Owner |
| 2026-10-08 | §4.5 details | Field layout, per-weapon fields, per-tier effects, one item per type and tier, workbench that stores nothing. *Provisional* until the M4 balance and playtest. | Agent |
| 2026-10-08 | Upgrade tuning | Owner asked for easy tuning of the values and of which weapon accepts which upgrade. They are in the synced server config (`[weaponUpgrades]`), so no build is needed. Weapon base stats stay in code (OD-29 unchanged). | Owner / Agent |
| 2026-10-08 | M4 details | Workbench recipe: iron, fusion core, barrel, crafting table, grip (`IFI / BCG / III`). Parts stack to 16. Taking out a magazine upgrade drops the rounds that no longer fit. Range raises bullet speed only (range follows). Part names are colored by tier. Parts of a type the weapon no longer accepts stay on it, without effect. *Provisional.* | Agent |
| 2026-10-08 | Gunshot range | Found while building the suppressor: gunshots only reached players within 16 blocks (vanilla's limit for normal sounds). Shots now carry 48 blocks (sniper 96), the distances `sounds.json` already intended, and fade out there. *Provisional.* | Agent |
| 2026-10-08 | M4 done | Two-player test passed. | Owner |
| 2026-10-08 | D37–D41 | Left click fires; right click aims down sights for every weapon; aiming halves spread and slows; tiered sights as an upgrade field (not on the sniper); sniper scope zoom on the zoom key and mouse wheel | Owner |
| 2026-10-08 | M5 details | Aiming takes 4 ticks; without a sight it zooms 1.1×; while aiming players move at 80% of walking speed. The sight field takes the top of the grid and accuracy moves to the top-left field, as a stabilizer under the barrel. Every gun but the sniper got iron sights. A shot kicks the weapon back a little. *Provisional.* | Agent |
| 2026-10-08 | Sight pictures | Owner feedback: the sights looked blocky, covered more than they helped, had small reticles, and the magnified one needed a scope view. The owner kept the red dot / holographic / 2× lineup. When fully aimed, sights now show a HUD sight picture instead of the weapon model; the 2× optic gets a scope view. The owner pointed to Flan's Mod Ultimate 2's scopes as a reference. Its code and assets are CC BY-NC-SA 3.0, which is incompatible with our MIT license (D11), so nothing was copied: we only looked at how its sights (aim through the model) and scopes (full-screen overlay) work. *Provisional.* | Owner / Agent |
| 2026-10-08 | M5 done | Two-player test passed, including the new sight pictures. M4 and M5 merged into `main`. | Owner |
| 2026-10-08 | OD-19 → D43, D44 | Crates hold only mod items; heavy weapons are a chance in legendary crates | Owner |
| 2026-10-08 | OD-22 → D45 | No claims integration for now | Owner |
| 2026-10-08 | M6 loot details | Pool layout and odds as in §5.6 (50% heavy weapon in legendary crates, 50% sidearm in common, 70% weapon in rare). Rare crates may add a tier I part, legendary crates hold tier II parts besides tier III. *Provisional.* | Agent |
| 2026-10-08 | M6 done, v0.1.0 | Two-player playtest passed. Phase 1 released as v0.1.0. | Owner |
| 2026-10-08 | OD-23 → D46 | Raid windows, configurable; empty schedule = always | Owner |
| 2026-10-08 | OD-24 → D47 | Soft Mekanism integration (FE + `c:` tags) | Owner |
| 2026-10-08 | OD-25 → D48 | Explosive, breaching, EMP and incendiary missiles, tiers I–III | Owner |
| 2026-10-08 | OD-26 → D49, D50 | Designator item; range by tier | Owner |
| 2026-10-08 | OD-27 → D51, D52 | Blast resistance counts, bedrock and a tag are immune; only containers drop | Owner |
| 2026-10-08 | OD-28 → D53, D54 | Cooldown, interceptor, shooting down, and a radar that reports the launch area to the placer's team | Owner |
| 2026-10-08 | D55–D59 | Launcher for I–II and silo for III; up-then-down flight; tier III crate-only; anyone can use the blocks; FE with `requirePower` off by default | Owner |
| 2026-10-08 | Phase 2 spec | Numbers and details in §6.4–§6.10 (radii, flight speed, cooldowns, health, silo shape, power costs). *Provisional* until the Phase 2 playtests. | Agent |
| 2026-10-09 | M9 details | Radar: scans once a second; alerts the owner's team in chat with a sound, once per missile; launch area as in §6.9, from a random offset seeded by the flight. Interceptor: looks for targets every 2 ticks; its rocket flies 4 blocks per tick straight at the missile's middle and gives up after 4 s; rockets on their way count against the missile's health so interceptors don't overkill. Missile health 10 / 20 / 40, hitbox 0.8 × 5.4 blocks. Radar and interceptor have a 100k FE buffer each. Recipes: radar from amethyst, a compass, iron, a fusion core and a redstone block; interceptor from barrels, a firework rocket, iron, a fusion core and a dispenser. *Provisional.* | Agent |
| 2026-10-09 | M7, M8 done | Owner tested missiles, the silo and its formed look, and approved both milestones. Merged into `main`. | Owner |
| 2026-10-09 | Silo look, launcher screen | Owner asked for a formation animation and a darker, connected look for a complete silo, and for the readout text to stay inside its panel. Each formed block gets a block state `part` (its place in the 3×3×4 silo) with its own model; the controller checks its silo every 10 ticks and forms it over about 1.5 s. The readout lays out target, distance and status line by line in four lines and drops the distance if a long status needs the room. *Provisional.* | Owner / Agent |
| 2026-10-09 | M8 details | Incendiary missiles: entities within the fire radius burn for 8 s; fire lands on about a third of the spots in the radius where it can stay, after the blast, and those spots go through the explosion event too. EMP missiles drain every FE handler in the radius from every side and break nothing; missile blocks hit by one show "shut down" with the seconds left. The silo is checked whenever its menu is open and before each launch, not on every block change. Recipes: each type's tier I is the explosive recipe with its payload (diamond, lightning rod, blaze powder), tier II adds a richer payload (netherite scrap, redstone blocks, blaze rods); silo casing (4) from iron and obsidian, hatch from casing, an iron trapdoor, iron and redstone, controller from casing, a missile launcher, barrels, a fusion core and a redstone block. A quarter of the legendary crates hold one tier III missile. Missile types are told apart by the band on the model and icon: dark, violet, cyan, orange. *Provisional.* | Agent |
| 2026-10-08 | M7 details | The launcher needs open sky above it. Blast model: rays lose 1.3 strength per block of air and a quarter of a block's blast resistance per block (vanilla loses about 3.3 times the resistance), so explosive missiles reach about 5 / 7 / 9 blocks in the open and dig a few blocks into stone. Entity damage uses vanilla's formula over twice the reach; the damage type is in `minecraft:is_explosion`, so Blast Protection counts. Hard blocks: blast resistance 600 and up. Blasts break at most 1024 blocks per tick. The flying missile is drawn 3 times the item's size (about 5.5 blocks long) with a continuous smoke trail. Missiles stack to 4. Recipes: designator from a spyglass, redstone, iron and a fusion core; launcher from barrels, obsidian, iron blocks, a fusion core and a dispenser; explosive missile I from TNT, iron, gunpowder and a fusion core; II from missile I, TNT, diamonds and a fusion core. *Provisional.* | Agent |
| 2026-10-16 | M9 done | Owner tested the radar, interceptor and shooting missiles down, and approved the milestone. Merged into `main`. | Owner |
| 2026-10-16 | M10 models and textures | The launcher, plain silo, radar and interceptor textures get the bevelled look of the crates and the workbench. The radar and the interceptor become 3D models (`tools/machine_models.py`), smaller than a block; the radar's dish turns while it is online. Interceptor rockets are drawn as small rockets instead of only their trail. Missile, weapon and crate models are unchanged. *Provisional.* | Agent |
| 2026-10-16 | M10 done, v0.2.0 | Owner playtested Phase 2 and approved it, together with glowing night sights and accents on the weapons and redrawn upgrade icons. Phase 2 released as v0.2.0. | Owner |
| 2026-10-16 | D60–D74 | Phase 3: guided rocket launcher, lock warning gear, interceptor ammo and power, generators and cables, four ores, four machines, three chip tiers, materials in missiles, missile blocks and weapons, 64×64 missile icons, industry first | Owner |
| 2026-10-16 | Phase 3 spec | Material chain, numbers and placement in §6b (ore heights and biomes, generator output, cable throughput, machine recipes and times, chip recipes, rocket stats, helmet stats and recipe, handheld radar capacity, rocket launcher in 25% of legendary crates, tier III missiles stay crate-only). *Provisional.* | Agent |
| 2026-10-16 | M11 details | Ore amounts tuned by counting a freshly generated area (per chunk: bauxite 40–80, niter 15–35, rare earth about 5 in mountains, lithium about 10 in deserts). Ores are as hard as iron ore; niter ore drops experience like redstone ore. Ingots smelt from raw items, ores and dusts (faster in a blast furnace). The ores' `c:` tags follow the material (`c:ores/aluminum` for bauxite, `c:dusts/niter` and `c:dusts/saltpeter` for niter). Ores are drawn as an overlay on vanilla stone and deepslate (`tools/resource_textures.py`). *Provisional.* | Agent |
| 2026-10-16 | M11 done | Owner tested the ores, drops and amounts and approved them. | Owner |
| 2026-10-16 | M12 details | Generator buffer 100k FE, pauses when full, pushes 2000 FE/t; solar panel 6 px high, half output in rain; cable networks split FE evenly and never send it back; charging station buffer 50k; recipes as in §6b.3; the power blocks share a machine base (menu, readout, energy gauge) that M13's machines will use. Game tests run with the dev config, so they now charge the blocks they fire and pass with `requirePower` on or off. *Provisional.* | Agent |
| 2026-10-16 | M12 done | Owner tested generators, cables, the solar panel and power requirements, and approved them. | Owner |
| 2026-10-16 | M13 details | Recipes and times as in §6b.4–§6b.5. A machine recipe must use every item in the input slots, so recipes are told apart by item kinds (the barrel gained a copper ingot to differ from the airframe). Rocket fuel burns 6400 ticks in furnaces and generators. Machines have a 50k FE buffer and pause without power. All four machines share one block entity and one screen, laid out per machine. *Provisional.* | Agent |
| 2026-10-17 | Sounds | Owner asked for real sounds instead of the vanilla placeholders. Fusion Warfare had only three (one gunshot for every weapon, a missile launch and a joke sound), and they are GPLv2 (D5), so all sounds are synthesized by `tools/sound_effects.py` (§4.4). New: loops for working machines, the generator, the charging station and rockets in flight; sounds for the crate landing, the silo forming and unforming, and the designator. CC0 recordings stay the fallback for any that don't hold up. *Provisional* until the owner has listened in game. | Owner / Agent |
| 2026-10-18 | Machine sounds | Owner: the generator's beat was annoying, and the circuit fabricator and assembler loops were bad. The generator keeps only its rumble and roar; the fabricator is now a soft hum with a quiet fan, the assembler a low motor drone with a slowly swelling whir, both without beeps, clanks or other events. | Owner |
| 2026-10-18 | Machine sounds | Owner: the generator is right now; the fabricator's fan was too loud, and the assembler didn't fit. The fan is now faint and dark under the hum; the assembler is a robot arm: a soft, low servo whir gliding up and back down twice per 4 s, with a gear purr and a muffled stop after each move. | Owner |
| 2026-10-18 | Assembler sound | Owner: the robot arm was a hard no. Now running gears: a steady, soft, dark purr with the faint tone of meshing teeth and a quiet hum, no events. Two other candidates (with soft presses and clicks, and a slow clockwork stepper) were offered as previews. *Provisional* until the owner has listened. | Owner / Agent |
| 2026-10-18 | Assembler sound | Owner wants to try candidate B in game: the running gears, quieter, with a muffled press and two soft clicks every 2 s, as if parts were put together. *Provisional* until the owner has listened. | Owner |
| 2026-10-18 | Assembler sound | Owner didn't like B in game and wants to try candidate C: a mechanism stepping like clockwork, twice a second, a soft tick (tick and tock) and a short whirr of gears, over a quiet hum. *Provisional* until the owner has listened. | Owner |
| 2026-10-18 | Block sounds shelved | Owner: scrap the running sounds of all blocks for now (crusher, chemical mixer, circuit fabricator, assembler, combustion generator, charging station), but keep the files in case they come back. They are out of the game, `sounds.json` and the jar; the files and the code that makes them stay (§4.4). The rockets' flight loop stays. | Owner |
| 2026-10-17 | M15 done, v0.3.0 | Owner tested Phase 3 (interceptor ammo, icons, crate loot) and approved it. Phase 3 released as v0.3.0; M11 to M15 merged into `main`. | Owner |
| 2026-10-17 | Icons | Owner: the 64×64 missile icons were too detailed; redrawn at 32×32 as pixel art with flat shading, darker outlines and pixel type badges. Owner asked for clearer upgrade icons: each type now shows what it does, the sight one picture per tier, with tier pips. Then the guided rocket (looked like a sword) and the battery: the rocket is now a short, thick 32×32 pixel rocket like the missiles, the battery a black cell with a copper top, terminal, '+' and a lightning bolt. | Owner / Agent |
| 2026-10-17 | M15 details | Interceptor rockets stack to 16, hoppers can load but not unload an interceptor; the type badge sits beside the missile on the new icons rather than on its body, so it stays readable at 16 px; the rocket launcher comes with 4–8 rockets. Version set to 0.3.0; the tag follows the owner's playtest. *Provisional.* | Agent |
| 2026-10-17 | M14 done | Owner tested the rocket launcher, lock-on, the warning gear and the handheld radar, and approved them. | Owner |
| 2026-10-17 | M14 details | Lock cone 5°, lock progress holds during the grace time, only players can be locked; the launcher fires at most once a second; the blast is measured to hitboxes, reduced by cover, pushes, uses its own `rocket` damage type (explosion tag) and hurts the shooter too; rockets burst when their fuel runs out. The range upgrade raises the launcher's lock range. The launcher's sights sit on a left rail. Recipes (assembler): rockets as in §6b.6, helmet, implant and handheld radar as in §6b.7. The implant field takes the sight field's place in the workbench. The radar's charge is taken once a second. Warnings have three levels (seeking, locked, incoming). Placeholder sounds are vanilla note blocks and fireworks. *Provisional.* | Agent |
| 2026-10-17 | M13 done | Owner tested the machines, the material chain and the JEI plugin, and approved them. | Owner |
| 2026-10-17 | NeoForge 26.3.0.86 | Owner asked for the newest NeoForge that JEI supports: `26.3.0.86` (JEI 31.15 accepts any 26.3 build). The mod now needs 26.3.0.86 or newer. No Mekanism build for 26.3 exists yet (§6.3). | Owner |
| 2026-10-17 | JEI plugin | Owner asked for one. The server always sends the machine recipes to clients (small; needed for any recipe viewer). JEI shows one category per machine, laid out like its screen, with FE/t, time and total FE; the machines are the catalysts; clicking a machine's arrow shows its recipes; the transfer button fills the first input slots in order (needs JEI on the server). | Owner / Agent |
| 2026-10-17 | JEI in dev | JEI (31.15.0.75 for 26.3, from maven.blamejared.com) runs in the dev client, server, game tests and data run, so recipes can be looked up while testing. Only as `localRuntime`: no dependency, not in the jar. Our machine recipes don't show in it until a JEI plugin is written. | Owner |
| 2026-11-06 | NeoForge 26.3.0.101, JEI 31.17 | Owner asked to update both and check the JEI plugin. NeoForge 26.3.0.87–.101 changed nothing we use (generated data is byte-identical, all game tests pass). JEI 31.15 → 31.17 only added to its API (sprite drawables, a runtime ingredient refresh, search storage deletion); it still starts after `RecipesReceivedEvent` at the lowest priority, and our plugin registers all four machine categories on a dedicated server. Builds from now on need NeoForge 26.3.0.101 or newer; the 0.3.0 release still runs on 26.3.0.86. | Owner |
| 2026-11-07 | OD-29 → D75 | Owner wants to change every weapon's stats in the config. One section per weapon in the synced config, `[weapons.<weapon>]`: damage, pellets, magazine size, ticks between shots, automatic, spin-up, reload ticks per round, ammo per round, hip-fire spread, aimed spread (% of hip-fire), aim zoom (not on the sniper), recoil, bullet speed and lifetime, knockback, armor piercing (%) and hearing range. The rocket launcher has blast damage, magazine, fire interval, reload, ammo per round, aim zoom, recoil, rocket speed and lifetime and hearing range. Scope, guided fire and the fire sound stay in code. A new weapon counts as fully loaded with whatever magazine the config gives it, and rounds above a shrunken magazine don't count. Restart the server after editing, like the other synced options. *Provisional.* | Owner / Agent |
| 2026-11-07 | D76 | Owner: the white star effect should go; bullets should be small blue pellets like paintballs, as in the original mod, with no other effect. The spark trail, the instant tracer, the muzzle flame and smoke and the smoke where a bullet hits a block are gone; the rocket launcher's back blast and the bubbles underwater stay. The pellet is full bright, smaller near the camera and hidden within 1 block of it; in first person one's own pellets start at the muzzle (agent details). After trying it in game the owner asked for half the size (now 0.0625 blocks across; the hitbox stays 0.125) and the light fusion cyan of the guns (palette cyan and bright cyan) instead of the first, deeper blue. | Owner / Agent |
| 2026-11-07 | D77 | Owner: the reload sounds fit the pellets, the shots sounded like real guns. The six guns' shots are now futuristic pellet launches (§4.4), each about as loud as before (matched by K-weighted short-term loudness); the rocket launcher, gatling spin-up and all other sounds are unchanged. *Provisional* until the owner has listened in game. | Owner / Agent |
| 2026-11-07 | Gatling spin-up sound | Owner: the spin-up sound played in full on every pull, also for a short tap, and stacked when the trigger was spammed. It now plays only while the trigger is held and winds down on release (§4.2); the server sends nearby players a start (with the spin-up) and a stop instead of a one-shot sound. The sound is pitched to the configured spin-up. | Owner / Agent |
| 2026-11-07 | Gatling spin-down | Owner: the first wind-down sounded warped, with a high-pitched click when it stopped (its pitch dropped in steps of a tick, and it was cut off at a quarter of its volume). It is now a separate spin-down sound (`gatling_spin_down`, its pitch glide is in the audio), crossfaded in at the spin-up's pitch while the spin-up fades to silence before it stops. Checked by simulating releases at 0.2–1 s: no level jump, no step in pitch. | Owner / Agent |
| 2026-12-11 | D78–D80 | Owner was unhappy with the interceptor and the silo ("don't work as intended or lack fun"). Checked on a test server: with nobody near, interceptors only worked within about a chunk of the target and radars hardly at all; an interceptor just outside the loaded area fired rockets that froze, which kept others from firing; interceptors under a roof said "Ready". One rocket always stopped tier I–II, one interceptor never tier III. The silo's only use was tier III missiles (one per about 40 crates), it fell to one tier I missile, its missile didn't fit the shaft and the menu hid the launch. The owner approved all three proposals: fix the bugs, silo salvos, interceptor turret. | Owner |
| 2026-12-11 | M16 details | Numbers in §6.8 and §6.9: six missiles, 5 s countdown, one missile per second, 120 s cooldown after the last; interceptor rockets 50% to hit, 10 damage, a burst rocket every 6 ticks, 40 ticks per tube. The silo's shape stays, so silos from before keep working; only complete silos are blast-proof, so casing doesn't become a cheap obsidian wall. The interceptor config keys `cooldownTicks` and `damage` became `hitChancePercent`, `rocketDamage`, `burstTicks` and `reloadTicks`, so existing servers get the new balance. Also fixed: the launcher's "not enough power" showed at most 32767 FE (menu numbers are shorts), now in kFE. *Provisional.* | Agent |
| 2026-12-19 | Minecraft 26.4, NeoForge 26.4.0.34-beta, JEI 32.5.0.14 | Owner asked to check status and update to Minecraft 26.4. Verified 26.3 baseline clean (56/56 game tests), then migrated to MC 26.4, NeoForge `26.4.0.34-beta`, ModDevGradle `2.0.151`, and JEI `32.5.0.14` (holding off on `26.4.1` because JEI `32.5.0.14` requires `[26.4]` strictly). Updated 44 Java files for 26.4 API changes (§9); zero deprecation warnings, all 348 datagen files byte-identical, all 56/56 game tests passing, dedicated server + offscreen client + live multiplayer join with JEI verified. Builds from 0.3.1 onward require Minecraft 26.4 and NeoForge `26.4.0.34-beta` or newer. | Owner |
| 2026-12-19 | v0.3.1 | Merged `m16-silo-air-defense` and the Minecraft 26.4 migration into `main`, bumped version to `0.3.1`, and tagged `v0.3.1` (M16 silo salvos and air defense D78–D80, weapon config/pellets/sounds D75–D77, Minecraft 26.4). | Owner |
| 2026-12-22 | Minecraft 26.4.1, NeoForge 26.4.1.5-beta, JEI 32.5.0.18, Gradle 9.9.4 | Owner asked to update everything. 26.4.1 is a hotfix: the code compiles unchanged without warnings, the generated data is identical and all 56 game tests pass. Builds from now on need Minecraft 26.4.1 and NeoForge `26.4.1.5-beta` or newer; the released 0.3.1 stays on 26.4. The CI uses the newest actions, with the Gradle action's open source cache (`cache-provider: basic`) instead of its closed-source default. | Owner |
| 2026-12-23 | Review | The owner asked for a check of the whole project for bugs, security problems, performance and ideas. 126 findings, 97 of them checked a second time; all are fixed (branch `m17-mekanism`). The heavy ones: guns fired from behind a raised shield, crafting a gun destroyed the upgrade parts on the old one, missiles that hit the marked block hurt nobody, one press on Launch emptied a silo that was being refilled, the designator stopped the server for up to 0.2 s per click, cables next to a running generator got no power. | Owner / Agent |
| 2026-12-23 | D82–D87 | Decided by the owner from the review's list. The shield costs 5 durability per bullet instead of the proposed 1. | Owner |
| 2026-12-23 | Drops in the Nether | Dimensions with a roof get no supply drops, and launchers there say that missiles can't be launched in this dimension instead of "sky blocked". | Owner |
| 2026-12-23 | Details of the fixes | `switchTicks` 8 and `startupSeconds` 30 are config options, as is the shield's durability. A chosen recipe is kept with the machine. Missile trails go out as one small packet per tick (`TrailPayload`), up to 512 blocks away. Idle machines look for a recipe once a second. Edits of the config apply as soon as the file is saved; the guide used to ask for a restart. *Provisional.* | Agent |
| 2026-12-23 | D81 | Mekanism as a required dependency, built from source because nothing is published for 26.x. | Owner |
| 2026-12-23 | D88–D91 | What has to come with Mekanism, or it would break parts of the game: suits that made players immune, a miner and a box that carried launchers away, EMPs without effect, storage deleted by missiles. | Owner |
| 2026-12-23 | D88–D91 details | A MekaSuit absorbs 15% of a missile instead of the proposed 20%: at 20% its wearer survived a direct tier I hit. The miner leaves all our machines and all vanilla storage alone. Machines hit by a missile spill their items, but their upgrades, fluids and chemicals are lost. Items on the ground survive blasts, not fire. The matrix keeps its store during an EMP. *Provisional.* | Agent |
| 2026-12-23 | D92 | One chain of materials with Mekanism; crusher and chemical mixer retire. | Owner |
| 2026-12-23 | D92 details | Rates as in §6b.2–§6b.5. Salt water gives no lithium dust at all, instead of the proposed "less": fusion reactors burn the gas, so they don't need it. Raw ore gives 4 dust per 3 (2 each before), as for Mekanism's own metals, quartz 1 silicon instead of 2. Even the pistol now takes a control circuit, through the fusion core's basic chip. *Provisional* until the owner has played it. | Agent |
| 2026-12-23 | D93–D105 | Chosen by the owner from the review's list of ideas. The energy scale and the guide wait for other mods' releases. The fixes of M17 don't come out as a version of their own, but together with Mekanism. | Owner |
| 2026-12-23 | D93, D96 details | `/ff` as a short form. Friendly fire is off in new teams and founding one is announced. Only the leader invites, for 5 minutes. Moderators are listed by admins (level 3) or a permission mod; they can appoint a leader for teams without one. Raid times by hand are durations. A horn sounds when raids open. *Provisional.* | Agent |
| 2026-12-23 | D99 details | 5 blocks around the crate, 4 up and down; the clock runs back when nobody is there and isn't saved over a restart; creative players can always open; crates from before the update have to be held too. *Provisional.* | Agent |
| 2026-12-23 | D94, D97, D98 details | Numbers in §6.9. Attackers read what they broke, containers included. The intruder alarm says where, not who, and spares invisible players. *Provisional.* | Agent |
| 2026-12-23 | D100–D103 details | 15 s and 64 blocks; only Mekanism's teleporters; the unit costs a module base and an implant and uses no energy of its own; the head begins a fifth of the hitbox's width in front of the middle. *Provisional.* | Agent |
| 2026-12-23 | D106 | The mod had no `/home`. The owner asked for a team home, limited to one per team, with room for more later. | Owner |
| 2026-12-23 | D106 details | Only the leader sets it, every member can use it, with `/ff home`. 5 s of standing still, 60 s between trips, and others notice it. The rules of D100 count for it too. Not within range of another team's radar, and only on safe ground. *Provisional.* | Agent |
| 2026-12-23 | v0.4.0 | The owner had M17, M18 and the team home merged into `main` and released as 0.4.0 as they are, without a playtest first. What is *provisional* in them stays provisional. | Owner |
| 2026-12-23 | D107 | Every player gets a home of their own besides the team's, adjustable too. | Owner |
| 2026-12-23 | D107 details | `/ff home`, `sethome` and `delhome` are for a player's own home now, the team's keep `/ff team …`. The same rules as for D106, without needing a team. One home each, 5 s and 60 s, with settings of their own in `[playerHomes]` and a separate waiting time. Saved with the player, kept after a death, unseen by others. *Provisional.* | Agent |
| 2026-12-23 | `/ff t` | Short for `/ff team`, with all its commands. | Owner |
| 2026-12-25 | D108 | GregTech as a second required dependency, in the owner's port. | Owner |
| 2026-12-25 | D108 details | Built from three pinned commits by `tools/build_gregtech.py`; our mod accepts exactly that build, like Mekanism's (a jar from the port's own build is refused, it has another version number). *Provisional.* | Agent |
| 2026-12-25 | D109–D111 | What has to come with GregTech, or it would break parts of the game, after the model of D88–D91: machines that didn't care about an EMP, suits that made players immune, crates that opened at once next to a world accelerator. The suits' armor points counted, too: they keep 80% off a direct hit, where netherite keeps off 45%, so D90 ("a direct hit still kills") needed the rule that no armor counts for more than netherite. *Provisional.* | Agent |
| 2026-12-25 | D88, D91 extended | GregTech's chests, tanks, drums and crates come out of a blast with their contents. The Digital Miner leaves all machines of Mekanism and GregTech alone; before, a raider could have one carry off a whole base's machines, 151 blocks of Mekanism's and 1977 of GregTech's. Ores, metal blocks and building material stay minable. *Provisional.* | Agent |
| 2026-12-25 | D112 | Our chips and batteries take only our own rare earth and lithium; GregTech's aluminium, saltpeter and silicon fit into our recipes, ours not into its. *Provisional*, part of OD-35. | Agent |
| 2026-12-25 | OD-33 → D113 | The radar stays as it is: it keeps others from setting a home in its range, not from going to one they have. | Owner |
| 2026-12-25 | OD-34 → D118 | The port of GregTech goes on GitHub, only there for now, as three repositories. | Owner |
| 2026-12-25 | OD-35 → D115 | Missiles, rockets and the missile blocks need GregTech's parts, guns and ammo don't. | Owner |
| 2026-12-25 | OD-36 → D117 | Blocks of redstone are crafted by hand again. | Owner |
| 2026-12-25 | OD-37, OD-39 | TNT stays in GregTech's chemical reactor, and Mekanism's way of making steel stays. | Owner |
| 2026-12-25 | OD-38 → D116 | Asked about the things that exist twice, the owner had them all switched to Mekanism's and GregTech's: "if this mod has to do less, it is good". | Owner |
| 2026-12-25 | OD-40 | No module for GregTech's helmets now. The owner first decides which armors are allowed, with OD-30. | Owner |
| 2026-12-25 | OD-41 → D114 | The published alpha of Mekanism instead of our own build. | Owner |
| 2026-12-25 | Cleanup | Crusher, chemical mixer, silicon dust and their recipe types are removed, one version after they retired. | Owner |
| 2026-12-25 | D114 details | Our mod accepts exactly 10.8.0.89, by the time in its manifest: from one alpha to the next, saved things can get lost. *Provisional.* | Agent |
| 2026-12-25 | D115, D116 details | Recipes as in §6b.5. Tier I missiles and rockets come with GregTech's LV, launchers, silos and air defense with MV, the silo's controller with HV. The fusion core takes Mekanism's basic control circuit directly, or guns would need GregTech. Ammo takes gunpowder again. The three chips and the airframe stay for now (OD-42). Rare earth and lithium aren't tied to mountains and deserts any more. *Provisional.* | Agent |
| 2026-12-25 | D116 details | Old blocks and items turn into the other mods' by themselves. What was in crushers and chemical mixers is lost: their block entities can't become another mod's. *Provisional.* | Agent |
| 2026-12-25 | D119 | The owner asked for global warp points such as `/warp hub` and `/warp marketplace`. | Owner |
| 2026-12-25 | D119 details | Moderators set them, everyone can use them. The way there is the one of homes, with 5 s and 10 s. `/warp` only if no other mod has it. *Provisional.* | Agent |
| 2026-12-25 | D120, D121 | The owner wants a currency and a marketplace: players sell things of Minecraft's and of mods for money or win it in tournaments, and buy other things with it, such as parts for machines or tools for raiding. | Owner |
| 2026-12-25 | D120 details | A number on an account instead of coins. Whole amounts, "Credits" by default, nobody starts with any. Players can pay each other. Operators give prizes, moderators can't. *Provisional.* | Agent |
| 2026-12-25 | D121 details | Shops of the server, not of players. Offers are set in the game or in a file. Terminals can't be broken by players and work in the spawn protection. Shops only buy exactly what the offer shows, and never run out. *Provisional.* | Agent |
| 2026-12-25 | D118 done | The port is on GitHub: `Cornspies/Gregtech`, `ModularUI` and `Registrate`, branch `port/26.4.1`. | Owner |
| 2026-12-25 | v0.5.0 | The owner had the homes of single players, M19 and M20 merged into `main` and released as 0.5.0, before the playtest. What is *provisional* in them stays provisional. | Owner |

---

## Appendix A — Fusion Warfare reference (inspiration only)

Source: <https://github.com/TeamMonumental/FusionWarfare>, version `1.7.10-1.3.2`, GPLv2.

### A.1 Weapons

Damage is in health points (20 HP = full health; a vanilla diamond sword does 7).

| Weapon | Damage per hit | Pellets | Magazine | Reload (ticks per round) | Spread | Auto | Recoil (° pitch kick) | Source |
|---|---|---|---|---|---|---|---|---|
| Fusion Pistol | 12 | 1 | 16 | 5 | ±1° | no | 5 | Craftable; blue crate |
| Fusion Auto Pistol | 10 | 1 | 24 | 3 | ±3° | yes | 1 | Craftable; blue crate |
| Fusion Shotgun | 30 | 6 | 4 | 10 | ±8° | no | 20 | Craftable; orange crate |
| Fusion SMG | 10 | 1 | 32 | 3 | ±2° | yes | 2 | Craftable; orange crate |
| Fusion Sniper Rifle | 60 | 1 | 3 | 20 | 0° | no | 25 | Red crate only (by default) |
| Fusion Gatling Gun | 1 | 1 | 128 | 1 | ±1° | yes, after ~5-tick spin-up | 0 | Red crate only (by default) |
| Rocket Launcher | Explosion power 6 (TNT is 4), no fire | — | Uses "rocket" items | — | — | no | — | Red crate only (by default) |

Mechanics notes:

- **Ammo:** one shared "fusion ammo" item. Reloading adds one round per *N* ticks and consumes `pellets` ammo items per round, so partial reloads were possible. Reload key: **R**.
- **Bullets:** entities moving about 4 blocks per tick with slight gravity. The original reset the target's invulnerability timer on hit, so rapid fire dealt full damage.
- **Sniper:** left-click cycled through 3 scope settings.
- **Melee:** bashing with a gun did 4 HP to players.
- **Recipes:** shapeless, from gun parts (barrel, core, handle) plus chips. Upgrades were crafted from the previous gun (pistol → auto pistol → SMG). High-tier weapon recipes (sniper, gatling, rocket launcher) were **disabled by default**, which made crates the only source.
- **Grenades** (fusion / flash / chemical) existed in code but were disabled in the last release.

### A.2 Supply crate

- **When:** overworld only, once per **full-moon night**, after midnight (in-game time > 18000). That is roughly every 2 h 40 min of real time, and sleeping skips nights.
- **Where:** random X and Z within **±250 blocks of world spawn**. The crate starts falling from y = 256.
- **Rarity:** blue 60%, orange 30%, red 10%.
- **Announcement:** chat message to all players with the **exact X/Z**, color-coded by rarity, plus a global sound.
- **Loot:** per-rarity list with "normal" and rarer "critical" entries.
  - Blue: pistols, ammo, materials.
  - Orange: shotgun, SMG, materials.
  - Red: sniper, gatling, rocket launcher, armor, lots of ammo.
- **Crate block:** disappears when emptied, or after 30 minutes. The timer only counted while the chunk was loaded.
- No chunk loading, no claims check, schedule not configurable.

### A.3 Missiles (Phase 2 reference)

- **Types:**
  - **Velocity** T1–T3: destroys normal blocks in a sphere (radius 4 / 6 / 8) and weakens "reinforced" blocks by 1 level.
  - **Breaching** T1–T3: radius 5; weakens reinforced blocks by 2 / 3 / 4 levels and destroys normal blocks.
  - **EMP** T1–T3: sets stored energy of machines in a radius (4 / 6 / 8) to zero.
  - **Pyroblast:** spawns blazes around the target area.
  - A few joke missiles.
- **Launch:** from a missile launcher block or a missile silo multiblock. The target was set with a designator or location-linker item. The silo had a "spray mode" that scattered missiles ±25 blocks.
- **Flight:** the missile climbs to y = 300, teleports to directly above the target, falls, and detonates on impact.

### A.4 Problems not to repeat

- The client sent damage, pellet count and spread when firing, and the server trusted them. Ammo wasn't checked server-side.
- Machine toggle packets accepted any coordinates, with no team or distance check.
- Client-only classes were referenced from common item and registry code, a dedicated-server crash risk.
- The team GUI worked by typing `/scoreboard` commands for the player, which needs operator permissions.
- Team "security" only blocked opening the GUI. Enemies could still mine the machines.
- Missiles froze in unloaded chunks above the target.
- Every block destroyed by an explosion spawned an entity, causing lag during sieges.
