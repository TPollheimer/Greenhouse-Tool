# Greenhouse mechanics

What the mod assumes about Hypixel SkyBlock's Greenhouse, and where each rule comes from. Collected December 2026
from the [Hypixel SkyBlock Wiki](https://hypixelskyblock.minecraft.wiki/w/Greenhouse), the
[SkyShards Greenhouse](https://github.com/Campionnn/SkyShards-Greenhouse) simulator and its notes (MIT), MagicAddons
(GPL-3.0), and what players reported in this project. **Observed** = seen in game; **guess** = nobody knows exactly.

## Plot and time

- 10×10 cells per Greenhouse, up to 3 Greenhouses on one shared clock. One growth tick = one **cycle** = one stage.
- Cycle length = 14,400 s ÷ (1 + 0.025·u + 0.0025·g + 0.001·a + D)
  - u = unique base-crop groups planted and not dried out, on all plots, + Flora Shard tier, max 10. Mushrooms count
    as one group, Sunflower and Moonflower as one.
  - g = Crop Growth, a = Greenhouse Speed, D = Desk Growth Speed upgrade: 0.05 × tier for 0–8, 0.5 at 9.
  - Minimum about 1 h 45 m. **Observed** (Oct 2026): a tick took about 6,500–6,900 s.
- Plants grow while you're offline.

## Order inside one tick

1. Growing Chorus Fruit teleports (Devourer roots spread).
2. Effects are worked out again.
3. Growth: every growing plant gains a stage unless it's dried out, skipping (water below 0) or waiting for you
   (asleep, rat, charged, hungry). Effects lock when it becomes fully grown.
4. Soggybud draws water from its neighbours.
5. Water loss.
6. Every empty cell rolls once for a spawn.
7. Decay timers count down.

## Effects

- A plant gives its effects to the 4 cells sharing an **edge** (not diagonals), never to itself.
- Effect Spread: a plant holding it (next to a giver) passes on everything else it holds; relays chain.
- Immunity removes negative effects from the plant holding it. An improved effect replaces the plain one.
- Effects are locked at full growth; harvests use the locked set (All-in Aloe: whatever it holds at harvest;
  Glasscorn: the set from the first time it reached stage 7).
- Yield: Harvest Boost +20 %, Improved +30 %, Harvest Loss −20 %. XP: Boost +20 %, Improved +30 %, Loss −20 %.

## Water

- From −100 to +100. New plants start at 0. Watering fills to 100. Plants that don't need water stay at 100:
  Cactus, Cocoa Beans, Nether Wart, both Mushrooms, All-in Aloe and others (`needsWater` in the stage table).
- **Loss per tick** while not fully grown. The wiki says 20 × (1 + Water Drain) / (1 + Water Retain) (Retain 0.5,
  Improved 1.0, Drain 0.3). **Observed** (Greenhouse Companion with Crop Diagnostics, 27 Oct 2026): a flat 20 per
  stage, 26 with Water Drain; Retain made no difference. The wiki also lists a bug where water modifiers don't apply
  while the Garden is unloaded. **The mod uses 20, or 26 with Drain, and ignores Retain** (warns early, never late).
  - Immunity blocks Water Drain.
  - **Observed**: a skipped stage used no water. About 1 in 3 plants skip one stage near −20 to −40, never twice.
- **Below 0**: each tick may skip the stage (chance unknown; SkyShards guesses 50 %). The mod's "needs water"
  time is the tick that reaches −100, if that's before the plant is fully grown (until 1.21.0: the tick below 0).
- **At −100**: the plant stops growing, gives and relays no effects, doesn't count for spawns or unique crops. It
  still decays. **Observed**: a stage that would reach −100 halts it instead, so from 0 a plant grew 4 more stages.
- Soggybud can't be watered; it takes water from neighbours (MagicAddons: 2.5 per neighbour per tick; SkyShards
  guesses 1.4) and its stage follows its water.
- **Bug** (wiki): water modifiers don't apply while the Garden is unloaded.

## Spawning

- Every empty cell rolls once per tick. Candidates: every mutation whose recipe and ground the cell meets (a 2×2 or
  3×3 needs its whole footprint empty on the right ground).
- Recipe counts are cells of the **ring** around the spot (8 around a 1×1, 12 around a 2×2, 16 around a 3×3). A big
  ingredient counts once per ring cell it covers. Growing plants, placed items and Dead Plants count; dried-out plants
  don't. A spawn of this tick never counts for another one.
- Chance = w·(1 + Bioanalysis) ÷ max(100, Σ w·(1 + Bioanalysis)); one draw picks at most one mutation.
  - Godseed rolls first on its own; an eligible Zombud spot can only grow Zombud.
  - Ashwreath's weight: 15 with 2 Nether Wart, 22.5 with 3, 30 with 4+.
- Specials: Lonelily needs nothing at all in its ring; Godseed needs all 6 positive effects on its empty 3×3;
  Jerryflower comes from a Jerryseed; Shellfruit from Turtlellini hit twice by Blastberry blasts.
- A new spawn starts at stage 1 (0-stage kinds are fully grown at once).
- Recipes and weights: `src/main/resources/greenhouse-tool/mutations.json` (from SkyShards' data.json).

## Decay

- Needs both: the decay timer has run out **and** the minimum mutations are used up.
- **Minimum mutations** ("Mutates Remaining" in the Diagnostics Tool, "Combined Mutates Remaining" when several share it): shared by all mutations of one type on a plot
  (the user saw this in game). Each spawn uses its ring inputs: per recipe entry, plants of that kind covering
  `count` ring cells, each plant once per spawn, dry ones skipped. Which ones when more stand there is unknown; the
  mod uses ring order (row by row from the top-left), like SkyShards.
- **Timer**: one per mutation type on a plot (the user saw this in game). It starts at placement or spawn, growth time
  included. When it runs out with mutations still to go, it's pushed back 24 h (a Dead Plant: 72 h), repeatedly.
- **Forecast** (the mod's estimate, not a rule): a spot whose mutation is there to harvest gives one spawn per (100 ÷ Σ w)
  ticks of waiting + (last stage − 1) ticks of growing, the first after its plant is grown; each spawn uses its ring
  inputs. Leaves out Bioanalysis and the time until you harvest. After 48 h and 3 spawns seen on a plot: the measured pace.
  The decay is expected at the first attempt after the count reaches 0.
- Base lifespans: most 3 days, many 5, Noctilume and Snoozling 6, Godseed and Jerryflower 10.
- Never decay: Magic Jellybean, Fleshtrap, All-in Aloe, Fire, Fermento.
- A decayed plant becomes a Dead Plant (3-day timer, minimum 10); a Dead Plant that decays leaves nothing.

## Special plants

- **Magic Jellybean**: 120 stages; harvestable from 12, drops × (1 + floor((stage − 12) / 12)), max 10. The mod's
  108 alert is for switching to the Jellybean + Chorus plot.
- **Chorus Fruit**: spawns only on End Stone; fully grown after 11 cycles. Every tick it's still growing (not the tick
  it spawns, but including the one it becomes fully grown) it teleports to an empty cell, which turns to End Stone.
  All jump at once, each to a different cell empty at the start of the tick; extra ones land on random occupied
  cells and destroy them (the higher stage wins between two Chorus).
- **Glasscorn**: fully grown at 7; harvest at 7 or 8; after 8 it wraps to 1 (decay timer not reset) and drinks again.
- **All-in Aloe**: 27 stages; growing out of stage 4 or higher rolls a reset to 1: 3 % leaving 4, +3 % per stage.
  Best harvest around 14 when checking every cycle.
- **Snoozling**: falls asleep at stages 5, 10 and 15 until woken.
- **Jerryflower**: stops at stage 5 until fed 10 Move Jerry.
- **Cheesebite**: a rat appears at stages 4 and 7; it stops until vacuumed.
- **Thunderling**: +2,000 charge per stage, stops at 16,000 (8 stages after spawning) until discharged.
- **Fleshtrap**: starts hungry, can't grow until fed, uses food per stage. The mod reads its food bar and counts
  20 % per tick (MagicAddons); SkyShards guesses 1 per stage with 6 per Enchanted Cooked Meat.
- **Blastberry**: a primed one explodes when removed, destroying the 8 cells around it (not other Blastberries).
- **Devourer**: roots spread into its ring and destroy what's there (40 % per tick).

## Patch history (what changed, and what it means for the mod)

From the Hypixel patch notes and the wiki's changelog pages, December 2025 to December 2026.

| Date | Version | Greenhouse change | In the mod |
| --- | --- | --- | --- |
| 2025-12-05 | Alpha | Greenhouse first on the Alpha network. | |
| 2025-12-12 | Alpha | Growth cycle 3 h → 4 h; Garden levels a quarter as effective, unique crops half as effective on cycle time. | Cycle formula base 4 h |
| 2025-12-12 | Alpha | Diagnostics Tool shows mutation info; All-in Aloe's hologram lined up with its stage; total growth stages in the Carpenter's guide. | Aloe read from its hologram |
| 2025-12-15 | 0.24 | Greenhouse released. | |
| 2025-12-18 | patch | Fixed unusually fast growth cycles after loading the Garden; fewer Mushroom, Cocoa, Carrot drops; Gloomgourd drops −65 %. | |
| 2026-01-13 | patch | Offline growth now counts bonuses; Moonflower effect fixed. | |
| 2026-01-27 | 0.24.1 | Diagnostics Tool shows decay time, how long a crop stays watered and whether it has enough water to grow fully. Rosewater Flask: up to 4 growth stages on the Greenhouse you stand in. | Decay read from Diagnostics; rescan after using an item |
| 2026-02-02 | patch | Noctilume decay 5 → 6 days; Shellfruit drops ÷5; Stoplight Petal minigame 30 → 20 s; lower-tier recipes need fewer crops. | Noctilume 6 days |
| 2026-02-04 | patch | Offline grace period: 3 cycles normal, then 5 cycles where mutations neither grow nor drink, then normal again. Zombud and Godseed spawn first. Breaking an ungrown mutation asks to confirm. | Grace period **not** modelled (see below) |
| 2026-02-17 | patch | Soggybud water siphon thresholds halved; Delicate no longer blocks breaking in the Greenhouse; offline grace changed: young mutations keep growing unless about to dry out. | |
| 2026-03-18 | patch | Tier 1 mutation drops about −50 % (Dustgrain, Witherbloom, Gloomgourd, Veilshroom, Shadevine, Scourroot, Choconut, Ashwreath). | |
| 2026-06-04 | patch | Desk Plant Yield fixed; yield buffs apply to more mutation drops. | |
| 2026-08-20 | patch | Mutation drop multipliers reworked (~60 mutations; e.g. Snoozling 4 → 21, Glasscorn 8 → 16, Ashwreath 0.3 → 0.15); **base crops decay after 72 h**; Timestalk Clone and Zombuddy shards nerfed; Glasscorn drops more Cactus, fewer Potatoes. | Base crops 3-day decay |
| 2026-10-06 | 0.27.2 | **Decay rework**: minimum mutation value + timer; timer +24 h while the minimum isn't met; same-type mutations combine their value; Dead Plants 72 h and 10. **Water no longer kills**: dry plants halt (no spawns, effects or unique bonus). Unique crops for max bonus 12 → 10; max growth +30 % → +25 %, yield +36 % → +25 %. PlantBoy keeps its stage on a failed attempt; a failed Stoplight minigame no longer destroys it; Thunderling halts when charged instead of exploding. Flora shard; Diagnostics "Sanity Check" shows which mutations can grow on a spot. | Decay countdown, shared per type; halted at −100; unique max 10 |
| 2026-10-13 | patch | Effect Spread made consistent; effects shown after reloading the island; yield bonuses no longer on mutation items and Ethereal Vines. | |
| 2026-11-17 | 0.27.3 | Big crop NPC price nerf (e.g. Wheat 6 → 2.5, Pumpkin 10 → 3, Melon 2 → 0.5); Helianthus 275k → 500k; "the Greenhouse still generates too many Coins". | Tracker reads prices from Hypixel, not a fixed table |
| 2026-12-08 | 0.28 | Copper renamed to Brass. | |

**Open questions.** Whether the offline grace period (Feb) still exists since water stopped killing plants (Oct) is not
stated anywhere; SkyShards' simulator lets plants grow every cycle offline, and so does the mod. A Diagnostics reading
puts any plant right. Noctilume only grows while you're online and have set the time of day, so the mod doesn't time
it ahead.

## Not modelled by the mod

Spawn chances per cell, yields and drops, Bioanalysis, Mutation Serendipity (1 % re-mutation at level 10), skipped
stages below 0 water (growth projections assume no skips), Puffercloud area damage, harvest minigames.
