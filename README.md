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

The hotbar slot field accepts single slots and ranges/lists, for example `1`, `1-3`, or `1,3,5` (hotbar numbering is 1-9). The macro prepares each configured hotbar slot by moving the requested number of matching items from any inventory stacks, including partial stacks. It uses cursor-based right-click placement to combine/split stacks without replacing unrelated items. It then selects each prepared hotbar slot and issues `/ah sell <price>`, waiting for the server to confirm the inventory change before continuing. The “sell final partial stack” option is disabled by default; enable it explicitly to list a remainder smaller than the configured amount. Custom-component stacks (for example renamed or enchanted items) are excluded so they are not accidentally listed as ordinary items. The item registry lookup is cached when starting. After selecting a hotbar slot, the macro waits before sending the command. If another container or confirmation screen opens, the macro stops safely. Prices accept positive decimal values.

This project targets Minecraft 26.2 and uses the newer non-remapped Fabric Loom toolchain; it is not a universal binary for Minecraft 1.21.x.
