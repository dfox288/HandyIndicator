# Handy Indicator

A Fabric mod that shows a subtle visual indicator on container blocks when they contain items. Targets Minecraft 26.4.

Stop right-clicking every hopper to check if it's running. A colored crown sits on top of every loaded container in your item sorter — hoppers, droppers, furnaces, barrels, crafters. No comparators needed.

[![Modrinth](https://img.shields.io/badge/Modrinth-handy--indicator-green)](https://modrinth.com/project/handy-indicator)

## Features

- **Visual overlay indicators** — A colored border appears on containers that have items inside.
- **Wide block support** — Chests, trapped chests, copper chests (all variants), hoppers, dispensers, droppers, barrels, crafters, furnaces, blast furnaces, smokers, decorated pots, and shulker boxes.
- **Full containers in red** — A container with no room left gets a red crown, so you can spot where a sorter or farm is backing up. It stays red while a backed-up line keeps moving.
- **Double chest awareness** — Double chests show a single unified indicator spanning both halves.
- **Furnace detail** — Furnaces show separate indicators for input and fuel slots with distinct colors.
- **Resource pack compatible** — Overlays are injected programmatically, so any resource pack's block models work seamlessly.
- **Per-block toggles** — Enable or disable indicators for each block type individually.
- **Custom colors** — Choose your own indicator, fuel and full colors via the config screen.
- **Configurable** — All settings accessible via YACL config screen or JSON file.

## Requirements

- Minecraft Java Edition 26.4
- [Fabric Loader](https://fabricmc.net/use/installer/) 0.20.1+
- [Fabric API](https://modrinth.com/mod/fabric-api) matching your Minecraft version

### Optional (for config screen)

- [ModMenu](https://modrinth.com/mod/modmenu) — adds a Configure button in the mod list
- [YACL](https://modrinth.com/mod/yacl) — powers the in-game config screen

Without these, all features work with sensible defaults. You can also edit `config/handyindicator.json` manually.

## Installation

### Single Player

1. Install Fabric Loader for Minecraft 26.4
2. Download Fabric API and place it in your `mods/` folder
3. Download Handy Indicator and place it in your `mods/` folder
4. Launch the game!

### Server

The mod is required on **both the server and all connecting clients**, in the same version line (2.6.0 servers and clients only join each other).

**Server setup:**
1. Install Fabric Loader on your server
2. Place Fabric API and Handy Indicator in the server's `mods/` folder
3. Start the server

**Client setup:**
1. Each player needs Fabric Loader, Fabric API, and Handy Indicator installed
2. Players without the mod will not see container indicators

## Building from Source

```bash
git clone https://github.com/dfox288/HandyIndicator.git
cd HandyIndicator

./gradlew build
# The compiled JAR will be in build/libs/
```

## Development

```bash
# Generate Minecraft sources for reference
./gradlew genSources

# Run Minecraft with the mod loaded
./gradlew runClient
```

## Part of the Handy series

Small Fabric mods that smooth over vanilla friction points:

- [Handy Shulker](https://modrinth.com/mod/handy-shulker) — bundle-like interactions for shulker boxes
- [Handy Bookshelf](https://modrinth.com/mod/handy-bookshelf) — enchantment glint and name tags for chiseled bookshelves
- [Handy Trader](https://modrinth.com/mod/handy-trader) — bookmark your favorite villager trades

## License

MIT License — see [LICENSE](LICENSE) for details.
