# Cross-World Vault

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

## Download

Get the jar for your Minecraft version from the
[Releases](https://github.com/Gahx/crossvault/releases) page.

| Minecraft | Jar                           | Needs                                   |
|-----------|-------------------------------|-----------------------------------------|
| 26.4.1    | `crossvault-2.3.0+26.4.1.jar` | Fabric Loader 0.20.1+, Fabric API, Java 25 |
| 26.3      | `crossvault-2.3.0+26.3.jar`   | Fabric Loader 0.20.1+, Fabric API, Java 25 |
| 1.21.1    | `crossvault-2.3.0+1.21.1.jar` | Fabric Loader 0.20.1+, Fabric API, Java 21 |

1. Install [Fabric Loader](https://fabricmc.net/use/) for your Minecraft version.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for the same version in your `mods` folder.
3. Put the matching Cross-World Vault jar in `mods` too, and remove any older one.

On a server, install it on the server and on every player's game.

## Two ways in

| | Vault Key | Vault Terminal |
|---|---|---|
| Opens | One row (9 slots), from anywhere | The whole vault (54 slots), where it's placed |
| Automation | None | Hoppers in; hoppers and redstone out |
| Recipe (shapeless) | 2 copper ingots, 2 iron ingots | 1 ender chest, 1 hopper, 2 diamonds |

Carry a key while you explore and fill its row. Back home, the terminal
empties that row into your real storage, by hand or with redstone, and the
key is ready for the next trip.

### Keys and rows

- A new key opens row 1, the top row of the vault.
- **Sneak + right-click your terminal while holding a key** to switch the key
  to the next row. After row 6 it goes back to row 1.
- Carry several keys on different rows for more space.
- Hoppers fill the vault from the bottom row up, so farms use the top rows
  last.

### The Vault Terminal

- **Hoppers can always put items in**, no redstone needed.
- **Taking items out needs a redstone signal.** Power it with a lever for
  manual pulls or a clock for a steady trickle.
- **Sneak + right-click holding an item** to only pull that item out.
  Sneak + right-click with an empty hand to clear it.
- Only the player who placed it can use it. Break it with a diamond pickaxe
  or better.

## Good to know

- **Creative and cheat worlds are excluded.** The vault stays closed in
  creative worlds and in worlds with cheats, so nothing conjured there can
  reach a survival world. Your items are safe and wait for you in your other
  worlds. On a dedicated server, ops don't count as cheats.
- **Where did this come from?** Hover over an item in the vault to see the
  world it was put in from.
- **What counts as "all your worlds":** every singleplayer world in one
  Minecraft install, or every world on one server. Two different servers
  don't share a vault.
- The vault is saved in a `crossvault_data` folder in your game folder, not
  inside a world, so deleting a world doesn't delete it.

## Building from source

You need JDK 25 or newer. The Gradle wrapper downloads everything else.

```bash
./gradlew build              # all versions (Windows: gradlew.bat build)
./gradlew :1.21.1:build      # just one version
```

The jars end up in `build/libs/`, and `build` also runs the mod's game tests.
See [DEVELOPMENT.md](DEVELOPMENT.md) for how the code is laid out and how it
works.

## License

Copyright (C) 2026 Gahx. Licensed under the GNU General Public License,
version 3 (GPL-3.0-only). See [LICENSE](LICENSE).
