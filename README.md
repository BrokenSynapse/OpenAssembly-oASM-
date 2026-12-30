# OpenAssembly (OAsm)

Build a working computer in Minecraft. Assemble an Apollyon desktop or a rack, connect power and peripherals, boot Cerberus and install software with APC. Both editions ship the same Cerberus system image and K9 desktop package.

## Releases

| Minecraft | Loader | Java | OpenAssembly | Leviathan Exchange | Leviathan Energy API |
| --- | --- | --- | --- | --- | --- |
| **1.20.1** | Forge 47.4.29 | 17 | [1.0.17 release](https://github.com/BrokenSynapse/OpenAssembly-oASM-/releases/tag/mc1.20.1-1.0.17) | 1.0.0 | 1.0.0 |
| **1.12.2** | Cleanroom 0.7.17-alpha | 25 | [1.0.17 release](https://github.com/BrokenSynapse/OpenAssembly-oASM-/releases/tag/mc1.12.2-1.0.17) | 1.0.0 | 1.0.0 |

Use the three JARs from **one row** in the matching instance. Remove older copies of those mods first. Keep the worlds separate. The supplied native workers target Windows x64.

- **Forge** uses OpenComputers CE 1.9.0-2 and ScalableCatsForce 3.3.1. JEI is supported.
- **Cleanroom** was tested with OpenComputers 1.8.9a, Scalar 2.11.1, Redstone Flux, CoFH Core, CodeChickenLib, Fugue and JEI 4.16. Use the matching 1.12.2 builds.
- **LEA** provides the energy interfaces. **LEX** provides superconducting wire, capacitor storage, a gauge and item transfer. Both have their own version numbers.

## Hardware

- Choose a board, CPU, RAM, storage, graphics and dedicated expansion cards. Connect a powered duplex outlet with an IEC lead. Connect the screen, PS/2 keyboard and mouse separately.
- Stack 8U, 16U and 32U racks. The bottom 2U hold the power base. Storage chassis have 16 or 32 bays. The headless VB16 chassis takes up to 16 GPUs.
- Use RAID, optional SSD caches, QSFP network storage and network boot. The Magtech X30K simulates a 24 MiB, 30,000 RPM dual-actuator hybrid drive.
- Route coax, RJ45 and QSFP through wall plates. Connect external drives over FireWire, and use a sound card and speakers for audio.

## First boot

Install **Cerberus** from its disc. Use `ls /` to identify numbered volumes. The system home is `/1/home`. Install onto a single fixed volume with `apc -i k9` or explicitly choose the boot volume with `apc -i /1/ k9`. In K9 Terminal, run `k9 exit` to return to the plain shell. Run `upgrade` there with the current system disc inserted to update an existing installation. Refresh an older desktop with `apc -if /1/ k9` on a multi-drive system.

| Task | Example |
| --- | --- |
| Copy a disc track and rename it | `cp /3/cat.mdk /1/home/cat.mdk` then `rename /1/home/cat.mdk favorite.mdk` |
| Play or stop a track | `play /1/home/favorite.mdk` or `stop /1/home/favorite.mdk` |
| Install the optional HOWL player | `apc -i /1/ player` |
| Install or update a private game launcher | `apc -i /2/ doom` or `apc -if /2/ quake` |

K9 has independent windows, a task rail, resizable applications, an editable desktop, Explorer, Terminal, Notepad and display controls. Games open in windows. F10 toggles fullscreen and F12 releases the game mouse. Supported game draw calls can use OpenCL. CPU fallback remains available.

The game launchers use **local player data**. Put your own WADs in `config/OpenAssembly/media/import/doom/` and classic Quake packs in `config/OpenAssembly/media/import/quake/id1/`. Keep imported files and saves private. No commercial game data is required to boot Cerberus. The separate HOWL player package contains no tracks.

## Source and support

[Source guide](SOURCE-GUIDE.md) · [Build instructions](source/forge120/BUILD.md) · [APC catalog](packages/index.json) · [Regression logs](regression/)

Cerberus is the sole supported OS. The project supplies no SeleneOS or BurmeseOS installers or Lua or Python guest interpreters. Existing registry IDs remain reserved for save compatibility. The source guide describes the independent local media path. Host-side Python scripts build and test the project. Small OpenComputers bridge scripts run on OpenComputers itself.

The release source archive contains both loader trees, engine sources, notices and regression results. Preserve the licenses of third-party components when redistributing.
