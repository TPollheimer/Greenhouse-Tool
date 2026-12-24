# Greenhouse Tool

A Fabric mod for **Minecraft 26.2 and 26.3** that brings the [SkyShards Greenhouse](https://greenhouse.skyshards.com/) flow rankings into Hypixel SkyBlock, previews layouts on your plot through Skyblocker, and tracks what your greenhouse actually earns.

## Requirements

| | 26.2 | 26.3 |
|---|---|---|
| Jar | `greenhouse-tool-<ver>+26.2.jar` | `greenhouse-tool-<ver>+26.3.jar` |
| Fabric Loader | 0.19.3+ | 0.20.1+ |
| [Skyblocker](https://modrinth.com/mod/skyblocker-liap) | 6.11.0+ | 6.12.0-beta.2+ |

Plus Fabric API and Java 25. Skyblocker provides the plot preview, the crop icons and Garden detection.

## Using it

Press **J** (rebindable under *Greenhouse Tool* in Controls) or run `/ght`. The ⚙ button opens the settings.

**Flows tab** – the community flows from greenhouse.skyshards.com, ranked like on the site:

- Filters: Ironman / Normal, sort by Coins / Uptime / Effort / Likes, plot count, *I have the starting items*, search, and **Every N** (how many growth cycles between your logins; coins/day are SkyShards' simulation at that frequency).
- Click a flow to see its guide: coins/day at every login frequency, what it grows and uses, starting items, the author's description, and every plot's steps with the conditions to move on, a 10×10 picture of the layout, and the author's script notes.
- **Show on plot**: stand on your greenhouse and press it. The mod hands the step's layout to Skyblocker (`/skyblocker garden greenhouse paste`), which draws it as ghost crops. ⟲ ⟳ rotate, ⇋ mirrors, ✕ removes the preview.
- **Track this flow** puts the flow on the HUD and compares your real profit with what SkyShards expects.

**Themes**: click the theme button in the top bar (or `/ght theme <name>`) to switch between **Greenhouse Glass**, **Botanist's Ledger** and **Night Lab**. Themes are plain JSON: drop your own into `config/greenhouse-tool/themes/` (start with `"extends": "glass"` and change only the colors you want; see `src/main/resources/assets/greenhouse-tool/themes/` for every key).

**Tracker tab** (`/ght tracker`) – your logged harvests, profit today / last 24h / per day / all time, average per harvest, next growth stage, next harvest, and a profit chart and item breakdown for the last 7 days, the last 30 days or all time (chip next to the chart).

### How tracking works

- Breaking crops or mutations on a greenhouse plot starts a harvest. Items that land in your inventory and the `[Sacks]` chat summaries during the next 40 seconds are added to it.
- Items are valued at **NPC prices** (the table SkyShards uses for the Ironman board; mutation items count as 0). Edit `config/greenhouse-tool/npc_prices.json` to change a price.
- **Next growth stage**: open the Plant Diagnostics menu once. The mod reads its *Next Stage* timer and keeps counting from there.
- **Next harvest** = *Every N* growth cycles after the cycle your last harvest fell in. You get a chat ping and a sound when it's time (toggle in the Tracker tab).

### Switching accounts without restarting

Click **Accounts: <name>** in the top-left of the title screen or the server list (or run `/ght accounts`).

- **Import from Prism** copies the Microsoft accounts you're already signed in to in Prism Launcher (read from Prism's `accounts.json`; nothing in Prism changes).
- **Add account** signs in with Microsoft: open microsoft.com/link, enter the code shown, sign in. The game never sees your password.
- Select an account and press **Switch** (or double-click it). Switching works from the menus; leave a server first.
- The account Prism started the game with is listed too, so you can switch back during the session.

Saved accounts live in `config/greenhouse-tool/accounts.dat`, encrypted with a key tied to this computer and OS user (`accounts.key`). That keeps a copied file from working elsewhere, but programs running as you can still read it, like Prism's own `accounts.json`. **Never share your config folder.**

Sign-in uses Prism Launcher's Microsoft app id, since Mojang only lets approved apps sign in to Minecraft. If you get your own app approved, set `msaClientId` in `config/greenhouse-tool/config.json`.

### Commands

| Command | What it does |
|---|---|
| `/ght` | Open the window where you left it (same flow and tab) |
| `/ght tracker` | Open the tracker |
| `/ght accounts` | Open the account switcher |
| `/ght theme [name]` | List themes, or switch to one |
| `/ght every <n>` | Set how many growth cycles you wait between harvests |
| `/ght cycle <time>` | Set your growth cycle length, e.g. `/ght cycle 1h 44m 20s` (default ~1h 44m, max stats) |
| `/ght gear` | Print the gear check in chat |
| `/ght meme cat` / `glossy` / `dye` / `phoenix` / `dragon` / `daedalus` / `reload` | Try the meme, or reload your meme files |
| `/ght stage <time>` | Set the time to the next growth stage by hand, e.g. `/ght stage 1h 20m` |
| `/ght tour` | A short walk through what the mod does, with examples (offered once to new players) |
| `/ght whatsnew` | What changed since the version you had before (a chat line offers it after an update) |
| `/ght plots` | All your greenhouses: a coloured map of each (growing, fully grown, needs water, chorus, placed), chorus chance, what's next. Click one to see it from above: every plant as its icon with stage and water, details on hover |
| `/ght mouse` | ROCCAT Kone Aimo settings (DPI, polling, lighting, buttons), Linux |
| `/ght copylayout` | Copy the plot you're on as a SkyShards Designer link (also a button in the `/ght plots` top-down view) |
| `/ght flow next` / `back` | Move the plot you're on to the next / previous step of the tracked flow (same as ▶ ◀ in the hologram panel) |
| `/ght flow show` / `detect` | Show this plot's step layout / work out the step again from what's planted |
| `/ght settings` | Settings: turn things off, theme, HUDs, tracker, rankings, accounts, files |
| `/ght hud` | Drag the tracker HUD and the hologram panel where you want them (arrow keys nudge, Shift ×10, R resets) |
| `/ght hud on` / `off` / `<x> <y>` | Turn the HUD on or off, or place it exactly |
| `/ght reset confirm` | Delete your harvest history |

### Ground blocks

Skyblocker's paste preview shows the crops but not what they're planted on. While a layout is pasted, Greenhouse Tool colours every ground block under it that isn't right yet: farmland (orange), soul sand (blue), sand (yellow), end stone (cyan), mycelium (purple), netherrack (red). The hologram panel lists how many of each are still to place. Mutation spots get their ground when the layout was pasted from Greenhouse Tool; planted crops always do.

### What harvests are worth

The tracker values everything you harvest, enchanted and compacted items included, at NPC prices from Hypixel's item list, or at Bazaar prices. Switch with the button above the item list or in Settings (NPC, Bazaar instant-sell, Bazaar sell offer, best of both). Only crop items count from your inventory, and nothing is counted while a menu is open.

### SkyBlock textures without reloading

Hypixel loads its SkyBlock texture pack when you join SkyBlock and unloads it when you leave or get kicked, which means a resource reload every time. With *Keep SkyBlock textures loaded* (on by default, Settings → Server textures) the pack is loaded once per game start and stays: requests to unload it are ignored, and when Hypixel sends the same pack again the mod answers what Minecraft would after loading it (accepted, downloaded, loaded) without reloading. It only does that for a pack that really did load before.

### Gear check

In the Garden a small box checks your farming setup: **Rose Dragon** pet, **Helianthus** armor (4/4), **Rooted** equipment (3 of necklace/belt/gloves) and **Zorro's Cape**. While you hold a hoe and look at a mutation, it also says whether that's the best hoe for it and whether the needed Turbo enchants are on it (e.g. Coalroot: Gauss Carrot Hoe with Turbo-Potato and Turbo-Warts). Green is right, red is wrong, grey is not known yet. When you enter the Garden, anything wrong is also listed in chat.

The pet and equipment come from Skyblocker, which only knows them after you've opened `/pets` and `/equipment` once. `/ght gear` prints the check in chat. The rules live in `gear.json`: Settings → Gear check → Edit rules puts a copy in the config folder that you can change (Reload applies it).

### Hologram panel

After **Show on plot** (or for the flow you're tracking), a small panel on screen shows which layout is on the plot and has buttons to rotate, mirror, go to the previous/next layout of the flow, and show/hide it. While playing, the mouse belongs to the game: **open chat (T) and click the buttons**. Switching layouts keeps your rotation and mirroring.

You can also bind keys for all of these under *Greenhouse Tool* in Controls (unbound by default).

### Plant timers

A small "37/120" over every growing mutation in the greenhouse you're on; placed and fully grown mutations get none. The stage is read from how the plant looks: blocks and armor stands are compared with MagicAddons' stage table, then narrowed with stages read in game: Greenhouse Companion's table of what each cell looks like at which stage (read with Crop Diagnostics), Magic Jellybean's shape (one sugar cane block per 12 stages, the melon stem and head give the rest) and All-in Aloe's own "Stage N" (see Credits). So you don't need to check plants one by one. Where a look fits several stages it shows a range ("~30–40/120") until you look at the plant once with the Plant Diagnostics Tool; that reading is then counted on with the growth-stage ticks. The plot is read when you arrive on it, right after you break, place or use something there, a few seconds after each growth-stage tick, and otherwise once a minute. `/ght plants dump` writes what it recognised to `config/greenhouse-tool/plants-dump.txt`. Settings → Plant timers.

### Water

For every growing plant that needs water: its water level over it ("Water 45%", plus "needs water in 3h" when it would go below 0 % before it's grown: from there growth can skip stages, and at −100 % it stops) and a coloured box on its soil: black at −100 %, red getting lighter towards yellow at 0 %, then green, dark green at 100 %. The level comes from the Plant Diagnostics Tool ("Water: 45/100"), the bars Hypixel shows for a few seconds after you use a watering can, or 0 % for a plant that just appeared, and is counted down tick by tick: 20 per tick, 26 beside Water Drain (Immunity blocks the drain), plus a little for each growing Soggybud beside it. Water Retain is left out on purpose: measured in game the loss stayed at 20 beside it, and the wiki lists a bug where water modifiers don't apply while the Garden is unloaded, so counting it would warn too late; fully grown and placed plants don't drink. See [docs/MECHANICS.md](docs/MECHANICS.md) for all the Greenhouse rules the mod uses. Settings → Plant timers.

### Magic Jellybean at 108/120

When a growing Magic Jellybean reaches 108/120 (the time to switch to the Jellybean + Chorus layout): a title with a sound, a chat line with its row and column, its label turns pink, and the tracker HUD counts down "Jellybean 108" before that. The stage it goes by is the lowest it can be at, so it's never early. Settings → Plant timers.

### Chorus collision

Each tick every growing Chorus Fruit jumps to a random free tile; when there are more of them than free tiles, the rest land on random occupied tiles and destroy what's there. The tracker HUD shows the exact chance of losing a plant at the next tick, and the chorus to take ("harvest 1", "break 2" over them) until the chance is at or under the loss you accept (0.2 % by default): ripe ones are harvested first, then the youngest broken. Settings → Chorus & protection.

### Break protection

Holds back your own click (nothing is sent) when you'd break: a young chorus that isn't in the break order, or a mutation while the pest debuff is active (both on by default); a mutation that isn't harvestable yet, or any mutation while your Farming Fortune is under a threshold (both off). Settings → Chorus & protection.

### Coming up

A small list of what's next over all your greenhouses, soonest first: when plants may decay, when growing mutations are fully grown, and when one needs water before it's grown (a plant that's grown before it would run dry isn't listed). Things of the same kind at about the same time are one line, whatever the crop or plot ("2× Magic Jellybean, 1× Lonelily needs water · Plots 4, 12"). Fully grown counts as placed, so a grown Magic Jellybean doesn't set off the 108 alert either. Harvest and Jellybean 108 stay in the tracker HUD. Snoozling asleep, Thunderling charged, Glasscorn, Aloe and Fleshtrap meat can be added under Settings → HUDs → "Plant specials too". By default it sits just left of the scoreboard; `/ght hud` moves it, R puts it back. When something on the list comes due you get one chat line and a sound.

Decay comes from the Diagnostics Tool's "Decay Info", and Fleshtrap's food from its bar, so a plant shows those after you've looked at it once. A crop only decays when it has no "Mutates Remaining" left *and* its decay timer has run out: while it still has mutations to go there's no decay warning, and the top-down view says how many are left. The mod counts them down itself: when a new mutation spawns on its own, the neighbours its recipe used have helped once more. All mutations of one kind on a plot share one count and one decay timer, and a timer that runs out too early is pushed back 24 h (rules and recipes from SkyShards' simulator and data, MIT). Spawns are only counted once the plot has fully loaded (20 s after you arrive), so a plant that just loads late isn't mistaken for one. Crops that never decay (Magic Jellybean and others) never get one. Greenhouses you aren't on are counted forward from when you last saw them; `/ght plots` says how long ago that was.

When you join SkyBlock you get one short chat message per greenhouse with something to do: how many plants are fully grown, how many need water (now, or within 6 hours), and how many may decay within a day. It's counted forward from your last visit; click it for `/ght plots`. Nothing is sent if everything's fine. Settings → HUDs → "Summary when you join".

### Switching to a new layout, step by step

With a layout pasted through Skyblocker, the hologram panel lists what's left: what to take out, which ground blocks to fix (the existing "Place:" line), what to plant. A small white "next" sits over the one cell to do next. It reads the same grids as Skyblocker's red frames and crop previews, so the two always agree, and it draws no boxes of its own on top of them. A 2×2 or 3×3 crop counts once, not once per cell.

### Copying a plot as a layout

`/ght copylayout` on a plot, or "Copy as layout" in its top-down view (`/ght plots` → click it), copies the greenhouse as a SkyShards Designer link: base crops and grown or placed mutations become what you plant, mutations that are still growing become target spots. Paste it with Skyblocker, or click the chat line to open it in the Designer and tweak it.

### Following a flow on your plots

With a flow tracked, the hologram panel shows where the plot you're on is in it: which step (worked out from what's planted: each step's layout is compared with the plot, turned and mirrored too), how well the plot fits that step ("Fits 82 %: plant 2 Carrot · take out 1"), and each of the step's exits with progress ("2/4 harvested", "1/3 cycles"). When an exit is met the plot moves to the next step, a chat line says so, and if the flow's layout is on the plot the next step's layout replaces it. Spawns and harvests are counted between readings of the plot, only once it's fully loaded. What the mod can't see (sacks, collected totals, scripts) is marked "?": check it yourself and press ▶. ◀ ▶ (or `/ght flow back` / `next`) move the plot to another step by hand; showing a step from the window does the same. The step is remembered per greenhouse and per profile. Settings → HUDs → "Follow the flow".

### Etherwarp zoom

Sneak with an Aspect of the End/Void that has the Etherwarp Merger (or hold the Etherwarp Conduit and sneak) and the view zooms in smoothly; let go and it zooms back out. It only zooms when the block you aim at is at least 24 blocks away (adjustable). Settings → Etherwarp zoom: on/off, minimum distance, how far (5–80 %, default 60 %), how smooth (instant to 1 s, default 0.10 s) and how fast the mouse turns while zoomed (default 50 %, for precise aim). Only the field of view on your screen changes; the hand stays as it is. While another mod's zoom key is held (Zoomify, Ok Zoomer, Logical Zoom…), it stays out of the way.

### Meme: gemstone cat & drop montage

Break a gemstone and a cat mines it in the top-right corner for 3 seconds (the next gemstone swaps in and restarts the timer; it can zoom into the camera at the end, off by default). A Glossy Gemstone, any SkyBlock dye, a Phoenix or Ender Dragon pet or a Daedalus Stick you drop sets off 10 seconds of MLG chaos, then an optional ending clip. While it plays, all other HUDs (hotbar, chat, scoreboard, other mods) are hidden. Settings → Memes: on/off, each kind of drop on/off, hide HUDs on/off, speed, ending on/off and its own speed, sounds. Try it with `/ght meme cat`, `/ght meme glossy` and `/ght meme dye`.

Your own animations go in `config/greenhouse-tool/meme/`, each a PNG strip (frames side by side) with a `.json` (`{"frames":120,"fps":12,"width":56,"height":96,"sound":"greenhouse_tool:meme.x"}`): `cat.png` (the cat), `overlay/*.png` (full-screen overlays during the chaos: `"loop":true` ones run the whole time, the others take turns in name order), `chaos/*.png` (small clips flying around the edges) and `ending.png` (after the chaos; `"fullscreen":true` fills the screen). Sounds come from a resource pack with `assets/greenhouse_tool/sounds.json`. `/ght meme reload` picks up changes. None of these files are part of the mod.

### Mouse: ROCCAT Kone Aimo (Linux)

`/ght mouse` (or Settings → General → Mouse) changes the **ROCCAT Kone Aimo Remastered / 16K** (USB `1e7d:2e2c`) like ROCCAT Swarm does, but in game: the 5 on-mouse profiles and which one is in use, 5 DPI stages and the start stage, polling rate, lighting (effect, speed, brightness, colours for wheel, sides and underglow) and all 12 buttons plus their Easy-Shift layer (clicks, scrolling, DPI and profile switching, media keys, one keyboard key with Ctrl/Shift/Alt). Everything is saved on the mouse, so it keeps working in every app without the mod.

- **Setup, once:** Linux only lets programs open the mouse with a udev rule. The screen shows the command and copies it for you; run it in a terminal (it asks for your password: that's `sudo`), then replug the mouse:

  ```
  echo 'KERNEL=="hidraw*", SUBSYSTEM=="hidraw", ATTRS{idVendor}=="1e7d", ATTRS{idProduct}=="2e2c", TAG+="uaccess"' | sudo tee /etc/udev/rules.d/70-roccat-kone-aimo.rules && sudo udevadm control --reload && sudo udevadm trigger
  ```

- **Safety:** before the first write ever, all 5 profiles are backed up to `config/greenhouse-tool/mouse-backups/` ("Back up now" makes more, "Restore last backup" writes the newest back). Only the settings and button reports are written, never firmware; each write is read back and compared. The scroll wheel's slots can't be disabled, and saving a profile without any left click asks twice.
- No macros: one action per button, so nothing plays itself (fine under Hypixel's rules).
- Java's native access: the first time the mod opens the mouse, Java may print a one-line "restricted method" warning in the log. That's expected.

## Staying within Hypixel's rules

Greenhouse Tool only reads and displays: it never clicks, harvests, moves, or opens menus for you. What it sends to Hypixel:

- **Nothing extra while you play.** Rotating, switching or hiding the hologram runs Skyblocker's commands locally (client commands never reach the server); if Skyblocker's command isn't registered, the mod sends nothing.
- **Resource pack replies:** with *Keep SkyBlock textures loaded*, the same three replies Minecraft itself sends once per pack.
- Prices come from Hypixel's public API (item list once a day, Bazaar at most every 10 minutes, and only when you value harvests at Bazaar prices). Rankings and guides come from api.skyshards.com. Both are cached.

## Performance

Everything that looks at the world or your inventory runs a few times a second on the game tick, not every frame: the HUDs reuse their text for a quarter of a second, the ground preview works out its boxes every 5 ticks, the growth-timer scan only runs in the Garden, and the meme clips are loaded in the background only while memes are on (about 10 MB with the full meme pack, nothing without it). Downloads (SkyShards flows, Hypixel prices) run off the game thread and the caches have a size limit.

## Building and testing

```sh
./gradlew build                          # both versions, with unit tests
./gradlew :26.2:build                    # one version
./gradlew :26.2:runClientGameTest        # start the game, open every screen in every theme, save screenshots
```

Jars end up in `versions/<mc>/build/libs/`. GitHub Actions builds both on every push (download them from the run's *Artifacts*), runs the in-game test and pushes its screenshots to the `screenshots-<mc>` branches. Pushing a tag like `v1.1.0` publishes a release with both jars.

What the tests check:

- **Unit tests** (`src/test`): layout codes decode to the same counts the site shows; coins/day match greenhouse.skyshards.com's Ironman numbers exactly; guide steps and exits; sack-message parsing; tracker maths; every theme loads and its text passes WCAG contrast on its own panels.
- **In-game test** (`src/gametest`): the real client starts with Skyblocker, loads the live rankings, and opens the rankings, guide, tracker, accounts screen and HUD in every theme.
- **Mixin check** (CI): every Minecraft field the account switcher touches exists in that version's game jar.

## Supporting a new Minecraft version

Shared code lives in `src/`. Everything that depends on the Minecraft version is in `versions/<mc>/`:

- `gradle.properties`: Minecraft, Fabric and Skyblocker versions
- `compat/Gfx.java` (drawing), `compat/BaseScreen.java` (screen hooks and input), `compat/Platform.java` (screens, clipboard, keybinds, HUD, sounds), `compat/Sessions.java` + `mixin/MinecraftAccessor.java` (account switching)

To add a version: copy the newest `versions/<mc>` folder, update its `gradle.properties`, add it to the CI matrix, then fix whatever those files no longer compile against. The rest of the mod doesn't change.

## Credits

- Layout rankings, guides, game data and NPC price table: [SkyShards Greenhouse](https://github.com/Campionnn/SkyShards-Greenhouse) by Campion, MIT License, Copyright (c) 2026 Campion. This mod only reads the public API the site itself uses.
- Plot preview and crop textures: [Skyblocker](https://github.com/SkyblockerMod/Skyblocker).
- Growth timer approach: inspired by SkyHanni's greenhouse growth cycle display.
- Accurate growth-stage timer (following server ticks while in the Garden, learning the cycle length, Time Warp): approach from MagicAddons' greenhouse tick timing.
- Water measurements (flat 20 per stage, Retain not applying, Immunity cancelling Drain): [Greenhouse Companion](https://github.com/Skyblosk/greenhouse-companion) (GPL-3.0), measured with Crop Diagnostics.
- Stages read in game: [Greenhouse Companion](https://github.com/Skyblosk/greenhouse-companion)'s calibration table (GPL-3.0, Skyblosk; condensed to `looks.json`), its look keys, the Magic Jellybean shape reader and the All-in Aloe "Stage N" hologram.
- ROCCAT Kone Aimo protocol: [roccat-kone-aimo-linux](https://github.com/phiph-s/roccat-kone-aimo-linux) (GPL-3.0, phiph-s), which credits libratbag PR #1883 and OpenRGB.
- Harvest families (which items a crop can give): [GreenEssentials](https://github.com/DefinetlyNotRay/GreenEssentials) (LGPL-2.1, DefinetlyNotRay).
- Plot loading check: idea from [SkyGarden](https://github.com/Rippanda12/skygarden).
- Chorus collision, Soggybud drain and break protection: rules from MagicAddons (effects, Soggybud drain, chorus teleport, pest debuff). 
- Mutation recipes, minimum mutations and the decay rules (credit, 24 h push-back): [SkyShards Greenhouse](https://github.com/Campionnn/SkyShards-Greenhouse) data and simulator, MIT License, (c) 2026 Campion.
- Growth stages from the look of a plant: the crop stage table of [MagicAddons](https://github.com/MagicHappened/MagicAddons) by MagicHappened, GPL-3.0. `tools/stage-export` exports it to `stages.json` (see `.github/workflows/stage-data.yml`); Greenhouse Tool matches the plants in your greenhouse against it.

## License

GPL-3.0 (see `LICENSE`), since 1.8.0. Versions before 1.8.0 were released under the MIT License.
