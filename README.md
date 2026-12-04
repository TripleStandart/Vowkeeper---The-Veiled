# Vowkeeper: The Veiled 0.3.8 (Minecraft Java 26.3, Fabric)

**Download:** the jar is on the [Releases](../../releases) page. Install it next to Vowkeeper and Fabric API.

Two faceless, hooded figures give your vows a ritual. An add-on for **Vowkeeper 1.3.0** (Super Productivity); it also
works with the stand-alone vow mod, which plugs in through `VowSource` (see below). Vowkeeper itself needs **no changes**.

## The figures

| | The Votary | The Hooded Pilgrim |
| --- | --- | --- |
| What | A villager who takes a **Vow Altar** as his workstation | A wanderer who comes **at most once per real day**, often not at all |
| Look | Midnight-blue silk robe, gold trim, faceless hood, gold motes | Black, rain-soaked, ragged robe, frayed cords, gloves, two soul-fire lanterns circling him, dripping water |
| Ranks | Acolyte, Cantor, Celebrant, Hierophant, Oracle (Devotion 0 / 10 / 30 / 70 / 150) | None; brings 3 random rites per visit |
| Leaves | Never (a villager) | Soon after you make or seal a vow with him (once you close his screen), after at most 1 in-game day (`stayDays`, max 2), when you say farewell, or in smoke when struck |

Right-click either one to open the **rite screen**: rites on the left (like trade offers), the rite table in the middle,
your vows on the right, and tabs for **Wares** (emeralds) and your **Litany**.

## The rites

- **You never have to go back.** Rewards are settled on their own the moment Super Productivity reports a vow done or
  missed, wherever you are; the reveal waits in the Vowbook (K). Talking to the Veiled is only for *starting* rites.
- **Your Litany:** pick an opening and a closing line (24 of each; you start with 4, more come with Votary ranks and the
  Pilgrim). Each vow is woven in: *"By ember and by ink, I bind myself: Write the report, a heavy burden, before the third dusk. What I promise, I keep."*
- **Stronger lines:** the 24 openings and 24 closings come in five tiers, unlocked in order: Whispered (the 4 you start
  with, +0), Spoken (+1 %), Sworn (+2 %), Graven (+3 %), Dread (+5 %). The opening's and the closing's bonus add to a
  kindled vow (up to +10 %), fixed at the moment you kindle. Later lines are longer and darker, so they take longer
  to chant or type, and the rite gets louder: more runes, soul fire, deep bells, trembling words.
- **Kindling** (replaces the old Binding): hold a **Vow Candle** in your main hand, right-click a Votary or the
  Pilgrim, pick **Kindling** and a vow, then chant (hold **Hold to chant** or Space) or, from Cantor on, **Type it**.
  The vow now lives in that one candle: it takes the vow's colour (trivial white, easy yellow, medium orange, hard
  soul-blue, epic violet), glows, stops stacking and shows the vow, its difficulty and deadline in its tooltip (only to
  you; other players see "A sealed vow").
- **Candle levels I-V.** Power = 10 + 5 x level (+15 % at I, +35 % at V). New candles are level I.

| What happens | On a Vow Altar | Anywhere else (carried, in a chest, on a table) |
| --- | --- | --- |
| Vow kept | full power + Litany lines + 5 % if typed, the candle **rises a level** | half the candle's power (+ lines + typed), level unchanged |
| Vow missed | extra Debt of half the power, the candle stays, **falls a level** (not below I) | extra Debt of the full power, and the candle **is lost** |
| Candle broken off the Altar while the vow is open | the vow breaks: 15 Debt x level, candle lost | - |

  Either way the flame goes out and the candle is blank again (keeps its level and name), ready for the next vow.
- **Boons and tolls (0.3.0):** besides its Favor share, a candle gives a **boon** when its vow is kept and takes a
  **toll** when it's missed. The *kind* depends on the vow's difficulty, the *strength* on the candle's level (numbers
  below are per level). Kept elsewhere: half. Missed with the candle lost: double. Tolls are never random and can't hurt.

| Difficulty | Boon (kept) | Toll (missed) |
| --- | --- | --- |
| trivial | **Hearthlight**: 8 XP, Regeneration 8 s | **Guttering**: Hunger 20 s |
| easy | **Gilded Wick**: Luck 2 min, 3 gold nuggets, 12 % chance of golden carrots | **Leaden Wick**: Mining Fatigue 45 s |
| medium | **Forge Ember**: Haste 2 min (II from level IV), Fire Resistance 1 min, 1 emerald, 12 % chance of a Common Cache | **Cold Wax**: Slowness + Weakness 45 s |
| hard | **Soulflame**: Strength + Speed 90 s, 25 XP, 20 % chance of an enchanted book (certain at V), Uncommon Cache from level III | **Soot in the Eyes**: Darkness 15 s, Bad Luck 3 min, -15 XP |
| epic | **Violet Vespers**: Hero of the Village 10 min (II from III), Absorption II 1 min, 50 XP, **Vesper** comes (40 % + 12 % per level), Rare Cache at V | **The Veil Turns Away**: Weakness II, Slowness, Mining Fatigue II 1 min, -30 XP, Vesper shuns you 1 day |

- **Vesper, the Veiled Trader:** a tall figure in violet velvet and bone-white lace, a black lace veil where a face should
  be, silver chains hung with charms, and a crown of seven violet-and-gold candle flames above her hood. She comes (at
  most once a real day, 4-10 blocks from you, even underground) for a kept epic vow that burned in a candle, and trades
  only with you, the normal Minecraft way, for emeralds: enchanted books at their highest level, enchanted diamond (at
  level V netherite) gear, totems, golden and enchanted golden apples, templates, discs, the elytra, a heavy core, Vow
  Candles of level III and V and more. Higher candle levels bring more deals (4 + level) and lower prices (5 % off per
  level). She leaves after 15 minutes or soon after you've bought everything; she can't be hurt.
- **Placing candles:** right-click a block with a candle: up to four share one spot, and right-click with an empty hand
  takes the last one back unharmed. On top of a Vow Altar only one kindled candle fits, and it can't be taken back: it
  burns until the vow ends (breaking it breaks the vow). Everyone sees the flames and colours; nobody else sees titles.
- **Renaming** a candle on an anvil is encouraged ("Grandmother's Taper"): names and levels keep candles apart, so you
  can choose which one carries which vow. Blank candles only stack with blank candles of the same level and name.
- **Jade:** looking at placed candles shows each candle's name, level, power, colour and, for your own, the vow, deadline
  and what keeping or missing would do.
- **Pledges** (a pledge rides on its own; it no longer needs a candle):

| Pledge | Rank | Kept | Broken |
| --- | --- | --- | --- |
| Votive Offering (valuables, size by the vow's weight) | Acolyte | items back + 15 / 30 / 50 % | items to the Collector's vault (72 h, ransom) |
| Weighted Oath (1 blank Vow Candle, lowest level first) | Cantor | reward x1.5 | penalty x1.25 |
| Vigil (valuables, on a habit, 7 days) | Cantor | +25 % of its Favor per kept day, items back, Uncommon Cache | under half the goal: items to the vault |
| Ember of Haste (1 Veiled Wax) | Celebrant | +40 % and a Common Cache if done by the sooner date | only the bonus is lost |
| Absolution (1 wax + 2 candles) | Celebrant | broken vow finished within 48 h: the rest of its Debt is lifted | - |
| Echo Seal (1 Echo Shard or 3 wax) | Hierophant, 1/week | the whole reward again + a Loot Cache | seal lost |
| Twin Seal (valuables + 1 wax) | Oracle, 1/day | items back doubled | items to the vault |
| Omen (2 wax) | Oracle | swap one unfinished weekly trial | - |

- **The Pilgrim's rites** (3 drawn per visit): Twin Seal, Echo Seal, Ember of Haste (no rank needed), Lightened Burden
  (halve a ransom), Wax for Ash (1 wax per 10 Debt, up to 30), Pilgrim's Fragment, Omen, Wayfarer's Gift (an Uncommon
  Cache if you kept a vow today), and Vow under the Rain (stand-alone mod only: make a vow with him, +20 %).
  He also sells wax, candles and one curio, and leaves you a Litany line when he goes.
- **Fair play:** pledges close 1 h before a deadline; they need fresh data from Super Productivity (< 2 min); Twin and
  Echo seals only count if the vow stays open 4 h after sealing (otherwise the seal comes back); a trivial vow can't take a
  Twin Seal and offerings scale with the vow's weight; pledged items leave your inventory at once; un-ticking a kept vow
  takes the rite bonus back; a deleted vow gives its pledge back.

Rewards from rites appear as reveals in the Vowbook (chips like "Candle III on the Altar +25%"), exactly like Vowkeeper's own.

## Candle light and colored-light mods

A burning Vow Candle has a real, animated flame in its model, drawn at full brightness and coloured by its vow (white,
yellow, orange, soul blue, violet; warm gold when ungraded). It gives light: 7 for one burning candle, 3 more for each
other one (up to 15), and 12 on a Vow Altar. Minecraft's light itself has no colour, so the block tells colored-light
mods and shader packs which colour to use:

- **Block state:** `vowkeeper_veiled:vow_candle[flame=blue]` (values `none`, `ivory`, `white`, `yellow`, `orange`,
  `blue`, `violet`; the flame of the hardest vow burning in that block). Any mod or shader pack that maps block
  states to light colours can use it. In a shader pack's `block.properties`, add e.g.
  `vowkeeper_veiled:vow_candle:flame=blue` to the line the pack uses for soul lanterns.
- **Data file:** `assets/vowkeeper_veiled/light_colors.json` lists the colour (hex) of every `flame` value.
- **Java:** `net.veiled.api.CandleLight.rgb(state)` and `.level(state)`.

## Editing the words and numbers

Three files in the `config` folder are meant for editing (they're created on the first start, with everything filled in;
after saving, type `/veiled reload` in the game). Each starts with a `_help` list that explains it.

| File | What's in it |
| --- | --- |
| `vowkeeper_veiled_story.json` | Every word of the rites, English and German: the mantra's shape (`{opening} I bind myself: {vow}, {weight}, {when}. {closing}`), how difficulties and deadlines are spoken, the 48 Litany lines by tier and the tier bonuses, every rite's name and description, and what the Pilgrim and Vesper say |
| `vowkeeper_veiled_candles.json` | A candle's power (10 + 5 per level), the break-off Debt, and every boon and toll by difficulty: effects, XP, items, books, caches, Vesper's chance |
| `vowkeeper_veiled_vesper.json` | Vesper's name, how long she stays, how many deals she brings, her discount, and her whole list of wares with weights and prices |

A file with a mistake isn't lost: it's saved as `.broken`, the chat tells you, and the old words stay until it's fixed.
On a server, the server's files count; they're sent to each player with the rite screen.

## Language

English and German. The mod follows Minecraft's language (Options > Language; any "Deutsch" turns it German): the rite
screen, messages, rewards, item names and the Litany lines themselves (your mantra is then spoken, and typed, in German).
To choose one regardless of Minecraft's setting, set `"language": "de_de"` or `"en_us"` in `config/vowkeeper_veiled.json`
(`"auto"` = follow Minecraft). Texts are in `src/main/java/net/veiled/core/LangDe.java` and the `lang` folder.

## Items

| Item | Recipe |
| --- | --- |
| Vow Candle (x2, level I) | candle + gold nugget |
| Veiled Wax | honeycomb + ink sac + amethyst shard |
| Litany Scroll | 2 paper + gold nugget (use it to hear your Litany) |

## Commands (for testing)

Allowed in singleplayer, or on a server with `"testCommands": true` in `config/vowkeeper_veiled.json`:

- `/veiled pilgrim`: the Pilgrim comes now (stand outside, on the surface).
- `/veiled devotion <1-200>`: adds Devotion to the Votary next to you (150 = Oracle).
- `/veiled boon <difficulty 1-5> <level 1-5> [altar|elsewhere|missed|lost]`: gives a boon or toll now, to try them.
- `/veiled vesper [level]`: Vesper comes now, with wares for that candle level.
- `/veiled reload`: re-reads the story, candles and Vesper files.

## How it's built

| Folder | What |
| --- | --- |
| `src/main/java/net/veiled/core` | Pure rules, no Minecraft: `Rites` (ranks, pledges, fair play, outcomes, the Pilgrim), `Kindle`, `Boons`, `VesperDeals`, `Story`, `Litany`, `Days`, `Model` |
| `src/test/java/.../RitesChecks.java` | 197 checks of every number above |
| `src/main/java/net/veiled` | Server half: registration, the Pilgrim, Vesper (`Vesper`, `Wonders`), boons and tolls (`BoonGiver`), Vow Candles (`VowCandleItem/Block/BlockEntity`, `CandleLedger`, `CandleData`), actions, upkeep, saving |
| `src/client/java/net/veiled/client/compat/VeiledJade.java` | The Jade plugin (loaded only when Jade is installed) |
| `src/main/java/net/veiled/api/VowSource.java` | The interface a vow mod implements |
| `src/main/java/net/vowkeeper/VeiledBridge.java` | Vowkeeper's `VowSource`. It sits in Vowkeeper's package inside this jar, so Vowkeeper needs no change |
| `src/client/java/net/veiled/client` | The rite screen, the Pilgrim's renderer, copies of Vowkeeper's `Gfx` / `Ui` / `Sfx` |
| `tools/make_textures.py` | Draws the textures (already included) |
| `deps/vowkeeper` | Vowkeeper 1.3.0's source, compiled only so The Veiled can see its classes (never packed into the jar) |
| `.github/workflows/build.yml` | Builds on every push; a new `mod_version` publishes a release |

## Releasing a new version

1. Change `mod_version` in `gradle.properties` (e.g. `0.1.5`) and push to `main`.
2. GitHub builds it (tab **Actions**). Because no release `v0.1.5` exists yet, it tags that commit and puts
   `vowkeeper-veiled-0.1.5.jar` on the **Releases** page. Pushes without a new version only build.

Version-sensitive Minecraft calls are in `Compat.java`, `Content.java`, `Pilgrim.java`, and on the client in `Gfx.java`,
`RiteScreen.java` (input events) and `PilgrimRenderer.java`.

## Likely spots to adjust after the first build

Written against Minecraft 26.3 names without compiling against it:

- `Content`: `PoiHelper.register(...)` (Fabric 26.1 renamed `PointOfInterestHelper` to `PoiHelper`), `EntityType.Builder...build(key)`,
  `FabricDefaultAttributeRegistry`, `RegistryEntryAddedCallback`.
- `Compat.makeProfession`: builds `VillagerProfession` by its record parts, so it should survive changes; check the log line if it fails.
- `Compat`: `level.dimension().identifier()`, `getVillagerData().profession()/level()/withLevel()`, `MemoryModuleType.JOB_SITE`,
  `performPrefixedCommand`, `sendSystemMessage(component, true)`.
- `Pilgrim`: the package `net.minecraft.world.entity.npc.wanderingtrader`, `hurtServer`, sound method names.
- `PilgrimRenderer`: `WanderingTraderRenderer` and `VillagerRenderState`.
- `RiteScreen`: `charTyped(CharacterEvent)`, `keyReleased(KeyEvent)`, `mouseReleased(MouseButtonEvent)`, `event.key()`.

## For the stand-alone vow mod

Implement `net.veiled.api.VowSource` and list it in that mod's `fabric.mod.json`:

```json
"entrypoints": { "vowkeeper_veiled:vow_source": ["your.package.YourVowSource"] }
```

Return `canCreate() = true` and implement `createVow(...)`, and The Veiled offers **Make a vow** at the Votary (and
"Vow under the Rain" with the Pilgrim): name, difficulty, deadline, then the mantra; if you hold a blank Vow Candle the new vow is kindled into it.
`altarBlocks()` adds its own altar block as a Votary workstation.

## Not in 0.1.0 (from design addendum 12)

The "Full Litany" combo step, deeds for the rites, the Votary's Hood, the Pilgrim's staff as a model (he has circling
soul-fire lanterns instead), his "skipping", arriving only at dusk, and whispering villager sounds for the Votary
(he still sounds like a villager). Devotion belongs to each Votary (shared by everyone who uses him), like a villager's
experience.

## New in 0.4.1

- Fixes worlds not loading with 0.4.0 ("Errors in the currently selected data pack(s)"): the Pilgrim's Compass recipe used a recipe category Minecraft 26.3 doesn't know.
- Every build now starts a real server before it's released: the previous version creates a world, the new one must load it, and a fresh world too. A version that breaks worlds can't be released any more.

## New in 0.4.0

- **Figures stand still** while you talk to them, so a typed mantra no longer fails because they wandered off.
- **Habits in candles:** a habit that's due today can be kindled into a candle like a task.
- **Naming candles (anvil):** the first name is free of risk and makes its vows pay more. Every later name is a gamble: the bond may grow, or fall a little more often and a little harder. Bigger at higher levels and with more renames.
- **Pilgrim's Compass** (compass + 2 Veiled Wax): points to the Pilgrim when he is here; otherwise to a far place. Walk 200 blocks toward it for a 20 % chance he comes (once a day).
- **Pentagram ritual:** place 5 blank Vow Candles together (any level), hold Veiled Wax in one hand and flint & steel or a fire charge in the other, and right-click them. The candles burn, the screen darkens once, the candles drop, and the Pilgrim arrives.
- **Longer stay:** after a vow the Pilgrim waits 5 more minutes for more vows.
- **Mending:** put a blank candle on a Vow Altar that a Votary (rank 3+) works at and offer emeralds. More emeralds, better odds of lifting a bad bond; 20+ may strengthen it. Plain screen, or a short cinematic scene (auto when Cinematic Interactions is installed; set auto/on/off in settings).
- **Settings screen** (Mod Menu → The Veiled): how often the Pilgrim comes (never/rare/normal/often/daily), presence hint, cinematic mending, candles sinking with lowered blocks, language, particles.
- **Candles on chiseled or lowered blocks:** candles sit on any block with a top surface and follow blocks that mods draw lower.
- **Commands:** `/veiled votary [rank]` summons a Votary where you look, `/veiled altar` places a Vow Altar there, `/veiled vesper [level]` summons Vesper, `/veiled pilgrim` the Pilgrim.
- **German:** every text is translated; the build fails if a new text lacks German.
