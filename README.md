# ahsellmacro

Fabric client mod for Minecraft 26.2.

## Requirements

- JDK 25
- Gradle 9.6.0 (required by the configured Fabric Loom 1.17 line)

## Build locally

```sh
gradle --no-daemon --refresh-dependencies build
```

The built mod JAR is placed in `build/libs/`.

## GitHub Actions

Every push to `main`, pull request, and manual workflow dispatch runs the build in [GitHub Actions](https://github.com/Txmmy01/MOD_Ahsellmacro/actions). The workflow uses JDK 25 and Gradle 9.6.0 and uploads the built JAR as an artifact when the build succeeds.

## In-game

Open the configuration screen with the registered keybind (default: **O**). Settings are persisted in `config/ahsell.json`.

The hotbar slot field accepts single slots and ranges/lists, for example `1`, `1-3`, or `1,3,5` (hotbar numbering is 1-9). The macro prepares each configured hotbar slot by moving the requested number of matching items from any inventory stacks, including partial stacks. It uses cursor-based right-click placement to combine/split stacks without replacing unrelated items. It then selects each prepared hotbar slot and issues `/ah sell <price>`, waiting for the server to confirm the inventory change before continuing. The optional “sell final partial stack” setting controls whether a final remainder smaller than the configured amount may be listed. If disabled, only complete configured quantities are sold.

This project targets Minecraft 26.2 and uses the newer non-remapped Fabric Loom toolchain; it is not a universal binary for Minecraft 1.21.x.
