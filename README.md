<img src="src/main/resources/assets/greenhouse-tool/icon.png" width="128" alt="Greenhouse Tool icon">

# Greenhouse Tool

A Fabric mod for **Minecraft 26.2 and 26.3** that brings the [SkyShards Greenhouse](https://greenhouse.skyshards.com/) flow rankings into Hypixel SkyBlock, previews layouts on your plot through Skyblocker, and tracks what your greenhouse actually earns.

## Requirements

| | 26.2 | 26.3 |
|---|---|---|
| Jar | `greenhouse-tool-<ver>+26.2.jar` | `greenhouse-tool-<ver>+26.3.jar` |
| Fabric Loader | 0.19.3+ | 0.20.1+ |
| [Skyblocker](https://modrinth.com/mod/skyblocker-liap) | 6.11.0+ | 6.12.0-beta.2+ |

Plus Fabric API and Java 25. Skyblocker provides the plot preview, the crop icons and Garden detection.

## Looking for the mouse settings, accounts or the etherwarp zoom?

Everything that has nothing to do with the greenhouse is its own mod: **[Universal Tool](https://github.com/TPollheimer/Universal-Tool)** (mouse settings, account switcher, etherwarp zoom, menus opening with the cursor in the middle, server textures that stay loaded, and since 1.22.0 the gemstone meme). It takes your saved accounts and settings over on its first start; the two mods work side by side or alone.

## Using it

Press **J** (rebindable under *Greenhouse Tool* in Controls) or run `/ght`. The ⚙ button opens the settings.

**Flows tab** – the community flows from greenhouse.skyshards.com, ranked like on the site:

- Filters: Ironman / Normal, sort by Coins / Uptime / Effort / Likes, plot count, *I have the starting items*, search, and **Every N** (how many growth cycles between your logins; coins/day are SkyShards' simulation at that frequency).
- Click a flow to see its guide: coins/day at every login frequency, what it grows and uses, starting items, the author's description, and every plot's steps with the conditions to move on, a 10×10 picture of the layout, and the author's script notes.
- **Show on plot**: stand on your greenhouse and press it. The mod hands the step's layout to Skyblocker (`/skyblocker garden greenhouse paste`), which draws it as ghost crops. The layout is turned and mirrored the way the plot is set up: every step of the flow is laid over the plot, plants and ground, and the way that fits counts (if the plot is still loading, it's checked again once everything is there). ⟲ ⟳ rotate, ⇋ mirrors, ✕ removes the preview.
- **Track this flow** puts the flow on the HUD and compares your real profit with what SkyShards expects.

**Themes**: click the theme button in the top bar (or `/ght theme <name>`) to switch between **Greenhouse Glass**, **Botanist's Ledger** and **Night Lab**. Themes are plain JSON: drop your own into `config/greenhouse-tool/themes/` (start with `"extends": "glass"` and change only the colors you want; see `src/main/resources/assets/greenhouse-tool/themes/` for every key).

**Tracker tab** (`/ght tracker`) – your logged harvests, profit today / last 24h / per day / all time, average per harvest, next growth stage, next harvest, and a profit chart and item breakdown for the last 7 days, the last 30 days or all time (chip next to the chart).

### How tracking works

- Breaking crops or mutations on a greenhouse plot starts a harvest. Items that land in your inventory and the `[Sacks]` chat summaries during the next 40 seconds are added to it.
- Items are valued at **NPC prices** (the table SkyShards uses for the Ironman board; mutation items count as 0). Edit `config/greenhouse-tool/npc_prices.json` to change a price.
- **Next growth stage**: open the Plant Diagnostics menu once. The mod reads its *Next Stage* timer and keeps counting from there.
- **Next harvest** = *Every N* growth cycles after the cycle your last harvest fell in. You get a chat ping and a sound when it's time (toggle in the Tracker tab).

### Commands

| Command | What it does |
|---|---|
| `/ght` | Open the window where you left it (same flow and tab) |
| `/ght tracker` | Open the tracker |
| `/ght theme [name]` | List themes, or switch to one |
| `/ght every <n>` | Set how many growth cycles you wait between harvests |
| `/ght cycle <time>` | Set your growth cycle length, e.g. `/ght cycle 1h 44m 20s` (default ~1h 44m, max stats) |
| `/ght gear` | Print the gear check in chat |
| `/ght stage <time>` | Set the time to the next growth stage by hand, e.g. `/ght stage 1h 20m` |
| `/ght tour` | A short walk through what the mod does, with examples (offered once to new players) |
| `/ght whatsnew` | What changed since the version you had before (a chat line offers it after an update) |
| `/ght plots` | All your greenhouses: a coloured map of each (ready to harvest, growing, needs water, chorus, ingredient, decays soon), chorus chance, what's next. Click one to see it from above: every plant as its icon with stage and water, details on hover |
| `/ght export` / `/ght import` | Save your harvests as a file / add the ones from a co-op member |
| `/ght traps` / `traps stop` | When your pest traps are full / no more reminders until they fill up again |
| `/ght copylayout` | Copy the plot you're on as a SkyShards Designer link (also a button in the `/ght plots` top-down view) |
| `/ght flow next` / `back` | Move the plot you're on to the next / previous step of the tracked flow (same as ▶ ◀ in the hologram panel) |
| `/ght flow show` / `detect` | Show this plot's step layout / work out the step again from what's planted |
| `/ght settings` | Settings: turn things off, theme, HUDs, tracker, rankings, files |
| `/ght hud` | Drag the tracker HUD and the hologram panel where you want them (arrow keys nudge, Shift ×10, R resets) |
| `/ght hud on` / `off` / `<x> <y>` | Turn the HUD on or off, or place it exactly |
| `/ght reset confirm` | Delete your harvest history |

### Ground blocks

Skyblocker's paste preview shows the crops but not what they're planted on. While a layout is pasted, Greenhouse Tool colours every ground block under it that isn't right yet: farmland (orange), soul sand (blue), sand (yellow), end stone (cyan), mycelium (purple), netherrack (red). The hologram panel lists how many of each are still to place. Mutation spots get their ground when the layout was pasted from Greenhouse Tool; planted crops always do.

### What harvests are worth

The tracker values everything you harvest, enchanted and compacted items included, at NPC prices from Hypixel's item list, or at Bazaar prices. Switch with the button above the item list or in Settings (NPC, Bazaar instant-sell, Bazaar sell offer, best of both). Only crop items count from your inventory, and nothing is counted while a menu is open.

### Harvests of two players in one history

If a co-op member harvests your greenhouses with the mod on their PC, their harvests are only in their history. To add them to yours:

1. They press Settings → Harvest tracker → **Export** (or `/ght export`) and send you the file `harvests-<name>.json` from the folder that opens (`config/greenhouse-tool/share`). It only holds harvests: when, what and how much. Never share the rest of the config folder.
2. You put it into the same folder on your PC (Export opens it) and press **Import** (or `/ght import`).

A harvest that's already there isn't added again, so you can do this as often as you like. Your growth timer and settings stay yours, and the history from before is kept as `tracker-before-import.json`. The file doesn't say which SkyBlock profile a harvest was on: everything in it is added.

### Gear check

In the Garden a small box checks your farming setup: **Rose Dragon** pet, **Helianthus** armor (4/4), **Rooted** equipment (3 of necklace/belt/gloves) and **Zorro's Cape**. While you hold a farming tool and look at a mutation or a normal crop, it also says whether that's the best tool for it and whether the needed Turbo enchants are on it (e.g. Coalroot: Gauss Carrot Shovel with Turbo-Potato and Turbo-Warts). Green is right, red is wrong, grey is not known yet. When you enter the Garden, anything wrong is also listed in chat.

The pet and equipment come from Skyblocker, which only knows them after you've opened `/pets` and `/equipment` once. `/ght gear` prints the check in chat. The rules live in `gear.json`: Settings → Gear check → Edit rules puts a copy in the config folder that you can change (Reload applies it).

### Hologram panel

After **Show on plot** (or for the flow you're tracking), a small panel on screen shows which layout is on the plot and has buttons to rotate, mirror, go to the previous/next layout of the flow, and show/hide it. While playing, the mouse belongs to the game: **open chat (T) and click the buttons**. If you turn a layout by hand, it stays that way on that greenhouse until you restart the game (`/ght flow detect` forgets it).

You can also bind keys for all of these under *Greenhouse Tool* in Controls (unbound by default).

### Plant timers

A small "37/120" over every growing mutation in the greenhouse you're on; placed and fully grown mutations get none. The stage is read from how the plant looks: blocks and armor stands are compared with MagicAddons' stage table, then narrowed with stages read in game: Greenhouse Companion's table of what each cell looks like at which stage (read with Crop Diagnostics), Magic Jellybean's shape (one sugar cane block per 12 stages, the melon stem and head give the rest) and All-in Aloe's own "Stage N" (see Credits). So you don't need to check plants one by one. Where a look fits several stages it shows a range ("~30–40/120") until you look at the plant once with the Plant Diagnostics Tool; that reading is then counted on with the growth-stage ticks. The plot is read when you arrive on it, right after you break, place or use something there, a few seconds after each growth-stage tick, and otherwise once a minute. `/ght plants dump` writes what it recognised to `config/greenhouse-tool/plants-dump.txt`. Settings → Plant timers.

### Water

For every growing plant that will run dry before it's grown: its water level over it ("Water 45%", plus "needs water in 3h" when it would reach −100 % before it's grown, which is where it stops growing) and a coloured box on its soil: black at −100 %, red getting lighter towards yellow at 0 %, then green, dark green at 100 %. A plant with enough water to grow fully shows nothing. The text is always light blue; "Water ?" means the plant's water was never read (hold a watering can near it). The level comes from the Plant Diagnostics Tool ("Water: 45/100"), the bars Hypixel shows for a few seconds after you use a watering can, or 0 % for a plant that just appeared, (a mutation you never watered gets a worst-case estimate from its stage, marked "~": it starts at 0 % and every stage costs water; the first real reading replaces it), and is counted down tick by tick: 20 per tick, 26 beside Water Drain (Immunity blocks the drain), plus a little for each growing Soggybud beside it. Water Retain is left out on purpose: measured in game the loss stayed at 20 beside it, and the wiki lists a bug where water modifiers don't apply while the Garden is unloaded, so counting it would warn too late; fully grown and placed plants don't drink. See [docs/MECHANICS.md](docs/MECHANICS.md) for all the Greenhouse rules the mod uses. Settings → Plant timers.

### Magic Jellybean at 108/120

When more of a plot's Magic Jellybeans reach 108/120 or are fully grown, one chat line says how many: "Plot 9: 10/12 Magic Jellybeans are at 108/120 or more", later "12/12 … are done". When all of them are at 108 (the time to switch to the Jellybean + Chorus layout) there's also a title with a sound. Their labels turn pink, and the tracker HUD counts down "Jellybean 108" to the first one. The stage it goes by is the lowest it can be at, so it's never early. Settings → Plant timers.

### Chorus collision

Each tick every growing Chorus Fruit jumps to a random free tile; when there are more of them than free tiles, the rest land on random occupied tiles and destroy what's there. The tracker HUD shows the exact chance of losing a plant at the next tick, and the chorus to take ("harvest 1", "break 2" over them) until the chance is at or under the loss you accept (0.2 % by default): ripe ones are harvested first, then the youngest broken. Settings → Chorus & protection.

### Break protection

Holds back your own click (nothing is sent) when you'd break: a young chorus that isn't in the break order, a mutation while pests lower your Farming Fortune ("The Garden" on the scoreboard is red), or a grown crop or mutation with the wrong tool while the right one is in your inventory (all on by default); a mutation that isn't harvestable yet, or any mutation while your Farming Fortune is under a threshold (both off). Settings → Chorus & protection.

### Harvest or ingredient

Some plants on a plot are there to be harvested, others stay to grow more mutations. The mod tells them apart like this:

1. Normal crops always count as harvest.
2. With a tracked flow that fits the plot, its layout decides: what it has you place is an ingredient, what grows on its target spots is the harvest.
3. A mutation you placed is an ingredient.
4. Otherwise the recipes decide: a mutation is an ingredient if another one that needs it stands, or could spawn, right next to it with the rest of its recipe around it.

To know what was placed, the mod remembers per greenhouse what it saw growing (or appear on an empty cell) and what you put down yourself. Mutations that were already fully grown the first time it reads a plot have no history: those go by the layout and the recipes. The mod needs a moment on a plot until everything there has loaded (usually 3 to 5 seconds, 20 at most): it says "Analysing plot 4…" in chat when you arrive and "Done analysing plot 4" when it's ready, and only does so if a growth stage passed or a decay attempt was due since your last visit (Settings → Plant timers). `/ght plots` colours them, hovering shows what a plant helps grow and what it grows from, and on the plot everything ready to harvest gets a green outline (Settings → Plant timers).

### Coming up

A small list of what's next over all your greenhouses, soonest first: when plants may decay, when growing mutations are fully grown, and when one needs water before it's grown (a plant that's grown before it would run dry isn't listed). Fully grown is green, needs water blue, decay red. Things of the same kind at about the same time are one line, whatever the crop or plot ("2× Magic Jellybean, 1× Lonelily needs water · Plots 4, 12"). Fully grown counts as placed, so a grown Magic Jellybean doesn't set off the 108 alert either. Harvest and Jellybean 108 stay in the tracker HUD. Snoozling asleep, Thunderling charged, Glasscorn, Aloe and Fleshtrap meat can be added under Settings → HUDs → "Plant specials too". By default it sits just left of the scoreboard; `/ght hud` moves it, R puts it back. When something on the list comes due you get one chat line and a sound.

Watering is one line there: when you have to be there at the latest, how many plants to water on which plots, and how long you're free after that. The plan takes along plants that would only need water a bit later if that saves you a second trip. `Settings → HUDs → Watering as one trip` switches back to a line per kind of plant.

**What to keep:** when mutations you still need are ready to harvest, the list says how many not to sell ("keep · 4× Chloronite"), a label over them on the plot does too, and `/ght plots` shows the whole list with the reasons. It counts what your tracked flow still has you place (the step each plot is on and the next one), plus one for every ingredient that may decay within a day, minus what's in your inventory (sacks aren't counted).

The text over your plants is grouped: one label per kind ("14× Sunflower 7–8/15 · Water 40% · needs water in 5h"), and everything about the plant you look at (up to 12 blocks away). `Settings → Plant timers → One label per kind` brings back a label over every plant. HUD boxes that would overlap are drawn apart; the places you set stay saved.

Decay comes from the Diagnostics Tool's "Decay Info", and Fleshtrap's food from its bar, so a plant shows those after you've looked at it once. A crop only decays when it has no "(Combined) Mutates Remaining" left *and* its decay timer has run out. While it still has mutations to go, the mod forecasts when they're used up: for each spot where a mutation using that crop grows, the time until it's grown, the average wait until a new one spawns, and what each spawn uses, assuming you harvest right away. After two days of watching a plot it uses the real pace instead. Only a decay attempt expected within a day turns the plant red; otherwise the top-down view says how many are left ("34 to go"), and hovering says about when they run out. With none left the next attempt works, so it says "will decay"; a forecast says "may decay". "check" means the count was never read: use the Diagnostics Tool on one of them. The mod counts them down itself: when a new mutation spawns on its own, the neighbours its recipe used have helped once more. All mutations of one kind on a plot share one count and one decay timer, and a timer that runs out too early is pushed back 24 h (rules and recipes from SkyShards' simulator and data, MIT). Spawns are only counted once the plot has fully loaded (a few seconds after you arrive), also those from while you were away, so a plant that just loads late isn't mistaken for one. Crops that never decay (Magic Jellybean and others) never get one. Greenhouses you aren't on are counted forward from when you last saw them; `/ght plots` says how long ago that was.

When you join SkyBlock you get one short chat message per greenhouse with something to do: how many plants are ready to harvest, how many need water (now, or within 6 hours), and how many will (or by the forecast may) decay within a day. Below that is the total ready to harvest over all greenhouses, by kind; the chat line when new plants are fully grown shows it too. It's counted forward from your last visit; click it for `/ght plots`. Nothing is sent if everything's fine. Settings → HUDs → "Summary when you join".

### Magic Jellybean and the Sugar Cane contest

The top of `/ght plots` says how many of your Magic Jellybeans are fully grown over all greenhouses, when the last one is, and when the next Sugar Cane contest from then on starts (your local time). Hover it for each plot and the contests after that. The contest times come from Skyblocker's event calendar. They're known for the running SkyBlock year only (about 5 days): Hypixel draws the next year's crops when it starts.

### Pest traps

A chat line when your Pest, Mouse or Vermin Traps are full, wherever you are on SkyBlock, then a reminder every 5 minutes until you've emptied them. **[Garden]** warps you there when you click it, **[Stop]** ends the reminders until the traps fill up again. Settings → Pest traps: turn it off, or change the minutes (off to 60).

In the Garden the mod reads which traps are full from the tab list (the Pest Traps widget has to be on, `/tablist`). Outside, Hypixel doesn't show that, so it's worked out: from when you emptied a trap and how long yours take. That starts at 40 minutes (players report about 10 minutes per pest; a Vermin Trap holds 4) and is corrected by what the tab list shows when you come back. Opening a trap's menu starts its time over (the tab list doesn't show when you empty one that isn't completely full). If the bait runs out while you're away, the mod can't know. `/ght traps` shows each trap.

### Switching to a new layout, step by step

With a layout pasted through Skyblocker, the hologram panel lists what's left: what to take out, which ground blocks to fix (the existing "Place:" line), what to plant. A small white "next" sits over the one cell to do next. It reads the same grids as Skyblocker's red frames and crop previews, so the two always agree, and it draws no boxes of its own on top of them. A 2×2 or 3×3 crop counts once, not once per cell.

### Copying a plot as a layout

`/ght copylayout` on a plot, or "Copy as layout" in its top-down view (`/ght plots` → click it), copies the greenhouse as a SkyShards Designer link: base crops and grown or placed mutations become what you plant, mutations that are still growing become target spots. Paste it with Skyblocker, or click the chat line to open it in the Designer and tweak it.

### Following a flow on your plots

With a flow tracked, the hologram panel shows where the plot you're on is in it: which step (worked out from what's planted: each step's layout is compared with the plot, turned and mirrored too), how well the plot fits that step ("Fits 82 %: plant 2 Carrot · take out 1"), and each of the step's exits with progress ("2/4 harvested", "1/3 cycles"). When an exit is met the plot moves to the next step, a chat line says so, and if the flow's layout is on the plot the next step's layout replaces it. Spawns and harvests are counted between readings of the plot, only once it's fully loaded. What the mod can't see (sacks, collected totals, scripts) is marked "?": check it yourself and press ▶. ◀ ▶ (or `/ght flow back` / `next`) move the plot to another step by hand; showing a step from the window does the same. The step is remembered per greenhouse and per profile. Settings → HUDs → "Follow the flow".

## Staying within Hypixel's rules

Greenhouse Tool only reads and displays: it never clicks, harvests, moves, or opens menus for you. What it sends to Hypixel:

- **Nothing extra while you play.** Rotating, switching or hiding the hologram runs Skyblocker's commands locally (client commands never reach the server); if Skyblocker's command isn't registered, the mod sends nothing.
- Once per start it asks GitHub for the newest release number, to tell you in chat when there's a new version (Settings, General turns that off). It downloads nothing.
- Prices come from Hypixel's public API (item list once a day, Bazaar at most every 10 minutes, and only when you value harvests at Bazaar prices). Rankings and guides come from api.skyshards.com. Both are cached.

## Performance

Everything that looks at the world or your inventory runs a few times a second on the game tick, not every frame: the HUDs reuse their text for a quarter of a second, the ground preview works out its boxes every 5 ticks, and the growth-timer scan only runs in the Garden. Downloads (SkyShards flows, Hypixel prices) run off the game thread and the caches have a size limit.

## Building and testing

```sh
./gradlew build                          # both versions, with unit tests
./gradlew :26.2:build                    # one version
./gradlew :26.2:runClientGameTest        # start the game, open every screen in every theme, save screenshots
```

Jars end up in `versions/<mc>/build/libs/`. GitHub Actions builds both on every push (download them from the run's *Artifacts*), runs the in-game test and pushes its screenshots to the `screenshots-<mc>` branches. Pushing a tag like `v1.1.0` publishes a release with both jars.

What the tests check:

- **Unit tests** (`src/test`): layout codes decode to the same counts the site shows; coins/day match greenhouse.skyshards.com's Ironman numbers exactly; guide steps and exits; sack-message parsing; tracker maths; every theme loads and its text passes WCAG contrast on its own panels.
- **In-game test** (`src/gametest`): the real client starts with Skyblocker, loads the live rankings, and opens the rankings, guide, tracker and HUD in every theme.
- **Mixin check** (CI): the two Minecraft methods the mod hooks into exist in that version's game jar.

## Supporting a new Minecraft version

Shared code lives in `src/`. Everything that depends on the Minecraft version is in `versions/<mc>/`:

- `gradle.properties`: Minecraft, Fabric and Skyblocker versions
- `compat/Gfx.java` (drawing), `compat/BaseScreen.java` (screen hooks and input), `compat/Platform.java` (screens, clipboard, keybinds, HUD, sounds)

To add a version: copy the newest `versions/<mc>` folder, update its `gradle.properties`, add it to the CI matrix, then fix whatever those files no longer compile against. The rest of the mod doesn't change.

## Credits

- Icon lettering: [Lilita One](https://fonts.google.com/specimen/Lilita+One) by Juan Montoreano (SIL Open Font License).
- Layout rankings, guides, game data and NPC price table: [SkyShards Greenhouse](https://github.com/Campionnn/SkyShards-Greenhouse) by Campion, MIT License, Copyright (c) 2026 Campion. This mod only reads the public API the site itself uses.
- Plot preview and crop textures: [Skyblocker](https://github.com/SkyblockerMod/Skyblocker).
- Growth timer approach: inspired by SkyHanni's greenhouse growth cycle display.
- Accurate growth-stage timer (following server ticks while in the Garden, learning the cycle length, Time Warp): approach from MagicAddons' greenhouse tick timing.
- Water measurements (flat 20 per stage, Retain not applying, Immunity cancelling Drain): [Greenhouse Companion](https://github.com/Skyblosk/greenhouse-companion) (GPL-3.0), measured with Crop Diagnostics.
- Stages read in game: [Greenhouse Companion](https://github.com/Skyblosk/greenhouse-companion)'s calibration table (GPL-3.0, Skyblosk; condensed to `looks.json`), its look keys, the Magic Jellybean shape reader and the All-in Aloe "Stage N" hologram.
- Harvest families (which items a crop can give): [GreenEssentials](https://github.com/DefinetlyNotRay/GreenEssentials) (LGPL-2.1, DefinetlyNotRay).
- Plot loading check: idea from [SkyGarden](https://github.com/Rippanda12/skygarden).
- Chorus collision, Soggybud drain and break protection: rules from MagicAddons (effects, Soggybud drain, chorus teleport, pest debuff). 
- Mutation recipes, minimum mutations and the decay rules (credit, 24 h push-back): [SkyShards Greenhouse](https://github.com/Campionnn/SkyShards-Greenhouse) data and simulator, MIT License, (c) 2026 Campion.
- Growth stages from the look of a plant: the crop stage table of [MagicAddons](https://github.com/MagicHappened/MagicAddons) by MagicHappened, GPL-3.0. `tools/stage-export` exports it to `stages.json` (see `.github/workflows/stage-data.yml`); Greenhouse Tool matches the plants in your greenhouse against it.

## License

GPL-3.0 (see `LICENSE`), since 1.8.0. Versions before 1.8.0 were released under the MIT License.
