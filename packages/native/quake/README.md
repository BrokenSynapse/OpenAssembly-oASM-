# LibreQuake for OpenAssembly

This single-player port of Ironwail 0.8.2 includes the full LibreQuake map set, the start hub, the ending, the pause menu, save slots and options. Some upstream maps are placeholders. Sound effects require compatible OAsm audio hardware.

## Install or update

Use a Cerberus system with APC2, an OAsm 3D GPU, at least 20 MiB of addressable guest RAM and 28 MiB free disk space. Exit the game before updating. On a single-drive system, run the following for a fresh install.

```
apc -y
apc -i quake
/1/home/quake.wasm
```

To update an existing copy, use `apc -if quake`. With multiple drives, select the logical target explicitly. For example, run `apc -if /2/ quake` to update an installation on drive 2 and launch it with `/2/quake.wasm`. Use `-i` for a fresh install. Older Cerberus versions use `/home/quake.wasm` on the boot drive.

APC checks the 28 data parts and reuses intact files. If a download is interrupted, repeat the install command. Keep the hidden data files with the executable.

## Floppy saves

Use the OpenAssembly build with FireWire game saves. Press F2 to save or F3 to load. Left and Right switch between the game disk and connected floppy drives. The menu shows the Cerberus drive number, size and read/write (RW) or read-only (RO) status. Reopen the menu after changing disks. Quick saves and quick loads follow the selected drive for this session. Options always stay on the game disk.

A floppy holds one file per occupied slot (`quake0.sav` through `quake19.sav`, plus `quake20.sav` for quicksave). An overwrite needs enough free space to stage the new save while preserving the previous one. Game-disk saves retain their existing backup banks. Keep all game data on the installation drive.

## Video and controls

Open **Esc → Options → Resolution** and press **Enter** to see the full list. Move with the arrow keys, press Enter to apply, then leave Options with Esc to save. The star marks the saved choice and a dash marks an unavailable mode. Select BIOS to follow the monitor's boot setting. Left and Right on the options row also cycle through available modes.

| Aspect | Available resolutions |
| --- | --- |
| 4:3 | 320×240, 480×360, 512×384, 640×480, 800×600, 960×720, 1024×768, 1120×840, 1152×864, 1280×960 |
| 16:9 | 480×270, 640×360, 800×450, 960×540, 1120×630, 1280×720 |
| 16:10 | 480×300, 640×400, 800×500, 960×600, 1120×700, 1280×800 |

The menu retains its 4:3 layout. Modes taller than 720 pixels require the updated OpenAssembly mod. The active dimensions appear below the list. Original manual selections keep their previous values.

The updated OAsm mod stores indexed map surfaces, textures and mesh data in emulated VRAM. Each frame, Quake submits camera data, visibility bits and animated instances. The emulated GPU transforms vertices, clips surfaces, calculates model lighting and rasterizes into the selected pixel grid. Textures and light samples retain the compact port's detail. If memory is tight, Quake streams triangles or steps down the resolution. Older mods use the 320×240 triangle path.

Press Esc, P or Pause for the menu, F2 to save, F3 to load, Minus to toggle FPS and Shift+Esc to release the monitor. Press Q in the main menu to quit.

Gameplay now renders whenever the simulation clock has advanced. With Minus enabled the lower bar counts guest presentations. On a local monitor, VIEW counts distinct frames selected for display and PEAK shows the longest interval between those frames over the last sample window. The display rate depends on the Minecraft client and can be lower than the guest rate.

## F8 camera benchmark

F8 opens a prompt. Enter ends the current game and loads the benchmark map. Esc cancels. The test draws three 720-frame panoramas from LibreQuake demo1 viewpoints with actors frozen. Full uses lq_e1m4 and Lite uses lq_e0m1. Compare the same edition, map and active resolution. This is an OAsm rendering test. Desktop timedemo plays the network recording and measures a different workload.

Map loading and one warm-up presentation are excluded. Esc stops a run. Results stay on screen until F8 repeats, Enter starts a new game or Q exits. The guest counts completed presentations, which can exceed monitor refresh.

## Building

Extract source.zip, then work in industrial-wasm/ironwail-0.8.2/Quake. Set WASI_CC to the full path of WASI SDK 34 clang. Use Python 3 with pycdlib installed and the LibreQuake full.zip supplied separately, in ~/Downloads/full.zip with full/id1/pak0.pak and pak1.pak. Both editions read the menu artwork from this archive.

```
python fullpack.py
python make.py --apc
python package.py
```

package.py reads the license from ~/Downloads/full.zip. The optional test build uses `python make.py --apc --maps` and `node fullcheck.js 20`. Rebuild without --maps before packaging.

See source.zip for engine source and GPL v2 license, and COPYING-LibreQuake.txt for data credits and terms.

The generated camera headers are included. To regenerate both, run python camera.py in the Quake directory with the folder containing full.zip and lite.zip as its argument. Run node democheck.js after building full.bin and quake.wasm to check F8 twice against a synthetic clock.
