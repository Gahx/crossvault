# Cross-World Vault (Fabric mod)

**Skip the grind you've already done, and get new stuff without leaving the
world you've built.**

A Fabric mod for Minecraft 26.4.1, 26.3 and 1.21.1 that gives you one
54-slot vault shared by all your singleplayer worlds.

- **Hunting for the right world?** Generate a few, keep the best things you
  find in each, and settle in the one you like.
- **Starting over?** Put your good gear in the vault and take it out in the
  new world, instead of climbing from wood to diamond again.
- **Attached to an old world?** New biomes and structures usually only
  appear in unexplored areas, which can be a very long way from your base.
  Find them in a fresh world and send the goods home.

There are two ways in:

| | Vault Key | Vault Terminal |
|---|---|---|
| Opens | One row (9 slots), from anywhere | The whole vault (54 slots), where it's placed |
| Automation | None | Hoppers in; hoppers and redstone out |
| Recipe | 2 copper ingots, 2 iron ingots | 1 ender chest, 1 hopper, 2 diamonds |

Carry a key while you explore and fill its row. Back home, the terminal
empties that row into your real storage, by hand or with redstone, and the
key is ready for the next trip.

### Keys and rows

- A new key opens row 1, the top row of the vault.
- **Sneak + right-click your terminal while holding a key** to switch the key
  to the next row. After row 6 it goes back to row 1. This only works at a
  terminal, so set your keys up before you travel.
- Carry several keys on different rows for more space. Two keys on the same
  row open the same nine slots.
- To use another row in a new world, send the key itself through row 1.
- Hoppers fill the vault from the bottom row up, so farms use the top rows
  last. A powered terminal empties it from the top row down.

## How the cross-world part works

Normally, anything a mod stores lives inside `saves/<world name>/` and is
gone the moment you load a different world. This mod instead writes vault
data to:

```
<your .minecraft (or server root)>/crossvault_data/<player-uuid>.dat
```

That folder sits next to `saves/`, not inside it, so it isn't tied to any
particular world. Every world you load from that same game instance reads
and writes the same file for a given player, which gives you real
cross-world storage instead of just cross-dimension storage.

### Creative and cheat worlds are excluded

The vault stays closed in creative worlds and in worlds with cheats: nothing
goes in or comes out, by key, terminal or hopper. Your items aren't touched;
they're waiting in your other worlds.

In singleplayer this is permanent for that world, even if cheats are turned
off again. That includes opening it to LAN with cheats on. The mod leaves a
file called `crossvault_cheats_used.txt` in the world's save folder to
remember it. If a world was marked by mistake, turn cheats off, close it and
delete that file.

On a dedicated server, ops don't count as cheats. The vault is closed if the
server's default mode is creative, and to any player while in creative.

### Which world did this come from?

Hover over an item in the vault to see the world it was put in from, such as
"From: My Old World". A stack mixed from several worlds lists up to the last
three. The label is only shown on screen: the real item is unchanged and
stacks normally once you take it out. Items stored before 2.2.0 have no label.

### How your items are kept safe

- The key, the terminals and any open vault screen all share one live
  inventory, so hoppers can't duplicate or erase items while you have it open.
- Items the game can't read (usually because their mod was removed) stay in
  the file and reappear when they can be read again, in any free slot.
- A damaged vault file locks the vault instead of being treated as empty.
  So does a vault last saved by a newer Minecraft version, because Minecraft
  can't convert items backwards. If you share one `.minecraft` between
  versions, saving the vault in 26.4.1 locks it in 26.3 and 1.21.1.
- Before the first change in each session, the vault is copied to
  `<player-uuid>.dat_old`. To restore it, close the game and rename it to
  `<player-uuid>.dat`.

The vault saves right away, but worlds save every so often. If the game
crashes, or you restore a world backup, items you moved just before can end
up in both places or neither.

**Scope of "cross-world":**
- ✅ Singleplayer: works across every singleplayer world in that `.minecraft` install.
- ✅ A single dedicated server: works across every world/save that one server process hosts.
- ❌ Two separate, unrelated servers (e.g. your friend's server and your own): won't share a vault automatically, since they're different machines/installs with their own `crossvault_data` folder. Doing that would require a shared database or web service instead of local files.

## Supported versions

| Minecraft | Fabric API        | Java | Jar                           |
|-----------|-------------------|------|-------------------------------|
| 26.4.1    | 0.170.1+26.4.1    | 25   | `crossvault-2.3.0+26.4.1.jar` |
| 26.3      | 0.170.0+26.3      | 25   | `crossvault-2.3.0+26.3.jar`   |
| 1.21.1    | 0.116.19+1.21.1   | 21   | `crossvault-2.3.0+1.21.1.jar` |

All three need Fabric Loader 0.20.1 or newer and behave the same. One
visual difference: 1.21.1 can't make single parts of a model glow, so the
terminal's seam and core are only lit by the block's own light there instead
of glowing at full brightness.

## Project layout

```
crossvault-mod/
  settings.gradle, build.gradle, gradle.properties   - root: shared versions (Loom, Loader, mod version)
  gradle/common.gradle      - build settings every version shares
  common/                   - resources identical for every version:
    assets/crossvault/...   -   art, sounds, lang, models, item definitions
    data/...                -   recipe-unlock advancement, pickaxe/diamond tool tags
    fabric.mod.json         -   filled in per version at build time
  versions/
    26.4.1/                 - Minecraft 26.4.1
      gradle.properties     -   Minecraft / Fabric API / Java versions
      src/main/java/        -   the mod's code for 26.x
      src/main/resources/   -   26.x recipe and loot table formats
      src/compat/java/      -   the few classes that differ from 26.3
      src/gametest/         -   headless in-game tests (not in the mod jar)
    26.3/                   - Minecraft 26.3: builds the 26.4.1 code, with its own src/compat
    1.21.1/                 - Minecraft 1.21.1: its own code, data files and tests
```

The code files (the same set in every version):

```
CrossVaultMod.java      - mod entrypoint
ModItems.java           - Vault Key + creative tab registration
ModBlocks.java          - Vault Terminal block, block entity, item
ModSounds.java          - the terminal's sound events
VaultKeyItem.java       - the key; opens one row of the vault
VaultInventory.java     - a player's vault; autosaves on change
VaultStorage.java       - loads, shares and saves the vaults
VaultMenu.java          - the vault screen; adds the world labels
CheatGuard.java         - closes vaults in creative and cheat worlds
VaultView.java          - the part of the shared vault a screen shows (all, or a row)
VaultTerminalBlock.java / VaultTerminalBlockEntity.java / VaultTerminalItem.java
TerminalState.java      - the terminal's empty/packed/opening/open looks
```

All versions use Mojang's own class and method names (`Level`,
`BlockEntity`, `Container`, ...). 26.x is unobfuscated, so that's simply
what the game calls them; for 1.21.1 Loom remaps them at build time.

**Why 1.21.1 has its own copy of the code:** most of the APIs the 26.x code
uses didn't exist yet in 1.21.1 (block entity saving via
`ValueInput`/`ValueOutput`, `Identifier`, registry ids set on item and block
properties, `Item.use` returning `InteractionResult`, ...). The logic is the
same; when changing behaviour, make the change in both
`versions/26.4.1/src` and `versions/1.21.1/src`.

## Building

You'll need:
- JDK 25 or newer available on your PATH (or set `JAVA_HOME`). It builds
  the 1.21.1 version too, targeting Java 21.
- Internet access (the first build downloads Minecraft, Fabric Loader, and Fabric API for each version)

A Gradle wrapper is included, so **don't use your system's `gradle` command** —
use the bundled one instead. Fabric Loom needs a modern Gradle (9.x); if
your system Gradle is older, it will fail before it even gets to
downloading anything.

```bash
cd crossvault-mod
./gradlew build              # all versions (macOS/Linux)
./gradlew :1.21.1:build      # just one version
gradlew.bat build            # Windows
```

The first run downloads Gradle 9.9.4 itself (via the wrapper) plus all the
mod toolchain dependencies, so it can take a few minutes. The finished jars
for every version are collected in `build/libs/`.

If `./gradlew` isn't executable on Linux/macOS, run `chmod +x gradlew` once.

### Tests

`build` also runs each version's game tests on a headless server. To run
them on their own:

```bash
./gradlew runGameTest            # all versions
./gradlew :26.3:runGameTest      # one version
```

They check that:
- hopper deposits reach the vault
- redstone gates extraction
- sneak + right-click with an item sets the filter
- the terminal's open/close animation runs
- the terminal is a pickaxe block that drops with a diamond pickaxe or better
- a vault file in the old 1.20.1 format loads with its items intact
- hoppers can't duplicate or erase items while the vault is open
- only the owner can use a claimed terminal
- unreadable items are kept, and damaged or newer files are never overwritten
- both recipes load
- creative and cheat worlds are excluded
- deposits remember which world they came from
- a key opens only its own row, and a terminal changes which one

## Installing / testing

1. Install [Fabric Loader](https://fabricmc.net/use/) for your Minecraft version (see the table above).
2. Download [Fabric API](https://modrinth.com/mod/fabric-api) for the same version and drop it in `mods/`.
3. Drop the matching `crossvault-2.3.0+<version>.jar` into `mods/` (remove any older crossvault jar).
4. Start a survival world with cheats off, craft a **Vault Key** (2 copper
   ingots, 2 iron ingots) and right-click to open it. Creative worlds and
   worlds with cheats are excluded, so you can't test it there.
5. Put some items in, quit to title, load (or create) a *different* survival world,
   right-click the vault key again — same items should be there.

## Getting the Vault Key in Survival

The Vault Key has a real crafting recipe with **no unlock gate** — it's
craftable in any world, right from the moment you spawn, no advancement or
special pickup required.

- **How the "no gate" works technically:** Minecraft recipes are locked by
  default until something unlocks them (this is a vanilla engine
  requirement — an unrecognized recipe won't even show a result in the
  crafting grid, regardless of what ingredients you place). Rather than
  gating this behind finding a rare item, the recipe is unlocked via a
  small advancement that fires on the very first server tick after you
  join any world (`data/crossvault/advancement/recipes/vault_key.json`,
  trigger `minecraft:tick`). Practically: the recipe is just always
  available, in every world, immediately.
  - Heads up: since advancements (and therefore recipe knowledge) are
    stored per-world, you'll see a one-time "Recipe Unlocked!" toast the
    first tick of *each* new world you create — after that it's silent and
    just works. This doesn't affect the vault itself, which is genuinely
    global across worlds regardless.

- **Recipe:** shapeless, just toss these four items into any crafting grid
  in any arrangement:

  - 2x Copper Ingot
  - 2x Iron Ingot

  It fits the 2x2 grid in your inventory, so you don't even need a crafting
  table. It's cheap on purpose: the vault is most useful early in a new world.

Files: `data/crossvault/recipe/vault_key.json` and
`data/crossvault/advancement/recipes/vault_key.json`.

## The Vault Terminal block

A second way into the vault, built for automation: the **Vault Terminal**.
Place one in a farm world hooked up to hoppers under your farms, and place
another in your survival world hooked up to a redstone-controlled hopper.
The farm fills the vault while you're playing in that world (in singleplayer
only one world runs at a time), and the survival world
can draw from it on demand. It works on the same per-player vault as the
Vault Key, but opens all of it.

**Behavior:**
- **Insertion always works, no redstone needed.** Any hopper (or dropper,
  or anything else that pushes items into an inventory) feeding into the
  block on any side deposits those items into the owner's vault, spreading
  across all 54 slots as needed, from the bottom row up. This is the "farm
  supplies the vault" half.
- **Extraction requires a live redstone signal.** A hopper trying to pull
  items *out* of the block only succeeds while the block is powered. While
  powered, it keeps refilling its single output slot from the vault (one
  stack at a time) so a hopper underneath can keep draining it; unpowered,
  the output side is completely locked. This is the "you control the tap"
  half — wire it to a lever for manual pulls, or a clock for a steady
  trickle.
- **Right-click the block directly** (not sneaking) to open the whole vault.
- If the block is broken, whatever's sitting in its single output slot
  drops on the ground rather than vanishing.

**Extraction filtering:** by default a terminal pulls whatever stack sits
in the lowest-numbered occupied vault slot. You can instead pin it to a
single item type:
- **Sneak + right-click holding an item** → that item becomes the
  extraction filter. The held item is only read, never consumed, so you can
  set a filter with a stack you're carrying and keep it. (A Vault Key is the
  exception: it switches rows instead.)
- **Sneak + right-click with an empty hand** → clears the filter (back to
  "pull anything"). If there's no filter set, this re-claims ownership
  instead.

Filters only affect extraction. Deposits are never filtered — anything
pushed into a terminal always goes into the vault regardless. That means
you can run one terminal as a general-purpose intake and several filtered
terminals as dedicated outputs (one for cobblestone, one for iron, etc.),
each feeding its own line.

**Ownership control:** the block needs to know *whose* vault it talks to.
- Placing the block automatically claims it for whoever placed it.
- Interacting with an unclaimed terminal claims it for you.
- Only the owner (or a server op, permission level 2+) can open or manage
  it; other players get an "already claimed" message.
- That covers the screen, not redstone: on a server, anyone who can build
  next to your terminal can power it and pull items out with a hopper. Keep
  it somewhere protected.

**Redstone conduction:** the terminal is deliberately marked non-solid, so
it does **not** pass redstone power to its neighbours. This matters a lot
for automation: without it, a lever attached to the terminal would strongly
power the block, which would then re-emit that power into an adjacent
hopper — and powered hoppers are disabled in vanilla. That single quirk
would break most item filters and sorting systems built around the block.
Being non-conductive means you can wire a lever, comparator clock, or
observer straight into the terminal without worrying about what's next to
it.

**Look and sounds:**
- The terminal faces whoever placed it. Closed, it shows a
  dark seam when the vault is empty and a glowing seam when it holds items.
- Opening the vault from the block plays a 7-frame opening animation up to
  the open terminal with its core showing, then closes again when the last
  viewer shuts the GUI. (Opening the vault with the Key doesn't animate any
  block.)
- Sounds: *unlock* when the GUI opens or redstone power switches on,
  *open* as the lid parts, *close* when the GUI closes, *send* when a hopper
  deposits (at most every 2 seconds), *locked* when someone who doesn't own
  it tries to manage it, and an occasional *hum* while it has items.
- The Vault Key has an animated sprite.

**Recipe:** shapeless, and it fits the 2x2 inventory grid:

- 1x Ender Chest
- 1x Hopper
- 2x Diamond

Like the key, it's unlocked automatically.

Files: `VaultTerminalBlock.java`, `VaultTerminalBlockEntity.java`,
`data/crossvault/recipe/vault_terminal.json`,
`data/crossvault/loot_table/blocks/vault_terminal.json`, plus its
blockstate/models/textures under `assets/crossvault/`.

**A bug that got fixed along the way, worth knowing about:** the block only
used to drain its single buffer slot into the vault from inside its own
`setItem()` method. Vanilla hoppers, though, don't always call
`setItem()` — if the destination slot already has a matching item sitting
in it, a hopper merges directly into that stack's count and skips
`setItem()` entirely. That meant once the buffer held anything for even a
moment, further deliveries could silently pile straight into the buffer
itself (capping at 64, never reaching the actual vault) instead of being
routed into the vault. The fix: the block now actively
drains its buffer into the vault on **every server tick**, regardless of
how the buffer got populated, so nothing can get stuck there anymore, and
items correctly spread across all 54 vault slots as they fill up.

A couple of things worth knowing if you push this hard:
- Every deposit writes the vault file to disk, so a very busy multi-hopper
  farm does frequent small writes. Fine for normal use.
- Extraction pulls whole stacks from the lowest-numbered matching vault
  slot. With a filter set, only that item is considered; without one, it
  takes whatever comes first, so the output order isn't something you
  control. Fine for feeding a sorting system; use filtered terminals when
  you need a specific item on a specific line.

**Another one, fixed in 2.0.0:** vanilla never hands a sneak + right-click
to a block while the player is holding something (it uses the item
instead), so "sneak + right-click holding an item to set the filter" could
never actually reach the terminal. The sneak actions are now caught with
Fabric's `UseBlockCallback`, which runs before that check.

**And one more:** the terminal was marked "needs the correct tool" but
wasn't in any tool tag, so no tool counted as correct: in survival it took
minutes to break and then dropped nothing. It's now a pickaxe block that
needs diamond tier or better (like obsidian), via
`common/data/minecraft/tags/block/`.

## Upgrading from 1.0.0 (Minecraft 1.20.1)

- **Vaults carry over.** Vault files now record the game's data version.
  A file without one (written by 1.0.0) is treated as 1.20.1 data and run
  through Minecraft's own data fixer the first time it's read, so items
  keep their enchantments, names and so on. The upgraded copy is written
  back the next time that vault changes.
- **Terminals keep their owner** when an old world is upgraded. They come
  back facing north; break and re-place one to turn it.

## Extending this

Some natural next steps if you want to take it further:
- **Multiple vaults per player** (e.g. keyed by a vault name/tier) — just
  change the filename scheme in `VaultStorage` from `<uuid>.dat` to
  `<uuid>_<vaultName>.dat`.
- **True cross-server storage** — swap `VaultStorage`'s file I/O for calls
  to a small web API or shared SQL database, keyed the same way by player
  UUID.

## License

Copyright (C) 2026 Gahx.

Cross-World Vault is free software: you can redistribute it and/or modify it
under the terms of the GNU General Public License, version 3 (GPL-3.0-only),
as published by the Free Software Foundation. It is distributed in the hope
that it will be useful, but WITHOUT ANY WARRANTY. See [LICENSE](LICENSE) for
the full text; every jar includes a copy as `LICENSE_crossvault`.
