# LibreQuake for OpenAssembly

Ironwail 0.8.2 single-player port with the full LibreQuake map set, including the start hub and ending. The renderer uses the OASM triangle interface. This build uses compact textures and simplified lighting. It omits audio, multiplayer, and the desktop engine's menus. Some maps in the upstream pack are placeholders.

Use an APC2-capable Cerberus system with internet access, an OASM 3D GPU, at least 20 MiB of addressable RAM and 28 MiB free disk space. To upgrade an older Cerberus installation, back up your drive, insert the updated Cerberus disc, close other tasks, run `upgrade` and reboot from the drive.

```
apc -y
apc -i quake
/home/quake.wasm
```

If you installed the initial 1.0 build, exit Quake and run `apc -if quake` to refresh the launcher with the pickup visibility fix and HP indicators. The installer checks and reuses intact data files. The included Cerberus disc adds bulk relay transfers.

The installer retrieves 28 numbered parts automatically. Retry the same install command after an interrupted download. Keep the hidden data files alongside the executable. `apc -rm quake` retains them for reuse. `apc -rma quake` also removes them. Deleting files on the append-only filesystem does not compact the drive.

Esc, P or Pause toggles pause. Press Q while paused to exit. Shift+Esc releases the monitor on the updated mod. Minus toggles FPS.

## Building

Extract source.zip, then work in industrial-wasm/ironwail-0.8.2/Quake. Set WASI_CC to the full path of WASI SDK 34 clang. Use Python 3 with pycdlib installed and the LibreQuake full.zip supplied separately, with full/id1/pak0.pak and pak1.pak.

```
python fullpack.py /path/to/full.zip
python make.py --apc
python package.py
```

package.py reads the license from ~/Downloads/full.zip. The optional test build uses `python make.py --apc --maps` and `node fullcheck.js 20`. Rebuild without --maps before packaging.

See source.zip for engine source and GPL v2 license, and COPYING-LibreQuake.txt for data credits and terms.
