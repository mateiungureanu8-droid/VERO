# UnstableCore mod (Fabric, Minecraft 1.21.11)

## Build the mod (once)
1. Install IntelliJ IDEA Community (free).
2. Unzip this folder, then in IntelliJ: File > Open > pick the `unstablemod` folder. Wait for "Gradle sync" to finish
   (first time downloads Minecraft and Java 21 by itself, ~5-10 min).
3. Right side: Gradle panel > unstablecore > Tasks > build > double-click `build`.
4. Your mod is `build/libs/unstablecore-0.1.0.jar`.

No IntelliJ? Open a terminal in this folder and run `gradlew.bat build` (Windows).

## Install
- Install Fabric Loader for 1.21.11 (fabricmc.net/use) and Fabric API for 1.21.11 (Modrinth).
- Put `unstablecore-0.1.0.jar` and Fabric API in `.minecraft/mods/`. Start the Fabric 1.21.11 profile.

## Commands (work in survival, no cheats needed)
- /kit list, /kit <name>          e.g. /kit wemmbu
- /skyfall, /skyfall give <rings|lance|needles|skulls|hounds> [amount]   then cast the rod at a block
- /locatie list, /locatie <id>    travel
- /locatie build <id>             builds the place where you stand
- /locatie set <id>               save where you stand
- /unstablecore reload

Settings: .minecraft/config/unstablecore/ (kits.json, locations.json, config.json).
