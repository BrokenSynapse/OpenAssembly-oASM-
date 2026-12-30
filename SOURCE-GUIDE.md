# OpenAssembly 1.0.17 source guide

## How the two builds fit together

Start with `source/forge120/src/oa/java/dev/industrialoc`. Forge 1.20.1 is the reference for behavior. The Cleanroom layer in `source/forge112/src/dev/industrialoc` implements the corresponding features using the older registry, networking, inventory and graphics APIs. Java names beginning with `func_` or `field_` are mapped Minecraft names. Preserve them on the legacy side.

The original 1.12.2 distribution was reconstructed with Vineflower. Some variable names and compiler-generated structures survive. The legacy build compiles the new and changed classes against `source/forge112/inputs/host.zip`. That non-launchable input contains the unchanged legacy classes and resources. It excludes the classes rebuilt by this release and all four retired guest images. `source/legacy-reference` contains reconstructed source for inspection of those unchanged classes and the companion mods. Treat this as reference material. It is not a clean-room rebuild of every historical class. The 1.20.1 build compiles all its Java sources and only takes resources from the host input. No earlier OpenAssembly release is needed.

## Reading the code

| Area | Entry points and invariants |
| --- | --- |
| Registration | Start at IndustrialOC, Catalogue and OpenAssemblyJei. Hidden registry IDs are reserved for saved worlds. Keep the two lists of retired items synchronized. |
| CPU and storage | CaseWasm manages workers and disk activity. AppDrive maps logical volume numbers. Keep lengths as integers through save and load. A 35,506-byte Quake test save exercises the old signed-short boundary. |
| Media | InstallationCD validates names and separates bundled media from local ISOs. GameMedia carries removable save data. Track the chosen volume and inserted medium across the request, acknowledgement and readback. |
| Software | In source/github/industrial-wasm/guest, cerberus.c dispatches commands. cerberus_apc.h selects package sources, volumes and versions. The k9 directory owns window layout, pointer actions, shortcuts, Explorer and Notepad. |
| Desktop | K9Package supplies the desktop. PrivateDesktop manages child frames. Keep window size, internal game resolution and text scale independent. The task rail represents every running window. |
| Private applications | LocalGames merges launchers with the configured catalog. PlayerAssets and PrivateImport work on the controlling client. GameCompute submits supported draws to OpenCL. PixelGpu covers the software path. Do not include personal media in an APC or a server sync packet. |
| Music | RecordDeck and RecordTracks expose disc metadata. ClientRecordDeck plays the registered client sound. An .mdk describes a track. HOWL is distributed independently in packages/local-apc/player/1.1.apc. |
| Power | The 1.20.1 lea and lex trees contain API and transport code. Legacy class names are under legacy-reference. Preserve long and wide transfers at adapter boundaries. |

## Build order and tests

1. Extract the archive to a short writable path. Use the Windows prerequisites in [the Forge build guide](source/forge120/BUILD.md). Keep the directory layout intact. Set JAVA_HOME to JDK 25 and ASM_CP to a classpath containing ASM core, commons and tree. The Forge output targets Java 17.
2. In source/forge120 run `python build.py ../../releases/1.12.2` with your installed Modrinth Forge profile and the paths described in the guide. On a Git checkout place the current LEA and LEX 1.12.2 JARs in releases/1.12.2 first.
3. For a legacy build use an initialized Cleanroom 0.7.17-alpha installation with its local libraries in the default .cleanroom directory. Point the mods path in compile.py at the matching 1.12.2 profile if it differs. In source/forge112 run `python compile.py` and then `python package.py`. MapClient produces temporary compilation signatures for Forge extensions. None of the Minecraft classpath is redistributed. LinkCheck checks internal references after overlaying the new classes and copying shared assets.
4. Run the guest tests in source/forge120/tests with Python and Wasmtime. Generate the track fixtures with k9_guest.py before the Java DesktopRegression. Legacy tests use `python regress.py`. Campaign and private game tests require the tester’s own local media. See the named logs in regression for exactly what ran.
5. The compiled guest modules in the source tree keep the ordinary Java build offline after mappings and dependencies are cached. For guest changes use WASI SDK 34 and the Python build tools in source/github/industrial-wasm. Set OASM_K9_OUTPUT to source/forge120/src/oa/guest/k9 and run build-cerberus.py. The shared WASI adapter in wasi/ is C code. It supplies no scripting runtime. See rebuild_doom.py, rebuild_quake.py, rebuild_campaigns.py and the upstream notices for optional engine rebuilds. Supply required upstream engine resources locally. The project contains no private game WADs, PAKs or saves.

## Installing independently supplied media

Cerberus is the only stock OS. Old item IDs remain hidden to preserve existing stacks. With an independently obtained compatible image, put the exact file in `config/OpenAssembly/media/` on the machine hosting the world. A server operator can issue the corresponding existing disc via `/give @p industrialoc:openos_lts_cd` and use the optical drive. The same mapping works for an existing item. Use trusted images compatible with the OAsm boot ABI and the 25,000,000-byte external media limit.

| Reserved item ID | Local ISO |
| --- | --- |
| openos_lts_cd | ioc-selene.iso |
| burmese_cd | ioc-burmese.iso |
| lua_cd | ioc-lua551.iso |
| python_cd | ioc-python.iso |

No OS images for those IDs, guest interpreters or update feeds are supplied. Independent images must include any runtime they require. The old optional host diagnostic separately checks the local media folder for lua-ioc.wasm. OpenComputers interoperability scripts use its own interpreter.

## Verification boundaries

Forge was exercised in an isolated 1.20.1 integrated world. Cleanroom was launched into the client with a minimal mod set. Both ran the Java suites with the same guest programs. The two additional guest suites ran once on the shared programs. Dedicated multiplayer, a complete playthrough, all possible mod combinations, externally provided OS installs and cross-version save migration were outside these checks.
