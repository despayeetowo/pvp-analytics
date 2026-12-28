# PvP Analytics 1.9.0

A client-side Fabric mod for Minecraft 1.21.11 that records anchor timing and
crystal sequences. Tracking is off by default.

## Installation

1. Install Fabric Loader 0.20.1 for Minecraft 1.21.11 and use Java 21.
2. Install Fabric API 0.141.4+1.21.11.
3. Put `pvp-analytics-1.9.0.jar` in the instance's `mods` folder. Remove older
   PvP Analytics JARs first.
4. Open the dashboard with Right Shift and enable Tracking.

## Dashboard

The dashboard includes anchor and crystal statistics, HUD layout and position,
minimal mode, font selection, opacity, optional glass blur, themes, and an
accent picker with hex input. Button motion is optional. Menu and reset shortcuts
can be configured in Interface or Minecraft Controls. The reset shortcut clears
statistics immediately. The dashboard Reset button asks for confirmation.

Statistics and HUD preferences are stored in the instance's `config` folder.

## Measurements

Anchor timing runs from the placement interaction through the charged-anchor
detonation interaction, with server block updates confirming the sequence.
Milliseconds use elapsed client time. Tick counts include both endpoint ticks.
Older saved tick counts may be estimates.

Crystal sequences associate a locally placed crystal with your attack and server
removal. Top speed uses a rolling second. Average uses intervals within active
bursts, excluding gaps over 1.5 seconds.

Consistency is based on the most recent 30 anchor durations or crystal intervals
within active bursts. At least three samples are required. The score is
100 × (1 − standard deviation / mean), clamped to 0–100.

## Build and verification

Install JDK 21, then run `bash ./gradlew build` on macOS/Linux or `gradlew.bat build`
on Windows. Gradle runs the release statistics checks as part of `check`.
The remapped binary and sources JARs are in `build/libs/`.

## Licensing

The mod's code is licensed under the MIT License. See `LICENSE`.
IBM Plex Sans Medium remains under the SIL Open Font License 1.1. Its copyright
notice and license are in `src/main/resources/META-INF/licenses/IBM-Plex-OFL.txt`
and are included in the mod JAR.
