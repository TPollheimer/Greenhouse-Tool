# Modrinth project page

Paste these into the project settings when creating the project on Modrinth.

**Name:** Greenhouse Tool

**Summary** (one line, no formatting):
Greenhouse flows, guides and a profit tracker for Hypixel SkyBlock's Garden, plus gear check, etherwarp zoom and a gemstone meme.

**Categories:** Utility, Game Mechanics · **Environment:** Client · **Loader:** Fabric · **License:** GPL-3.0

**Links:** Source and issues: https://github.com/TPollheimer/Greenhouse-Tool

**Description:**

Greenhouse Tool is a client-side Fabric mod for Hypixel SkyBlock's Garden greenhouses. It needs Fabric API and Skyblocker.

What it does:

- Browse the community greenhouse flows from SkyShards, sorted by profit, and read each flow's step-by-step guide in game (open with J or /ght).
- Show a flow's layout on your plot through Skyblocker's greenhouse paste, rotate or mirror it from a small on-screen panel, and see which ground blocks (soul sand, end stone, …) are still wrong.
- Track your harvests: next growth stage, next harvest, coins per harvest and per day, valued at NPC or Bazaar prices.
- Gear check in the Garden: pet, armor, equipment and the right hoe with the right Turbo enchant for the mutation you look at.
- Etherwarp zoom: sneak with an etherwarp item and the view zooms in smoothly. Amount and speed are adjustable.
- Keep the SkyBlock resource pack loaded between joins instead of reloading it every time.
- Switch Minecraft accounts without restarting (Microsoft sign-in or import from Prism Launcher).
- An optional meme: a cat mines every gemstone you break, and a Glossy Gemstone or dye drop sets off an MLG montage. You can add your own clips and sounds; the mod ships only its own pixel art.
- Three looks to choose from: Glass, Ledger and Night Lab.

The mod only reads and displays. It never clicks, moves, harvests or opens menus for you and sends no extra packets to Hypixel.

Network connections (all off the game thread, all cached):

- api.skyshards.com for greenhouse rankings and guides.
- api.hypixel.net public endpoints (no API key) for item prices: the item list once a day, the Bazaar at most every 10 minutes and only in Bazaar price mode.
- Microsoft and Minecraft sign-in servers, only when you add an account in the account switcher. Accounts are stored encrypted in your config folder; never share that folder.
