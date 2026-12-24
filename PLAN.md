# Maestro: a Minecraft bot mod that works out the steps itself

**Goal:** you type `@get diamond_pickaxe` and it does everything from punching wood onward. Later it beats the game alone.

## Proposed choices (comment on any)
- **Version:** Java Edition 1.21.11 with Fabric and Java 21, using Mojang's official names so porting to other versions later is easier. [Baritone](https://github.com/cabaletta/baritone) v1.17.0 is the build for it.
- **Movement and mining:** use Baritone. We write the brain: what to get, in what order, and what to do when things go wrong. Writing our own pathfinder would be a large project by itself.
- **One file:** Baritone is packed inside the mod, so you only add one jar (plus Fabric API if we need it).
- **Other mods:** it should work alongside Sodium and similar performance mods.
- **Where it runs:** your own single-player worlds. Many public servers ban bots.

## Commands
- Typed in chat with `@`, caught by the mod so they never reach the game chat.
- `@get <item>`, `@kill <mob>`, `@use <block or mob>`, `@food`, `@stop`, later `@beat`.
- Main use is one-off orders. Beating the game is the hard end goal.
- Only the game's real item names, so no `cooked_fish`: `@get cooked_cod` hunts a cod, gets wood, a wooden pickaxe and 8 cobblestone, crafts a furnace, adds fuel and cooks. It skips anything you already have.
- `@settings grab always` (default): it takes its own crafting table and furnace whenever it is about to leave them (before fetching something, before `@goto`, when an order ends). `@settings grab far`: only when going more than 32 blocks away, or more than 10 blocks up or down. It never takes one it didn't place. If the closest one is more than 64 blocks back, it makes a new one.
- It uses a blast furnace or smoker when you already have one and it suits what is being smelted.
- For smelting it mines coal if some is close by, and burns wood otherwise. Items are taken out as they finish.
- A dropdown like Minecraft's own appears as you type `@`, for commands, items, mobs and settings. Arrows choose, Tab completes.
- While busy, a new order is refused with a chat message telling you to run `@stop` first. A queue comes later.

## Eating and fighting
- Auto eat is on by default (`@settings autoeat off` disables it). It eats only in a gap between blocks, never while fighting, being attacked or near a group of mobs.
- It fights only mobs that are about to hit it or are blocking its way. Others are left alone, even if they have noticed it but won't reach it.
- It picks the best weapon it has (sword, axe, then tool or bare hands), uses a shield if it has one, and goes back to the task afterwards.
- With an axe or sword it jumps and hits on the way down for a critical, except near ledges or lava, under a low ceiling or in water.
- Against creepers or too many mobs, it backs off.

## Tools and settings
- It picks the right kind of tool for the block and uses the best one you have, or bare hands. It never crafts an axe or shovel just for that.
- While working, it keeps the best sword, axe, pickaxe, shovel and hoe in the first hotbar slots, in that order, with no gaps for missing ones. Spare tools go back to the inventory.
- `@settings` lists every option. You set a tier per tool: `@settings pickaxe stone`, `@settings axe best`, `@settings shovel iron`.
- If a block needs a better tool than your preference (diamond ore), it switches up for that block, then back.
- `@settings autoeat off` turns auto eat off.
- `@settings camera follow` (default): the view turns quickly to face where it is walking and looks at the block it is mining; your mouse stays free. `@settings camera blocks` only looks at the blocks it works on. `@settings camera free` never turns it.
- `@settings save_durability on` (off by default): a tool with Mending is put away before it breaks. Tools without Mending are used as normal.
- Settings are remembered after closing the game.

## How it thinks
- A goal breaks into needs: pickaxe → diamonds + sticks → planks → logs.
- It checks the inventory first and only gets what is missing.
- It picks one small task, does it, then checks again, so dying or losing items just changes the next task.
- Urgent things interrupt: lava, drowning, attacking mobs, and eating when it is safe.

## To do
**1. Setup**
- [x] Git repository, and the mod's name kept in one place (`gradle.properties`)
- [x] Clean `Maestro` profile created in Modrinth (1.21.11, Fabric 0.20.1, no mods)
- [x] Install a Java 21 development kit (Modrinth's Java can run the game but can't build mods)
- [x] Create the Fabric mod for 1.21.11 and open the game with it
- [x] Add Baritone and check it can walk to a spot
- [x] Pack Baritone inside the mod's jar, with its license
- [ ] Try it in your `Maestro` profile (installed, waiting for you), then again with Sodium

**2. First commands**
- [x] `@help`, `@stop`, `@status` and the "busy" message
- [x] `@goto x y z`
- [x] The `@` dropdown with Tab completion

**3. Getting items**
- [x] `@get` for logs, planks, crafting table, sticks, wooden pickaxe
- [x] Take the crafting table along when leaving
- [x] Stone and stone tools
- [x] Furnace and fuel, taking items out as they finish
- [x] Blast furnace and smoker (smoker not yet tried in game)
- [x] `@settings grab` always (default) or far, for table and furnace
- [x] Less lag and fewer boxes when gathering common blocks
- [x] Faster crafting, right tool from the whole inventory, tools sorted in the hotbar
- [ ] **Next:** killing a cod, then `@get cooked_cod`
- [x] Never melt down a carried tool or armour for nuggets
- [ ] Later: `@goto surface` and `@goto cave`
- [x] `@throwlist`: smart (default), all, custom, off, plus your own list; `@goto` throws too (passes in the test game; you have 0.1.1 to try)
- [ ] Item list as a JSON file in the mod, one line per item, so it can be edited without Java (waiting on the item sorting)
- [ ] Something held in the other hand is counted but cannot be used ("Ran out of")
- [ ] Before `@beat`: dig its head free if gravel or sand falls on it (it would suffocate)
- [ ] Works on Windows and Linux too (you try the same jar on your Windows computer)
- [x] Iron, then `@get diamond_pickaxe`

**4. Tools and settings**
- [x] `@settings camera` follow (default), blocks or free
- [ ] Best tool per block, and `@settings` with a tier per tool
- [ ] Optional durability saving for Mending tools

**5. Survival**
- [ ] Auto eat and `@food`
- [ ] Fighting, criticals and shield, starting with zombies
- [ ] Creepers, skeletons, endermen
- [ ] `@kill`, `@goto`, `@use`, `@equip`, sleeping, recovering items after death

**6. Later**
- [ ] `@follow`, `@deposit`, `@then`
- [ ] Nether, then the End, then `@beat`
- [x] Lighter performance: a cheaper search of the surroundings (the green boxes stay)
- [ ] Make it faster, then port to other versions

## Testing
- Unit tests for the "what do I need next" logic, without opening the game.
- In game, a few fixed seeds, with a log of what the bot chose and why it got stuck.

## Settled so far
- First target is Easy difficulty.
- You don't know Java, so I explain each step as we go.

## Your decisions on my picks
- If you prefer a tool tier you don't have, it asks in chat. With no reply in time, it keeps the tool it has.
- Making a shield on its own, upgrading tools and the like belong to `@beat`, later.
