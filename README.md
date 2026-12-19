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
- /skyfall, /skyfall give <nuke|stab> [amount]   then cast the rod at a block
- /locatie list, /locatie <id>    travel
- /locatie set <id>               save where you stand

## Maps
Unzip a downloaded map into .minecraft/config/unstablecore/maps/<slot>/ (the folder with level.dat and region/).
Slots: capital_city, mafia_city, null_capital, null_end_base, law_hq, far_lands, civil_war, tournament, experience, map1, map2, map3.
Restart the world: the map is copied into its own far-away world, then /locatie <slot> takes you there.

- /unstablecore reload

Settings: .minecraft/config/unstablecore/ (kits.json, locations.json, config.json).
