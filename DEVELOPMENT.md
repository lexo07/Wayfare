# Wayfare build guide

Install JDK 21 and Python 3.10 or newer. The included wrapper uses Gradle 8.14.3 and resolves NeoForge 21.1.268.

## Build dependencies

Place these NeoForge 1.21.1 JARs in `libs/` or pass the path to your mods folder with `-PmodsDir`. The build compiles against the optional integrations without bundling them.

- RPG Dialogue 1.1.4 and RPG Villagers 1.3.3
- Diegesis 1.0.0-beta.33, Hands On Delight 1.11.1, Hands On Vanilla 1.6.1 and Hands On Let’s Do 1.4.0
- Just Enough Items 19.76.1.484 for the optional ticket integration
- Farmer's Delight 1.3.4, Vinery 1.5.7 and Serene Seasons 10.1.0.3
- Architectury 13.0.12 and Cloth Config 15.0.166
- Punchy 3.2c for the optional first-person ticket integration

## Build Wayfare

From the repository root, run `./gradlew build` on Linux or macOS, or `.\gradlew.bat build` in PowerShell. To use a separate mods directory, run

```sh
./gradlew build "-PmodsDir=/path/to/instance/mods"
```

Use `-Ppython=python3` if needed. The finished JAR is in `build/libs/`.

## Dialogue and resources

Edit the source files under `content/` and run `./gradlew generateContent`. The generator checks the linked exchanges and writes the language file, recipes, textures and mod metadata under `build/generated/resources/`. Gradle supplies the version from `build.gradle`.
