# GrindKit 0.1.0

Client-side Fabric mod for Minecraft 1.21.11. Nothing to install on the server.

## Keys (change them in Options > Controls)

| Key | What it does |
|---|---|
| V | Look at a novice librarian: choose a trade. During a search: stop it. |
| H | Villager highlights on/off |
| J | HUD on/off |

## Restock highlights

Open a villager once and GrindKit starts tracking it.

- **Red:** at least one trade is sold out
- **Green:** nothing is sold out
- **Yellow:** it was sold out, but may have restocked while you were out of earshot

Villagers restock at most twice a day, and need to reach their workstation. GrindKit hears that
happen within about 16 blocks. Opening the villager always corrects the color.

## Choosing a librarian trade

1. Use a level 1 librarian that nobody has traded with, in the daytime.
2. Stand within about 3 blocks of it, with its lectern in reach too.
3. Keep a spare lectern in your offhand, and an axe in your hotbar.
4. Press V while looking at it, or click "Choose trade..." in its trade screen.
5. Pick a book and stay still. When it says "Got it!", trade once to lock it in.

## Cure timer

Starts by itself near a curing zombie villager. The server keeps the exact time secret, so it shows
the possible range.

## Settings

`config/grindkit.json` in your Minecraft folder. `highlightRange` is in blocks.

## Get the jar from GitHub

Open the Actions tab, click the newest green run, and download **Artifacts** at the bottom. Unzip it to get
the jar.

## Or build it yourself

1. Install JDK 25 (adoptium.net).
2. Open a terminal in this folder.
3. Mac/Linux: `sh gradlew build`   Windows: `gradlew.bat build`
4. The mod is `build/libs/grindkit-0.1.0.jar` (not the one ending in `-sources`, if there is one).

## Install

1. Install Fabric Loader for 1.21.11 (fabricmc.net/use).
2. Put `grindkit-0.1.0.jar` and Fabric API for 1.21.11 in your `mods` folder.
