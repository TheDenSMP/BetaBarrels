# DenBarrels

Barrels that hold any amount of one item, for The Den SMP. A rewrite of
[BetaBarrels](https://github.com/boxbeam/BetaBarrels) without RedLib, built with MittenLib.

- Right-click stores what you hold; sneak + right-click stores everything like it.
- Left-click takes one; sneak + left-click takes a stack.
- An invisible item frame on the front shows what is inside.
- A broken barrel keeps its contents and has them again when placed.
- Hoppers, hopper minecarts and droppers work. A barrel with ordinary contents or loot stays an
  ordinary barrel until it is emptied.
- Claims and regions apply: whoever can't open the barrel can't click things out of it.

Messages are in `messages.yml` (MiniMessage, `<count>` and `<item>`).

## Where the contents live

In the barrel block's own persistent data (`barrel/BarrelStore`), so they save and load with the
block. One item is really in the inventory for hoppers and comparators, the rest is a number beside
it. BetaBarrels kept counts in a separate database that could miss a save, and lost them.

## Coming from BetaBarrels

Remove `BetaBarrels.jar` and `RedLib.jar` but keep `plugins/BetaBarrels/barrels.db`. It is only read.
Each chunk's barrels move over the first time it loads, and the chunk remembers it was done. Barrel
items broken under BetaBarrels still work.

Rehearse it first on a copy: `scripts/verify-migration.sh <copy> RedLib.jar` moves every barrel over
and compares each with the old database. See the top of the script.

## Build

JDK 25. `./gradlew build` makes `build/libs/DenBarrels.jar`. `scripts/bot-test.sh` boots Paper and has
bots use barrels in every way above.
