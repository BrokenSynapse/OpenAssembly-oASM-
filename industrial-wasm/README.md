# OpenAssembly standalone runtime

The Windows x64 worker runs in the standalone harness and in the opt-in OpenAssembly case diagnostic. From the de-1.12.2 directory, run:

    python industrial-wasm/verify.py

To rebuild, place WASI SDK 34 (x86_64 Windows), the Lua 5.5.1 source archive and extracted source tree, and wasm3 revision 28ecb9af6d2040e474a70f7cb7f43666740141fb under build/ as named in build.py. Install VS 2019 C Build Tools. Run python industrial-wasm/build.py. The runtime worker and both Lua modules are written to build/industrial-wasm/.

## Execution and persistence

Every virtual core executes in a separate native wasm3 process. The coordinator dispatches all runnable cores before collecting replies, and commits device operations in ascending core order at a logical tick barrier. Each core owns its linear memory. Shared memory is an explicitly addressed device. There is no coherent shared linear memory or WASM threads ABI. Current per-core limits are 16 MiB linear memory, 4096 table elements and one million engine gas units per slice. These are development limits independent of installed Minecraft hardware.

Mnemosyne saves at a suspended barrier. One versioned ZIP contains the worker continuation for every live core plus device state, completed results, tick, pending replies and hashes of the module and boot script. The coordinator closes and flushes a staging file before replacing the previous checkpoint. The current format is pinned to the worker build. Only load trusted local checkpoint files. Quiescing the workers and saving are synchronous operations in this harness.

## Guest hardware ABI

Export industrial_main with no arguments and one i32 result. Import industrial_v1.read(i32) and industrial_v1.submit(i32,i32,i32,i32), both returning i32. Register 0 holds the core number, 1 the lower 32 bits of logical time, 2 the reply-ready bit, and 3 the reply. An accepted request clears ready and suspends execution. Hardware replies arrive on a later slice.

Device 1 exposes 65536 shared words. Operation 0 reads a word and operation 1 atomically adds modulo 2^32 and returns the old word. Device 2 provides 65536 persistent words within the machine. Operation 0 reads and operation 1 exchanges. Device 3 exposes the boot script length (operation 0) and reads up to four bytes at a byte offset, little-endian (operation 1). The supervisor currently faults the machine on invalid requests.

The Lua reactor is built from official Lua sources, including the reference parser, standard libraries and coroutine implementation. Its host profile supplies an empty environment and tick-based clocks. Host files and descriptors are unavailable. Ordinary Lua file access still needs a virtual filesystem adapter. The boot script can issue device operations through industrial_request.

## Display transport model

A point-to-point link carries indexed 8-bit samples. Each receiver has a bounded queue of dirty rows. Writes coalesce by row, refresh drains the byte budget, and repeated writes of identical data generate no traffic. The provisional T4 BorgLink budget of 32768 payload bytes per tick fits the existing monitor dimensions of 320 by 100 at one sample per position. Ordinary links allow 2048. Both endpoints require T4 hardware for BorgLink. This model uses local buffers and does not implement Minecraft packet transport, a GPU driver, palette transfer or a multiplayer performance guarantee.

## Integration status

verify.py exercises two native processes, restore into fresh processes, shared fetch-add, persistent word storage, reference Lua protected calls and coroutines, and framebuffer transfer budgets. No in-game acceptance tests have run for this architecture. Hardware-based quotas, watchdog recovery, interrupts, persistent network drive ownership, compute racks and job permissions, OC peripheral bridging, optical boot, OpenOS adaptation, cross-language toolchain validation and multiplayer testing remain outstanding.


## Forge diagnostic

Install the reobfuscated Industrial-OC JAR on a Windows x64 host. With the case powered down, install a T4 motherboard, CPU A and at least one T4 RAM module. Right-click with paper to select the architecture. Use the normal case power button. Right-click with a clock for the committed guest counter and slice number. Save and quit with the case running, then reopen the world and check that both values advance beyond the previous reading. Repeat with a case outside spawn chunks and any chunk loaders, leaving its chunk long enough to unload before returning.

The case runs an embedded Lua diagnostic on one native core. The guest increments a local variable and submits its value via the shared word device. The host verifies every increment. Each asynchronous epoch ends with a complete worker image and matching device registers. Tile NBT carries only completed epochs. An unfinished epoch at unload can replay from its starting checkpoint. It has no external side effects. The worker process is currently recreated per epoch. This path is intended for functional testing, and still needs profiling and resident-worker scheduling before large deployments.

CaseReloadTest.java runs the actual case runtime with Minecraft compressed NBT in two JVMs. The standalone Python suite exercises the two-core coordinator separately.

optical.py builds an ISO-9660 Rock Ridge image with the native Lua guest, OpenOS tree from the local OC JAR, license and checksum manifest. It reads back and verifies every file. This media build is separate from the case boot diagnostic. An in-game optical controller and installer are still required.

## Case multicore contract

One powered case boots one virtual machine. Installed, supported processors contribute logical cores to that machine. Each core has its own instruction pointer, stacks, interrupt state and scheduling budget. All cores use the same guest physical address space, boot session, device identities and interrupt controller. Firmware boots once on the primary core. A secondary core starts idle and enters guest work at a guest-selected entry point and stack. Adding a processor must not boot another copy of Lua or OpenOS.

A multicore Mnemosyne checkpoint requires one barrier across all cores and device queues. Save shared memory once, each core's continuation separately, and the state of pending operations and synchronization waiters. A valid acceptance test starts work on CPU B, passes it a pointer allocated by CPU A, synchronizes using atomic operations and resumes both cores from a single image while one is waiting. Verify that firmware booted exactly once and that pre-checkpoint device writes were committed exactly once.

The earlier two-process test exercises a mailbox and is separate from the in-case SMP diagnostic described below.


## Two-socket WASM firmware

With a T4 motherboard, compatible CPUs in A and B, and at least 1024 KiB of installed RAM, power down the case. Right-click with paper until chat says "WASM two-core diagnostic selected". Open the case with an empty hand and use the power button. A clock on the case displays committed counters. Paper cycles OpenComputers, WASM Lua diagnostic, WASM two-core diagnostic and back to OpenComputers. The Lua diagnostic retains its own checkpoint.

The SMP worker is one native process. It loads one firmware binary, starts its primary export on A and a secondary entry on B, and runs two native threads. wasm3 requires private execution contexts with their own stacks and decoded module metadata. Both CPU threads map all guest loads and stores to one fixed physical RAM array. The public v1 CPU and device operations, memory limits, and C stack layout are documented in BOOT-ABI.md. The legacy two-core diagnostic still uses its original barrier import. The parent Java code performs no simulated CPU work.

A posts a pointer to a payload into alternating 16-byte descriptors. B dereferences the previous pointer, computes three times the input and writes the result and its own local sequence to the descriptor. A verifies both values before reusing that slot. The threads run independently between barriers. At every committed checkpoint A has dispatched one more job than B has completed. The unprocessed descriptor crosses the checkpoint in physical RAM.

MnemosyneSMP1 contains both interpreter continuations, the common RAM once, and the sequence. The coordinator waits for both cores before serialization. Recreating a worker never runs the firmware entry point again when a continuation exists. The tile publishes a completed image through Minecraft NBT; in-flight speculative work has no external effects. Clock status counts NBT loads separately from native epoch restores.

Build with build-smp.py (requires the pinned wasm3 tree, VS Build Tools and Python wasmtime 51 for WAT assembly), then reobfIndustrialOcJar. Run tests/smp_reload.py for repeated process restores and the negative RAM-corruption test. CaseReloadTest accepts a third argument, smp, to exercise the Forge-side NBT path.

For the world test record A, B, result and restore count, save and quit while powered on, then reopen the world. Restore count must increase and B must advance past its earlier value. At every reading B = A - 1 and result = 3 * B (before 32-bit wrap). The diagnostic currently requires both processors. The Lua and OpenOS paths do not dispatch guest jobs through this firmware.

## Peripheral boot console

With WASM firmware selected, the case discovers an available visible OC text buffer on its network and writes the firmware console to that buffer. The T4 monitor displays the same buffer in-world and in its normal right-click terminal. Attach an OC keyboard to the screen. Enter help, status, pause or resume. OS-level keyboard messages are checked against the bound screen, keyboard source and case user permissions. The SMP firmware displays committed CPU A and B counters, the shared result and Mnemosyne restore count. This is a firmware console, with host-side peripheral handling; general WASM guest GPU and keyboard APIs are separate work.

## Assembly EEPROM

The case contains the system BIOS. Setup executes on the server-side case and draws into the attached monitor framebuffer. The monitor forwards OC keyboard events. The case stores its boot slot and entry in the IndustrialCMOS NBT compound independently of the removable EEPROM and disk. Ctrl+2 makes T4 console text smaller and Ctrl+3 makes it larger. Ctrl+1 opens setup during POST or from the WASM console. The bios command also opens setup. Entering setup stops the current workload. Setup offers a cold boot from EEPROM or direct disk boot even if the EEPROM is damaged. Sneak-right-click the case with redstone dust for a physical reset of BIOS settings. This also stops the workload. Clock tuning and network boot are future work.

### First boot and OpenOS installation

1. Fit the case with a factory Assembly EEPROM, CPU, RAM and a blank HDD. Connect a monitor, keyboard and external optical drive.
2. Insert the Lua Runtime M-Disc. On the monitor, press Ctrl+1, choose Boot optical drive, select the destination HDD by its bay letter and enter `install`. Eject the disc and boot the HDD to use the standalone Lua prompt.
3. For OpenOS LTS, boot the OpenOS LTS M-Disc, select the same Lua HDD and enter `install`. Eject the disc and boot the HDD again.

### Diskless assembly

With an unsigned book and quill in the off hand and the EEPROM in the main hand, sneak-right-click in air to flash assembly from the book. Signed books are supported. Failed assembly leaves the previous bytes intact. For a diskless north-to-south redstone repeater, enter:

    loop:
    IN NORTH
    OUT SOUTH
    WAIT
    JMP loop

Install the flashed chip, remove the drive and power on. Apply a redstone level to the north face of the case and measure the south face. WAIT yields until the next server tick. Direction names are absolute. The accumulator holds the last input. The output is clamped to 0�15. Pausing for setup or powering off clears the outputs. The interpreter enforces a per-slice budget of 2048 instructions and a 4096-byte capacity. Mnemosyne stores the controller PC, accumulator and outputs in tile NBT.

The assembly opcodes are CORES, IF_DUAL label, BOOT DISK, BOOT LUA, BOOT SMP, IN side, OUT side, JMP label, WAIT and HALT. BOOT LUA/SMP retain compatibility with the old flashed diagnostics. The factory chip does not use these legacy branches.

For native boot testing, use the oASM Boot & Recovery Test Disc with a spare HDD. Its two boot entries are IndustrialOS and RAM recovery.

BootAssemblyTest exercises installation on a Minecraft drive ItemStack, preservation of the same disk NBT and EEPROM bytes across four boots, the native guest results in both socket configurations, and the flash-to-execution path with simulated redstone ports. It does not simulate Minecraft chunk neighbor notifications or render the monitor.

### Checkpoint and disk commit semantics

Eris serializes Lua VM state. VM serialization alone provides no transaction for effects outside the VM. Mnemosyne also coordinates the disk guest's execution checkpoint with a defined set of virtual devices. HDD reads in an epoch observe earlier staged writes; terminal output and the input-consumption cursor are staged alongside them. The server thread publishes the completed epoch and marks the case dirty. An interrupted epoch can replay from the last published checkpoint.

The three states are **staged** (visible to subsequent guest requests after the device barrier), **committed** (applied in order to server memory, with the case marked dirty), and **persisted** (recorded by a successful world save). The installed HDD item stores its raw bytes in IndustrialBlockData inside Hardware.Items in the case tile NBT. DiskCheckpoint is saved in that same compound. oASM publishes a complete epoch at a time and relies on Minecraft for chunk storage and recovery. It does not guarantee failure-atomic region-file updates after abrupt host power loss.

The disk ABI exposes capacity, read and write. There is no guest flush, sync, barrier or fsync operation. Publication is an in-memory commit. Minecraft subsequently serializes the checkpoint and installed drive in the case tile during world saving. A server or host crash can lose published epochs newer than the last successful save. There is no guest acknowledgement of a host filesystem flush.

This guarantee covers the implemented disk and console bus. Redstone transitions, inventory transfers and outbound network messages are external effects. A future adapter must document its delivery semantics; staging until commit alone cannot prevent duplicate delivery across a crash and replay. Exactly-once claims require a recovery protocol with the recipient or a durable idempotency mechanism.

### Lua M-Disc and OpenOS floppy

Boot the **Lua 5.5.1 M-Disc** (industrialoc:lua_cd) in the native case BIOS, select a blank HDD by bay letter, then enter `install`. Eject the disc and boot partition 1.

For OpenOS on the native WASM case, install the current Lua runtime on a blank HDD, boot it through the Assembly EEPROM and attach a stocked OC floppy drive. At the standalone prompt run `install("openos")`. The guest checks the mounted files, appends them to the HDD data partition, and cold boots /init.lua through the same Lua runtime. Eject the floppy after the completion message. Use BIOS boot selected disk directly for the cold boot. Previously installed runtime binaries need updating; the tested provisioning path uses a fresh HDD. Existing optical items from the earlier test build retain their registry ID and can use an existing external openos.iso in the server media directory.

The Lua disc starts the reference Lua interpreter and a guest REPL without running OpenOS init. Its installer also allocates a type DB program partition. Program records are appended using the disk ABI, with the length published after the payload. Reinstallation of a program appends a new version; space reclamation is not implemented. The runtime carries a read-only catalog of program and library sources from the bundled OpenOS distribution. At `lua>`, `install("address")` copies the stock program to the writable partition, and `run("address")` runs it. Supply a second argument with Lua source to install your own program. If a name is absent from the catalog, the installer accepts source lines ending with a lone period. Installed program modules can also be loaded with require.

The standalone compatibility profile exposes the implemented console, filesystem, event and computer operations. Programs that require the OpenOS process environment or unsupported OC peripheral operations need additional support. The address example returns the compatibility profile's virtual computer address. LuaDiscTest verifies this stock program across a cold boot. OpenOSBootTest covers the historical optical test image.

The disk guest exposes removable media through device 10 (mounted OC floppy) and 11 (native optical tray). In the Lua prompt, `ioc.floppy.writable()`, `ioc.floppy.write("note.txt","hello")`, `ioc.floppy.list()` and `ioc.floppy.read("note.txt")` access a writable floppy. Use `ioc.floppy.refresh()` after another computer modifies the mounted disk. `ioc.mdisc.space()` returns logical free, remaining recordable and maximum bytes. `ioc.mdisc.record(imageString)`, `ioc.mdisc.clear()`, `ioc.mdisc.open()` and `ioc.mdisc.close()` submit operations to the drive. `ioc.mdisc.tray()` returns 0 for no drive, 1 for closed, 2 for open. OpenOS applications can use the same global ioc table. Direct physical interaction remains available.

This build still loads OC classes for case networking, the monitor and keyboard and declares OC as a required Forge dependency. A native-only Forge installation is not yet supported. The tested install uses stock OpenOS files through the OC filesystem API in a case-runtime harness; an in-world cabled floppy and T4 test is pending.
