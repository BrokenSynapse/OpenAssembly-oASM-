# DOOM for OpenAssembly

OpenAssembly 1.0.17 includes the private engine and serves its launcher locally. Run `apc -i doom` on a single-drive system or `apc -i /2/ doom` for drive 2. Use `-if` to update an existing copy. Put your own files under `config/OpenAssembly/media/import/doom/` on the client. Launch `doom.wasm -doom` or `doom.wasm -doom2`. K9 also offers the collection selector.

The standalone engine package here contains a manifest and no game data. The [current build sources](../../../source/github/industrial-wasm/doom/) and [Forge adapters](../../../source/forge120/src/oa/guest/) accompany both releases.

## Playing

Press F2 to save or F3 to load. Use Left and Right to switch between the game disk and any connected floppy drive. RW means writable and RO means read-only. Reopen the menu after swapping disks. Slots on each disk are separate. Floppies use `doomsav0.dsg` through `doomsav5.dsg` and need enough free space to stage a replacement when overwriting a slot.
