# Handy Indicator - Fabric Mod

## Project Overview

A Fabric mod that shows subtle visual indicators on container blocks (chests, hoppers, dispensers, droppers, barrels, crafters, furnaces, decorated pots, copper chests) when they contain items. Fully configurable with per-block toggles and custom indicator colors via YACL.

## Tech Stack

- **Minecraft**: 26.4 (unobfuscated — no mappings needed)
- **Fabric Loader**: 0.20.1
- **Fabric API**: 0.169.4+26.4
- **Fabric Loom**: 1.20.2 (Gradle 9.9.4)
- **Java**: 25
- **YACL**: 3.9.12+26.4-fabric (soft dependency, via Modrinth Maven `maven.modrinth:yacl`)
- **ModMenu**: 22.0.0-rc.1 (soft dependency)

## Build

```bash
cd /Users/dfox/Development/minecraft/HandyIndicator && ./gradlew build
cd /Users/dfox/Development/minecraft/HandyIndicator && ./gradlew runClient
cd /Users/dfox/Development/minecraft/HandyIndicator && ./gradlew genSources
```

Always prefix commands with `cd /path &&` so they auto-approve via permission rules.

## Project Structure

Uses `splitEnvironmentSourceSets()`:
- `src/main/` — shared code: blockstate properties, mixins, config, state helper
- `src/client/` — client-only: render layers, color providers, config screen, ModMenu integration

Package: `dev.handy.mods.handyindicator` (mod-id: `handyindicator`)

## Dependencies

YACL and ModMenu are **soft dependencies** — `compileOnly`/`localRuntime` in build.gradle. The mod works without them. ModMenu integration checks `FabricLoader.getInstance().isModLoaded("yet_another_config_lib_v3")` at runtime before wiring the config screen.

Maven repos:
- `https://maven.terraformersmc.com/` — ModMenu
- `https://api.modrinth.com/maven` — YACL (artifact: `maven.modrinth:yacl`)

## Config

YACL config screen with:
- **General**: master toggle, indicator color, fuel indicator color, show full containers, full color
- **Blocks**: per-block toggles grouped by category (standard containers, chests, furnaces)

Config class: `HandyIndicatorConfig` — JSON file at `config/handyindicator.json` (with one-shot migration from the legacy `config/container-indicator.json` path on first launch).

On config save, the mod forces chunk re-renders and refreshes all container blockstates.

## Key Architecture

- Custom blockstate properties (`HAS_ITEMS`, `HAS_INPUT`, `FULL`, ...) injected via mixins. **Adding or removing a
  property changes block-state numbering:** bump the id in `net/ServerPresencePayload` (now `server_presence_v2`) so
  mismatched clients and servers refuse each other instead of loading a scrambled world (issue #27).
- Container changes are collected and evaluated once at the end of each server tick (`ContainerStateHelper.flushPending`);
  `FULL` turns on at 100% and off below 90% so backed-up hopper lines don't blink.
- Hoppers top up existing stacks without `setItem`, so `BlockEntitySetChangedMixin` also listens to `setChanged()`.
- Sorter speed test: `HANDYINDICATOR_PERF=1 ./gradlew runClientGameTest` (512 hoppers, prints writes/s and tick time).
- `ContainerStateHelper` evaluates container contents and updates blockstates
- Overlay models rendered via `BlockModelShaperMixin` for resource pack compatibility
- Block color providers tint indicator overlays based on config colors

## Client game tests

`./gradlew runClientGameTest` (with `JAVA_HOME` on JDK 25) launches a real client in a fresh world and
runs `src/gametest` (never shipped), saving screenshots to `build/run/clientGameTest/screenshots/`.
Run it on every Minecraft port: it caught 26.4 breaks that compiled clean and passed `audit_mixins.py`.

