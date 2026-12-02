# OpenAssembly (oASM)

OpenAssembly is a Minecraft 1.12.2 computing mod for Cleanroom. It runs Cerberus, Selene, and Burmese, with programmable peripherals, Ethernet, rack hardware, and the Satellite Internet Relay.

## Install

The [1.0.0 build](releases/1.0.0/) includes the Java 25 OpenAssembly JAR and its Leviathan Energy API dependency. Use a Cleanroom pack and keep one copy of each mod. OpenComputers is optional at runtime.

## Package hub

The [package catalog](packages/index.json) and [installers](packages/installers/) are in `packages/`. OpenAssembly uses this index by default. With a working Satellite Internet Relay connection, run `pkg refresh`, then `pkg install NAME` or `pkg update NAME`. See [package setup](packages/README.md) for alternate feeds.

## Source and builds

- `src/industrialOc/` contains the mod and game assets.
- `src/powerApi/` contains the required power transport interfaces.
- `industrial-wasm/` contains guest OS, native worker, and build sources, plus the [OS guide](industrial-wasm/INDEPENDENT-OS.md) and [peripheral ABI](industrial-wasm/BOOT-ABI.md).

On a fresh Windows checkout, prepare the legacy Forge development workspace under Java 8 with `gradlew.bat setupCiWorkspace`. Then build with `gradlew.bat openAssemblyJava25 -PindustrialOcRuntimeJar=C:/path/to/OpenComputers.jar`. The task uses Python and the Cleanroom Java 25 toolchain. The OpenComputers JAR is needed at compile time for the native framebuffer integration. Set `OASM_JDK25_HOME`, `CLEANROOM_HOME`, and `CURSEFORGE_INSTALL` if the tools are installed outside their standard paths. Guest and worker rebuild prerequisites are in the [guest build guide](industrial-wasm/README.md). Prebuilt guest images in the resources let you rebuild the Java mod without rebuilding the guests first.
