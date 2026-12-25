# SMPost

Points you to your next SMP goal. A client-side Fabric mod for Minecraft 1.21.11, so nothing goes on the server.

## Keys (change them in Options > Controls)

| Key | What it does |
|---|---|
| O | Open the SMPost menu |
| V | Look at a new librarian: choose its book. During a search: stop it. |
| H | Villager highlights on/off |
| J | Hide or show everything SMPost draws on screen |

## PVP

- **Mining colors:** blocks fade from green to red as anyone breaks them, instead of showing cracks. You only
  see it on blocks you can already see.
- **Clear nether, water, lava and powder snow:** turns off the fog in each one. Blindness and darkness still work.

## Grinding

- **Restock highlights:** open a villager once to track it. Red is sold out, green is restocked, and yellow
  may have restocked while you were too far away to hear it (about 16 blocks).
- **Trade picker:** breaks and replaces the lectern until the book you chose shows up. Use a level 1 librarian
  nobody has traded with, stand close, and keep a spare lectern in your offhand. Trade once to lock it in.
- **Villager checklist:** start from Barebones, Maxed or Ultra, or edit your own. Opening a villager checks it
  off. If a villager dies, click it in the list to uncheck it.
- **Cure timer:** shows the possible range, because the server keeps the exact time secret.

## Misc

- **Your own checklists** for farms, builds or anything else.

Every world and server keeps its own checklists.

## Download

Open the Actions tab, click the newest green run, download **SMPost** at the bottom, and unzip it. Put the jar
in your `mods` folder with Fabric API, and delete the old GrindKit jar if you have one.

## Build it yourself

Install JDK 25, then run `sh gradlew build` (Windows: `gradlew.bat build`). The jar lands in `build/libs`.
