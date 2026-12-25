# SMPost

Points you to your next SMP goal. A client-side Fabric mod for Minecraft 1.21.11, so nothing goes on the server.

## Keys (change them in Options > Controls)

| Key | What it does |
|---|---|
| O | Open the SMPost menu |
| V | Look at a new villager: choose its trade. During a search: stop it. |
| K | Search your chests |
| H | Villager highlights on/off |
| J | Hide or show everything SMPost draws on screen |

## PvP

- **Mining colors:** blocks fade from green to red as anyone breaks them. Walls still hide them.
- **Clear nether, water, lava and powder snow:** turns off the fog in each one. Blindness and darkness still work.

## Villagers

- **Trade finder:** breaks and replaces a villager's job block until the trade you chose shows up. Use a new
  villager nobody has traded with, stand close, and keep a spare job block in your offhand. Blast furnaces,
  smokers, brewing stands, grindstones and stonecutters need a pickaxe in your hotbar. Trade once to lock it in.
  Fishermen and leatherworkers can't be rerolled.
- **Restock highlights:** open a villager once to track it. Red is sold out, green is ready, and yellow may have
  restocked while you were too far away to hear it (about 16 blocks).
- **Cure timer:** shows the possible range, because the server keeps the exact time secret.

## Checklists

- **Villager checklist:** start from Barebones or Maxed, then add or remove anything. Reroll starts the trade
  finder on the new villager next to you. If a villager dies, click it in the list to uncheck it.
- **Your own checklists** for farms, builds or anything else.

Every world and server keeps its own checklists.

## Chest search

SMPost remembers what was in every chest, barrel, shulker box, hopper and dispenser you open, then lights up the
ones with your item within 64 blocks. If someone else moves things, it won't know until you open that chest again.

## Download

Open the Actions tab, click the newest green run, download **SMPost** at the bottom, and unzip it. Put the jar
in your `mods` folder with Fabric API, and delete older SMPost or GrindKit jars.

## Build it yourself

Install JDK 25, then run `sh gradlew build` (Windows: `gradlew.bat build`). The jar lands in `build/libs`.
