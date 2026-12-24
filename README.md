# Maestro

A Minecraft bot mod that works out the steps itself. Type `@get diamond_pickaxe` in chat and it
punches trees, makes the tools, mines, smelts and crafts until it has one.

It is early work: it cannot hunt, eat or fight yet. **Play on Peaceful**: that is all it has been
tested on, and on any other difficulty it will not defend or feed itself.

## Known limits
- It may chop logs out of player or village buildings.
- Its mining (through Baritone) knows where ores are behind walls.
- Do not use it on servers that do not allow bots.

## What you need
- Minecraft **1.21.11** with Fabric Loader 0.18.0 or newer
- [Fabric API](https://modrinth.com/mod/fabric-api) in your `mods` folder

Baritone is already packed inside, so do not add it separately. It has only been tried on macOS so far.

Ask for something in a wood that is not nearby, such as an acacia door in the snow, and it offers the
same thing in a wood that is. Type `yes` or `no`. It waits 15 seconds, then searches for what you asked
for; a `yes` still counts up to a minute after the question.

`@get` works in single-player (or as the host of a LAN world) only, because the recipes are read from
your own game.

## Commands
Type them in chat. Tab completes them.

| Command | What it does |
|---|---|
| `@get <item> [amount]` | Get an item, starting from whatever you have |
| `@goto <x> <y> <z>` | Walk somewhere |
| `@stop` | Stop the current order |
| `@status` | What it is doing |
| `@settings` | See or change options |
| `@throwlist` | Choose what gets thrown away |
| `@help` | List the commands |

| Setting | Values (the first is the default) |
|---|---|
| `camera` | `follow`: looks where it walks and at what it mines. `blocks`: only at what it mines. `free`: never turns your view, so it also never drops into water with a bucket |
| `grab` | `always`: takes its own crafting table and furnace along. `far`: only when going far |

It only uses crafting tables and furnaces it made itself, not ones it finds in villages or igloos.

## Throwing things away
While an order is running (`@goto` too), it throws away what you do not want as soon as it is picked up.
It never throws what you already had when you gave the order, and nothing while idle.
What smart mode does with each item is listed in `src/main/resources/dev/bot/items.json`, one line per item.

- `@throwlist set smart` (the default): spare dirt and stone, leaves, saplings, sticks, seeds, gravel, amethyst, flowers, lily
  pads and other odds and ends go.
  It keeps what the order needs and a stack of building blocks.
- `@throwlist set all`: every block it does not need goes, except ores; items are kept.
- `@throwlist set custom`: only what is on your list.
- `@throwlist set off`: nothing.
- `@throwlist add dirt oak_sapling`, `remove`, `clear`: your list. It is thrown in every mode but `off`.

## Building
You need Java 21. Run `./gradlew build`; the mod is in `build/libs/`.

The mod's name is set in `gradle.properties`.

## Credits and license
Copyright (c) 2026 Dan1el0sky. Maestro is free software under the [GNU Lesser General Public
License](LICENSE), version 3 or later, the same license as Baritone. It builds on the
[GNU General Public License](libs/LICENSE-gpl.txt). You may use it, change it and share it; if you
share a changed version, its code must be shared under the same license. It comes with no warranty.

Walking and mining are done by [Baritone](https://github.com/cabaletta/baritone), which keeps its own
copyright and license (LGPL-3.0, in `libs/LICENSE-baritone.txt`).

Not affiliated with Mojang or Microsoft.
