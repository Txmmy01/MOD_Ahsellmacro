# ahsellmacro

Fabric client mod for Minecraft 26.2.

## Requirements

- JDK 25
- Gradle 9.5.1

## Build locally

```sh
gradle --no-daemon build
```

The built mod JAR is placed in `build/libs/`.

## GitHub Actions

Every push to `main`, pull request, and manual workflow dispatch runs the build in [GitHub Actions](https://github.com/Txmmy01/MOD_Ahsellmacro/actions). The workflow uses JDK 25 and Gradle 9.5.1 and uploads the built JAR as an artifact when the build succeeds.

## In-game

Open the configuration screen with the registered keybind (default: **O**). Settings are persisted in `config/ahsell.json`.

This project targets Minecraft 26.2 and uses the newer non-remapped Fabric Loom toolchain; it is not a universal binary for Minecraft 1.21.x.
