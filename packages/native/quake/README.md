# LibreQuake for OpenAssembly

Ironwail 0.8.2 single-player port with the full LibreQuake map set, including the start hub and ending. The renderer uses the OASM triangle interface. This build uses compact textures and simplified lighting. It sends sound effect events to compatible OAsm hardware. It omits multiplayer and the desktop engine's menus. Some maps in the upstream pack are placeholders.

Use an APC2-capable Cerberus system with internet access, an OASM 3D GPU, at least 20 MiB of addressable RAM and 28 MiB free disk space. To upgrade an older Cerberus installation, back up your drive, insert the updated Cerberus disc, close other tasks, run `upgrade` and reboot from the drive.

```
apc -y
apc -i quake
/home/quake.wasm
```

If you installed an earlier 1.0 build, exit Quake and run `apc -if quake` to refresh the launcher with the F8 test and sub-tick frame pacing. The installer checks and reuses intact data files. The included Cerberus disc adds bulk relay transfers.

The installer retrieves 28 numbered parts automatically. Retry the same install command after an interrupted download. Keep the hidden data files alongside the executable. `apc -rm quake` retains them for reuse. `apc -rma quake` also removes them. Deleting files on the append-only filesystem does not compact the drive.

Esc, P or Pause toggles pause. Press Q while paused to exit. Shift+Esc releases the monitor on the updated mod. Minus toggles FPS.

## F8 camera benchmark

On the numbered-drive Cerberus shell use /1/home/quake.wasm on the boot volume. For a second volume, run `cd /2`, then `apc -if quake` and launch `/2/quake.wasm`. On older shells the original /home path still applies.

F8 opens a prompt. Enter ends the current game and loads the benchmark map. Esc cancels. The test draws three 720-frame panoramas from LibreQuake demo1 viewpoints with actors frozen. Full uses lq_e1m4 and Lite uses lq_e0m1. Compare the same edition and map. This is an OAsm rendering test. Desktop timedemo plays the network recording and measures a different workload.

Map loading and one warm-up presentation are excluded. The 100 FPS gameplay pacing limit is disabled during measurement. Esc stops a run. Results stay on screen until F8 repeats, Enter starts a new game or Q exits. The guest counts completed presentations, which can exceed monitor refresh. The short gameplay wait uses OAsm graphics request 49 on updated hosts.

## Building

Extract source.zip, then work in industrial-wasm/ironwail-0.8.2/Quake. Set WASI_CC to the full path of WASI SDK 34 clang. Use Python 3 with pycdlib installed and the LibreQuake full.zip supplied separately, with full/id1/pak0.pak and pak1.pak.

```
python fullpack.py /path/to/full.zip
python make.py --apc
python package.py
```

package.py reads the license from ~/Downloads/full.zip. The optional test build uses `python make.py --apc --maps` and `node fullcheck.js 20`. Rebuild without --maps before packaging.

See source.zip for engine source and GPL v2 license, and COPYING-LibreQuake.txt for data credits and terms.

The generated camera headers are included. To regenerate both, run python camera.py in the Quake directory with the folder containing full.zip and lite.zip as its argument. Run node democheck.js after building full.bin and quake.wasm to check F8 twice against a synthetic clock.
