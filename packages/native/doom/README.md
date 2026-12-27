# DOOM for OpenAssembly

This APC2 engine update uses the registered DOOM 1.9 IWAD supplied by the player. The public launcher contains the manifest for that file. The game data stays on your computer. This package is available through the local APC shelf when the matching data is present.

## Updating

Install the OpenAssembly build with FireWire game saves. With the game closed, replace only the local `config/industrialoc/media/local-apc/doom/1.0.apc` launcher. Keep its eleven numbered data files. In Cerberus run `apc -if doom` on a single fixed drive or `apc -if /2/ doom` if the game is installed on drive 2. Use the actual logical drive number.

## Playing

Press F2 to save or F3 to load. Use Left and Right to switch between the game disk and any connected floppy drive. RW means writable and RO means read-only. Reopen the menu after swapping disks. Slots on each disk are separate. Floppies use `doomsav0.dsg` through `doomsav5.dsg` and need enough free space to stage a replacement when overwriting a slot.

## Building the local package

Extract `source.zip`. Set `WASI_CC` to the absolute path of WASI SDK 34's clang and install Python 3 and pycdlib. From the extracted root run

```
python industrial-wasm/build-doom.py path/to/DOOM.WAD build --apc
```

Copy the resulting `build/local-apc/doom` directory into the profile's `config/industrialoc/media/local-apc/` folder. Keep the generated data files private. The engine source includes the upstream license and build scripts.
