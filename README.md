# cb

Change how Minecraft looks, block by block and mob by mob, on your screen only. For Fabric, Minecraft 26.3.

- **Blocks**: draw single blocks or whole areas as other blocks, or put blocks where there are none.
- **Remaps**: draw every block of a kind as another, or as a mix of others.
- **Mobs**: draw a kind of mob as another, sized to fit the real one's hitbox.

It only draws. The world, what you walk on and what your clicks hit stay real, and nothing is sent to the server.

## Installing

Download the jar from [Releases](https://github.com/rabidrat11/cb/releases) and put it in your `mods` folder with [Fabric API](https://modrinth.com/mod/fabric-api). Works with Sodium. Mod Menu is optional.

## Using it

`/cb` opens the menu. A key for it, and for every tool, can be set in the menu or in Options, Controls. Each tab has its own switch in the top right corner.

### Remaps

1. **Add block**, or the button beside it to add the block you are looking at.
2. Pick what it is drawn as on the right. Pick more to mix them; the numbers say how much of each.

Water, lava, portals, chests, signs and the like can be remapped too, in both directions. **Keep shape** has stairs, slabs, fences and walls keep their shape and only take the other block's texture.

The button at the top left holds your **profiles**: click one to use it, drag it onto a folder to sort it. **Export** copies a profile to the clipboard and **Import** reads one from it, into a new profile when the one in use isn't empty.

A block's exact state can be typed in any search: `oak_log[axis=x]`.

### Mobs

Pick a mob on the left, then what it is drawn as on the right. It walks, turns, swings, gets hurt and wears its armour as the real one does. **Size** makes it bigger or smaller than the real mob's hitbox. Real players are never changed; Player is for NPCs.

### Blocks

Turn **Edit** on, and:

- right click draws the block you look at as your brush,
- left click takes it away again,
- middle click makes the block you look at your brush.

**Place in the air** puts the brush against the face you look at instead. **Fill connected** changes every connected block of the same type. **Ruler** places straight lines. **Freecam** flies the camera alone, so you can build from anywhere. The brush can also be drawn as a fence, wall or pane.

**World Edit** picks an area with a left and a right click. Then:

| Command | What it does |
| --- | --- |
| `/cb fill stone:3 andesite` | Fills the area, with a mix if you like |
| `/cb replace dirt gold_block` | Replaces one block in the area |
| `/cb remove [block]` | Takes the area's cosmetic blocks away |
| `/cb copy`, `/cb paste` | From and to where you stand |
| `/cb undo` | Takes back the last fill, replace, remove or paste |

In Hypixel SkyBlock dungeons, blocks are saved with the room they are in and come back in it every run. `/cb room` shows the room.

Each **config** is its own set of placed blocks; the button at the top left switches between them.

## Files

Everything is in `config/cb`: `settings.json`, the remap profiles in `remap_profiles.json`, placed blocks in `configs` and `rooms.json`, and backups in `backups`.

## Building

`./gradlew build` with Java 25. The jar lands in `build/libs`.

GitHub builds every push too. To release a version, set `version` in `gradle.properties`, then push a tag of the same number: `git tag v1.0.1 && git push origin v1.0.1`. The release and its jar are made from that.

## Licence

CC0-1.0. Parts by others keep their own licences: see [THIRD-PARTY.md](THIRD-PARTY.md).
