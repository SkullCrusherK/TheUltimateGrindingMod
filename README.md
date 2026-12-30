# SMPost

Points you to your next SMP goal. A client-side Fabric mod for Minecraft 1.21.11, so nothing goes on the server.

## Keys (change them in Options > Controls)

| Key | What it does |
|---|---|
| O | Open the SMPost menu |
| V | Look at a new villager: choose its trade. While searching or brewing: stop. |
| K | Search your chests and villagers |
| H | Villager highlights on/off |
| J | Hide or show everything SMPost draws on screen |

## Overlays

- **Mining colors:** blocks fade from green to red as anyone breaks them. Useful in mole PvP to know when cobwebs are
  about to break. Walls still hide them.
- **Boxed cobwebs:** draws an outline around each web, so you can tell who's inside it. Walls still hide them.
- **Clear nether, water, lava and powder snow:** turns off the fog in each one. Blindness and darkness still work.
- **Bigger dropped items:** search for an item and choose how big it looks on the ground, up to 4x.
  Dragon eggs and elytras start at 2x. Only you see it.

## Villagers

- **Restock highlights and sound (beta, off by default):** open a villager once to track it. Red is sold out, green is ready, and yellow may have
  restocked while you were too far away to hear it (about 16 blocks).
- **Cure timer:** shows the possible range, because the server keeps the exact time secret.

## Rerolling

The auto villager reroller breaks and replaces a villager's job block until it has what you want.

- Use a new villager nobody has traded with. Stand near both it and its workstation, with no blocks in between.
- You need at least 2 of its workstation (lecterns for librarians): one placed, and a spare in your offhand. It gets
  broken, then placed back in the same spot.
- Keep an axe and pickaxe in your hotbar.
- **Reroll for enchants** goes through your villager checklist, one librarian after another, for every new librarian
  in reach. It leaves villagers you already have alone.
- Whatever it gets is checked off. Trade once with the villager to keep it.
- Fishermen and leatherworkers can't be rerolled.
- **Manual mode** is for servers that don't allow automatic rerolling. You break and place the workstation and open the
  villager yourself, and it only tells you whether the trades are what you want. After a match, it plays a sound and guards the workstation
  for a second so you don't break it by accident.
- Turn off **Work while tabbed out** to make rerolling and brewing wait until you're back in the game.

## Checklists

- **Villager checklist:** start from Barebones or Maxed, then add or remove anything. If a villager dies, click it in the list to uncheck it.
- **Your own checklists** for farms, builds or anything else.
- **Icons:** pick any block or item for a list or an entry. Names like "slime farm" or "bamboo" get one by themselves.

Every world and server keeps its own checklists.

## Search

SMPost remembers what was in every chest, barrel, shulker box, hopper and dispenser you open, then lights up the
ones with your item within 64 blocks. If someone else moves things, it won't know until you open that chest again.
It also counts what's in your own inventory, says when the item is in your ender chest, and lights up ender chests nearby and in your inventory in purple.

It finds villagers too. Open one once and SMPost remembers its trades, so searching "mending" or "stick" outlines
everyone who sells or buys it in blue, and shows the lowest price. You can also search for a job, like "fletcher".

**End city finder:** in the End, boxes mark every spot within 1,000 blocks where a city could be, so you can pick
a route that stays over islands. Green is within 400 blocks, orange within 700, and red is
farther. Closer ones are bigger. Look near one to see how far it is. Cities can only start in
certain spots, the same ones in every world, so it doesn't use the seed. A box goes away once you've seen the spot, or
once your game loads it and there's no big island. Many spots are empty, and this won't be right on servers with a
changed End.

## Auto brewer

Pick a potion and an amount (up to 30), and it shows what you need and how long it takes. Stand where you can reach
your brewing stands, with everything in your inventory, press Start, and don't move around. It uses up to 10 stands
at once and skips stands that already have something in them. Stands behind walls don't count, and it stops if you
can't reach the ones it's using.

Up to 3 potions can brew at the same time, as long as there are free stands. Open the menu and start another one; the
brewer waits while you have it open. If you're missing something, **Find** lights up nearby chests that have it.

Bring water bottles, or empty bottles with a water source in reach. It fills only as many as you have room for, puts
them in a stand, then fills more. Potions that don't fit in your inventory stay in the stands.

## Auto anvil

Open an anvil with a tool or armor piece and its enchanted books in your inventory. The panel on the right shows
the total levels it takes, and Combine puts on every book that fits, in the cheapest order. Click a gear icon to switch
items. If you have books for both Fortune and Silk Touch, choose one. For other books that can't go together, it uses the
more common one, like Sharpness over Smite. Take armor off first, since an anvil can't reach what you're wearing. Books with curses are left alone. If
the anvil breaks partway, open another one and press Combine again.

Anvil > Options has two settings:

- **Combine books to max level:** for servers that limit enchants. If two Protection III books could make Protection IV,
  it can ask you (the default), always do it, or never do it.
- **Uses left:** about how many more uses the anvil has. Every use has a 12% chance to damage it, so this is an average.
  You also get a warning when the anvil has a real chance of breaking before it's done.

## Move things around

General > Move and resize. Drag a piece to move it, scroll or drag its corner to resize it, right-click to reset it.

## Download

Open the Actions tab, click the newest green run, download **SMPost** at the bottom, and unzip it. Put the jar
in your `mods` folder with Fabric API, and delete older SMPost or GrindKit jars.

## Build it yourself

Install JDK 25, then run `sh gradlew build` (Windows: `gradlew.bat build`). The jar lands in `build/libs`.

## License

The code is CC0. The boxed cobweb model and textures were made by someone else and are included with their permission,
so CC0 doesn't cover them.
