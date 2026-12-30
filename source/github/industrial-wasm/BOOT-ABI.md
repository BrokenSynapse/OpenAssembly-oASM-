# oASM boot and media ABI

The case owns POST, CMOS and device enumeration. Distributions own their installer, disk layout, filesystem and operating system. A new distribution must be bootable without adding OS names, hashes, expected computation results or file-copy policies to the mod.

## Boot media

* Optical firmware reads the primary ISO-9660 root directory and launches the root file BOOT.BIN;1 as WebAssembly. The distribution can replace this executable. The supplied installer interprets CATALOG.BIN;1; neither its filename nor its record format is required by BIOS.
* The bundled guest installer writes a 512-byte MBR with signature 55 AA and up to four primary partitions of type DA. Start LBA and length use the standard little-endian MBR fields. Each partition is a POSIX ustar volume containing the regular file boot.wasm. The guest constructs the partition table, archive metadata, checksum and payload; Java supplies bounded disk and CD access. This combination is an oASM boot convention built from existing formats. Other guest-managed filesystems may occupy other regions of the disk.
* The BIOS walks the archive, checks the header checksum and partition bounds, and loads boot.wasm. It displays its archive owner field as a label when present. Previous IndustrialSystemPartition0/1 NBT images are still readable.
* For external media, place a locally supplied ISO under the server's config/OpenAssembly/media/ directory. The optical item NBT string IndustrialMedia selects its basename (letters, numbers, underscore or hyphen, up to 48 characters, excluding extension). All M-Disc images are limited to 4,700,000 bytes, including ISO headers and padding. For example, with outside.iso installed, use /give @p industrialoc:install_cd 1 0 {IndustrialMedia:"outside"}. Insert the custom disc in the connected external optical drive, open BIOS and choose Boot optical drive.

## Disk guest ABI v1

Export industrial_main() -> i32. Optionally provide industrial_secondary() -> i32 to accept work on another logical processor. The portable guest uses the sandboxed native worker, metered slices and continuation checkpoints. Returning halts the guest with its exit value. Imports industrial_v1.read and industrial_v1.submit follow guest/industrial.h. Device 8 supports socket count (operation 0), console character output (1, ASCII in address), and nonblocking console character input (2, zero for no key). Device 9 supports disk capacity in bytes (0), reading a little-endian word (1, aligned byte offset), and writing a word (2, aligned byte offset, value). Addresses are checked against the 16 MiB native drive. The case commits staged disk changes and the completed execution slice on the server thread. Device 8 operation 3 starts the secondary entry exactly once and returns one on success, zero if unavailable or already started. Operation 4 reports the calling logical CPU (A=0, B=1). The SDK exposes ioc_cpu_count(), ioc_cpu_start() and ioc_cpu_id(). A guest with a secondary entry boots on either one or two processors. On one processor use the primary path. Only the guest requests dispatch; a populated socket begins idle. Both contexts use the same device bus, terminal and HDD.

The multicore implementation currently supports one fixed linear memory within the hardware memory budget, per-core scalar globals and initialized data, with no start section or function tables. Code and physical memory are shared; mutable Wasm globals are CPU-local. The C toolchain must export __stack_pointer when using a shadow stack and reserve the upper half of memory for CPU B. A's initial stack pointer must fit in the lower half. Use disjoint ownership of mutable memory between synchronization points. General concurrent Wasm atomics and POSIX threads are not supported. The case currently has two sockets. Instruction fuel bounds the execution of compute-bound guests. Host device operations commit at slice boundaries in CPU-number order.

Mnemosyne v3 saves physical RAM once, the online and halted state, each core's device reply and continuation, guest input, and terminal output. Staged HDD writes and the epoch commit run on the server thread. Existing v1/v2 group images remain readable. The optical bootstrap remains command-oriented; OS execution continues across slices independently of keyboard input.

## Optical bootstrap guest

The v1 optical runner invokes industrial_main for each terminal line. Its bounded device-7 calls include command byte (0), populated-bay mask (2), selected bay (3), read little-endian CD word at byte offset (4), write HDD word (5, destination byte offset and value), transfer 512 bytes from CD to HDD (6, source and destination offsets), select a bay for subsequent commands (8), emit a console character (9), test whether the selected medium already contains native data (10), and read HDD word (11). HDD writes require an explicitly selected, still-present target. They commit together on successful guest return. A failed or interrupted invocation discards the staging buffer. The bundled guest declines to overwrite a populated native volume. Optical media are read-only. This bootstrap interface is command-oriented; it is not a general persistent optical OS session.

## Reproducible distribution test

Compile tests/outside.c with WASI clang using -I guest -O2 -nostdlib -Wl,--no-entry -Wl,--export=industrial_main. Run build-install-cd.py --image OutsideOS=outside.wasm --output outside.iso with pycdlib available. --image may be repeated up to four times. The builder runs the supplied installer build and packs the input executables into its catalog. BootAssemblyTest accepts the external ISO path. It executes the actual guest installer, inspects the resulting disk through the BIOS reader, boots the foreign image, checks terminal output OK and exit status 42, and verifies a persisted raw HDD write. No code or data from outside.c is embedded in the mod.

### M-Disc accounting

The external cdrom component exposes `space()` returning logical free bytes, remaining recordable bytes and total bytes, respectively. An empty tray returns nil and a reason. For a running optical guest, device 7 operations 12, 13 and 14 return those same byte counts. Logical free space is total capacity minus the length of the currently visible image. Recordable capacity is total capacity minus all bytes ever burned on that physical item. Clearing hides the image and preserves the latter count. Only an empty session can receive another image. ISO filesystem overhead counts toward the image size.

Insert an M-Disc into the external drive, then use a recorded master on its front to copy the entire image. Sneak-use paper on the front to clear the visible session. An empty hand ejects the disc. Each recorded item's NBT stores its counters and a content hash. Include `config/OpenAssembly/media/recordings` when backing up or transferring these discs with a world.

### Disk-guest removable media

Operations use industrial_v1.submit and the existing completion registers. Device 10 describes the first mounted OC floppy in stable network-address order. Operation 0 returns its serialized byte length, 1 its change token, 2 conditionally copies the complete volume and a zero terminator into the HDD at an aligned byte offset with the token as the value argument, 3 reports writability, 7 reads a little-endian word at a byte offset, and 8 requests a rescan. File entries consist of a little-endian 32-bit payload length, a 16-bit UTF-8 path length, the path, a 32-bit file length and the bytes, padded to four bytes. Operation 4 stages a file creation or replacement using an HDD byte offset and packet length. Its packet consists of a 16-bit path length, a relative UTF-8 path, and the file data. The parent directory must exist. Floppy images and transfers are bounded to 1 MiB. Writes honor the mounted filesystem's read-only flag.

Device 11 operations 0 through 3 report presence of readable or blank media in a closed tray, logical free bytes, recordable bytes and maximum capacity. Operation 4 stages a recording from HDD offset and length, 5 clears the live session, 7 reads a little-endian word, 8 opens the tray, 9 closes it and 10 reports tray state. The closest directly adjacent drive in facing iteration order takes priority over a network-connected drive. Both processor paths implement these register operations. Baseline disk guests additionally have a 1024-byte read transfer (operation 15 on device 9 or 10, byte offset and guest memory destination, returning the number of bytes copied).

For a queued external operation the immediate reply is 1 for accepted or 0 for refused. Poll operation 6 for completion: zero while pending, 1 on success, negative signed status on failure. The drive and floppy share one command slot and completion register; guest cores must serialize consumers. Mutations run on the server thread when collecting the completed epoch and recheck the target. External media updates and case checkpoints have separate storage lifecycles; crash replay can redeliver operations. They have no cross-device durability barrier.

### Simulation and CPU clocks

The native disk architectures sample Minecraft total world time at dispatch. Registers 4/5 expose the low/high words of the 64-bit system tick. Registers 6/7 expose the powered uptime tick of this computer. Both use 20 ticks per simulated second. Uptime pauses while the machine is suspended, and Mnemosyne saves it in case NBT. Stock CPU speed, socket count and overclock settings do not advance either clock. Existing Lua disk images receive their 800 Hz uptime representation through baseline register 1. Baseline WASI clock_time_get now derives time from powered ticks. The SMP execution barrier counter stays available in its original register 1.

Forge configuration option clock.tier4FuelPerTick in OpenAssembly.cfg sets the stock Tier 4 core budget (default 768,000,000 wasm3 gas units). Tiers 1 through 4 receive one to four quarters of this budget. CMOS stores a per-case multiplier: 0.5x, 1x, 1.5x or 2x. Select CPU clock multiplier in BIOS; use Left/Right to change. Reset defaults selects 1x. Each installed processor is budgeted at its own tier. The scheduler permits at most one dispatch per server tick per machine; unused fuel expires, and a busy host, IO barrier, asynchronous dispatch or watchdog can limit throughput. These budgets describe emulator work, not physical MHz. Legacy fixed-sequence diagnostic firmware retains its existing scheduling. Voltage, heat, and overclock instability are not modeled.

The baseline disk worker keeps its validated module and live continuation between dispatches. Every published epoch still carries a complete checkpoint. Suspending, changing boot images or unloading discards the live process; restored execution starts from the published image.

Console device 8 operation 9 polls input. Zero denotes an empty queue. Values through 65535 are a consumed key code, as with operation 2. A larger value is 65536 plus the length of the next ASCII clipboard run (printable characters and LF). The run remains queued for operation 2 to read. Legacy guests may continue using operation 2 for every character. The Lua guest delivers a run as one OpenOS clipboard event.

### Interactive console and Lua guest

The Lua M-Disc guest supports editable input, a visible caret, and the last 64 submitted Lua prompt lines. OpenOS uses its own line editor and history. On the oASM console the navigation codes are 2 (left), 6 (right), 16 (up), and 14 (down). The Lua compatibility driver translates these to OC keyboard scan codes 203, 205, 200, and 208. Console poll 9 with argument 1 permits idle suspension on an empty poll. Operation 13 polls raw serial input with idle suspension. Operation 10 truncates up to the requested number of characters from the current serial line. Operation 11 sets the serial caret to one plus its distance from the end (zero hides it). Operation 12 sets the visible text-cell caret by zero-based index (negative hides it). Input display can publish a completed epoch at world tick end without dispatching an additional slice.

The Lua interpreter sources match the local 5.5.1 release archive. oASM links its WASI shims and guest driver code separately. Against the installed OpenOS 1.8.9 floppy, 125 of 127 Lua files compiled directly. The oASM load adapter handled generic-for variable assignments in the remaining two files, /bin/man.lua and /lib/package.lua. All 127 compiled with the adapter. This checks syntax only. The legacy globals bit32, unpack, loadstring, and setfenv were absent in the tested OpenOS shell.

The baseline worker exposes its linear-memory limit in register 8. A freshly launched worker receives the installed addressable RAM from the machine. On catalog boards, enabled slots are grouped by socket. Each bank is limited by its installed CPU's share of the catalog memory maximum. The guest's own declared maximum can still restrict growth. The 16 MiB fallback applies to standalone workers with no machine environment. Page checkpoints separate RAM from the metadata buffer. The Lua guest reserves its static image and stack through __heap_base and an additional 64 KiB for runtime overhead. Its allocator enforces the remaining Lua heap quota. computer.totalMemory() reports that quota and computer.freeMemory() subtracts live Lua allocation sizes. Fragmentation and WASI allocations can still cause an allocation to fail earlier.

Native disk checkpoints carry the boot drive UUID. Swapping to a different identified drive discards the in-flight epoch and boots the selected entry on the replacement. A missing or unbootable replacement returns the case to BIOS. Older saves initially associate the checkpoint with the co-saved HDD. An exact NBT clone retains its source UUID. EditorReloadTest checks draft/history navigation, insertion-point restore, numbered output across a simulated unload, and replacement-drive cold boot. These tests exercise the case and worker in a harness.

### Distribution upgrades

The Lua Runtime M-Disc accepts a drive letter followed by `upgrade` for an existing Lua HDD. Use `install` for blank media. Boot the upgraded HDD from BIOS after completion. The guest recognizes the standard two-partition Lua installer layout, validates the boot archive and compares numeric release versions. Equal versions allow a keyboard or driver refresh. A larger image can move the recorded data sectors backward through the copy loop to a higher starting LBA, retaining their contents. The staging buffer is committed only after guest success and a server-side check of the target drive and its pre-operation contents. Insufficient space, unsupported layouts and older runtime versions are refused. New source releases can be built with `build-openos.py OC_JAR --lua-src PATH_TO_RELEASE_SRC`; the catalog and guest banner take their versions from Lua headers. Each new interpreter and its WASI bridge still need a compatibility build and guest tests before distribution.

The Selene M-Disc installs onto a selected blank HDD. It uses the standard boot archive and a separate append journal. The firmware loads Selene's Lua 5.5.1 kernel directly. The journal retains file offsets in memory and loads file bodies on demand. Select a new drive when moving from LTS. Existing LTS drives remain bootable with their original contents.

Optical device 7 operation 15 reads the recorded extent of the target HDD in bytes. Operation 16 copies one 512-byte sector from a disk offset to another disk offset in the transaction. Operation 17 compares 512 bytes at an HDD offset with 512 bytes at a disc offset. Sparse HDD bytes read as zero. All offsets are in bytes.

## Peripheral bus (device 12)

Any WASM guest can enumerate devices, enumerate an address's methods and invoke a method by name. The reference C transport is in `guest/peripheral.h`. The Lua component library uses the same bus. Addresses are opaque to the guest. Native adapter endpoints use dimension, position and type, plus a UUID saved on the target tile when available. The first discovery on an older world assigns this identity. Replacing a tile changes its address. Providers for blocks without a tile retain location-based addressing. OC network components retain their OC addresses. A device connected through two different routes can have two addresses.

Allocate a per-core request with operation 0 (byte length), write 32-bit little-endian words at byte offsets using operation 1, submit with operation 2, poll the result length with operation 3 and read result words using operation 4. See the C header for exact register arguments. Inside the packet, lengths and numbers are big-endian. Requests start with byte 0 (list), 1 (methods followed by address) or 2 (invoke followed by address, method, byte argument count, then values). Addresses and names have a two-byte byte length. Value tags 0 through 6 denote nil, false, true, signed i64, IEEE double, length-prefixed bytes, and a table with a two-byte pair count. Success is byte 1, a byte result count, then values. Errors are byte 0 and a length-prefixed message. The limit is 32768 bytes per packet.

When CC:Tweaked 1.89.2 is present, the case and contiguous oASM peripheral adapters query its sided peripheral providers. Synchronous methods such as speaker playNote and playSound use the same guest discovery and invocation API as native and OC peripherals. Synchronous calls attach, execute on the server thread at epoch commit and detach. Asynchronous calls retain an attachment until their correlated completion, timeout or unload. Streaming, filesystem mounts, unsolicited modem events and suspended Java callback stacks remain unsupported. Audio output and other external effects may be repeated after a crash and replay.

### Redstone I/O

Connect a Peripheral Cable to either of the two sockets on the south face of Redstone I/O, or place the block beside an oASM case or a connected Peripheral Adapter. Discover it as `redstone_io`. Cerberus uses the device-12 transport above, Selene uses `selene.components`, and Burmese uses its `component.Bus` wrapper. All three use the same methods:

| Method | Result |
| --- | --- |
| `getInput(side)` | Current incoming vanilla redstone strength, 0–15. |
| `getOutput(side)` | Programmed output strength, 0–15. |
| `setOutput(side, strength)` | Sets and returns the new output. It persists across world saves. |
| `getInputEventCursor()` | Current event cursor. Save this before waiting for new changes. |
| `pollInputEvent(cursor)` | Returns the cursor alone if caught up. Otherwise returns the next cursor, `redstone_changed`, side name, old strength, new strength, and the number of events skipped due to overflow. |

Sides are world-facing names `down`, `up`, `north`, `south`, `west`, and `east`, or indices 0–5 in that order. Each program holds its own cursor. Pass the returned cursor into the next poll. The block records the last 64 observed transitions, including changes that occur between polls.

### Panel I/O and gauges

Flat panels and angled consoles are single blocks. They come in mixed (two sliders and eight buttons), slider (four sliders), and switch (eight latching switches) presets. All variants expose `panel_io`. `setLayout(layout)` switches the layout to `mixed`, `sliders`, `switches`, or `lights` (eight programmable RGB lamps). Each block has a programmable status line. Right-click the slider track to set its value. All control and lamp indices start at 1.

Flat panels have two Peripheral Cable sockets below the controls so they stay reachable when wall-mounted. Consoles put both on the rear. Each gauge assembly, including a single gauge block, has one pair centered on the rear. The second socket can continue the cable to the next device.

- `getLayout()` returns the module, button, lever, slider, and light counts. `getControl(kind, index)` reads a `button`, `lever`, or `slider`.
- `setLight(index, rgb)` programs a packed `0xRRGGBB` color. Zero turns the light off. `getLight(index)` returns its setting.
- `setText(module, text)` and `getText(module)` manage a status line up to 24 characters long.
- `setControlLabel(kind, index, label)` and `getControlLabel(kind, index)` manage each control's white nameplate. Control types are `button`, `lever`, `slider`, and `light`.
- `getEventCursor()` and `pollEvent(cursor)` use an independent cursor per program. With an event, the result is the next cursor, `panel_changed`, control type, index, old value, new value, and number of events skipped due to overflow. Otherwise the result is just the cursor. Both button press and release are recorded.

Analog gauges and bar gauges expose `analog_gauge` and `bar_gauge`. Both support `setRange(min, max)`, `setValue(value)`, `setReading(min, max, value)`, `setLabel(label, unit)`, `setColor(rgb)`, `getReading()`, `getLayout()`, and `clear()`. Numbers appear once a program sets a range. Use `setReading` to update limits and value together. The numeric readout shows the actual value. The pointer or bar stops at the scale limits if the value goes outside the range.

Build a 2×2 or 3×3 square of same-facing analog blocks in the plane of the display to form one circular dial. Minimum starts on the left. `setSweep("right")` starts it on the right and makes it sweep counter-clockwise with increasing values. Use `setAngles(start, finish)` for a custom arc. Zero degrees is down, 90 is left, 180 is up, and 270 is right. The order of the angles controls the direction, and the span may be at most 360 degrees.

`setNeedleColor(rgb)` on a dial and `setBarColor(rgb)` on a bar are aliases of `setColor(rgb)`. Both gauges also support `setTextColor(rgb)`, `setTickColor(rgb)`, and `getStyle()`. Colors are packed `0xRRGGBB`.

Connect same-facing bar gauges in a straight horizontal or vertical line, up to 32 blocks, for a single continuous scale. A single bar can be rotated through `setOrientation("horizontal")` or `setOrientation("vertical")`. Configure the instrument after assembly. The bottom-left block, viewed from the face, owns the settings and supplies the peripheral address for the whole assembly.

To test from the OpenOS Lua interpreter, place a CC speaker beside the case or an oASM Peripheral Adapter connected to the case, then run:

```lua
local c=require("component"); local a=assert(c.list("speaker")(), "No speaker visible"); print(c.invoke(a,"playNote","harp",1,12))
```

### Replay, batching and CC completion

Workers stage requests. The server admits both cores together, then commits in core order. The checkpoint contains replies before either core consumes them. Admission costs one unit for discovery, method metadata or polling, and four for an invocation. A batch costs four per member. The limits are 32 units per case and 128 per Minecraft server tick. Exhaustion defers the entire epoch. A slow individual third-party callback can still overrun a tick.

Request 3 plus address returns method-to-policy mappings. The policy is fixed for a particular provider implementation and method. The four native Forge Energy queries and the native DE flux gate low/high getters are reads. Setting either native gate limit is an idempotent set. Unreviewed implementations, transfers and speaker notes are at-least-once. Two similarly named methods from different providers can have different classifications. A repeated read can observe a newer value. A saved reply is replayed verbatim.

Request 4 accepts a byte count (1 to 4), followed by that many two-byte-length-prefixed invoke packets. Each member resolves its address when executed. Replies are returned in order as separately encoded success/error byte strings, with a 7900-byte per-member limit. Batches may partially succeed. A result encoding error can occur after an effect. Lua exposes this as `component.invokeBatch({{address,method,...},...})`.

Request 5 takes address, method and expected event name as length-prefixed strings, a u16 timeout (1 to 4096 committed guest epochs), a byte argument count and tagged arguments. It returns a positive i64 token. Request 6 takes the i64 token and returns pending, completed plus an encoded result, interrupted/outcome unknown, or timeout/outcome unknown. Polling consumes a terminal result. Each case supports eight uncollected tokens. Lua exposes `component.invokeAsync(address,method,event,epochs,...)` and `component.pollCompletion(token)`.

The CC bridge matches the requested event to the attachment and the operation ID in the event's first argument. The method must return that ID or submit a single CC main-thread task for a task_complete event. A task_complete result contains the CC task ID, success flag and any returned values. Correlated events can arrive later. Missing events expire on guest epoch count. On restore, a recorded completion survives. An outstanding token without a recorded completion resolves as interrupted with unknown outcome. Late callbacks are discarded. A method that suspends its Java stack with pullEvent/yield, including an unsupported turtle workflow, cannot be resumed by this bridge. Unsupported live objects never become Java handles in guest memory.

Case and target chunks save independently. If the target saves first, restoring an earlier case can repeat an external effect. If the case saves first, it can retain a successful reply for a target change that was lost. Tokens bound waiting and suppress late delivery. They do not provide exactly-once world mutation. Guest code should reconcile uncertain transfers with the target before retrying.

### Foreground WASM applications

Burmese and Cerberus accept an HDD path ending in `.wasm` at the shell prompt. Both distributions include `/bin/true.wasm` and `/bin/false.wasm` for testing exit statuses 0 and 1. Applications export `industrial_main() -> i32` and use the baseline disk guest ABI. A foreground application has its own memory and console view, and accesses the mounted hardware through the regular bus. On return the caller regains its console and receives the status. Child processes can write the same HDD.

On a baseline disk guest, device 14 operation 0 takes the raw HDD byte offset and byte length of a contiguous WASM module. The request suspends the caller. The host validates the range, checkpoints the parent, and dispatches the child under the machine's metered single-core worker. The implementation allows one child, up to 1 MiB. A trap, invalid executable, or nested launch returns -1. The machine saves the suspended parent and its executable along with the active child on world save. This first ABI has no argument vector or inherited shell streams.

### Shell streams and files

Both shells support text pipes and input and output redirection for built-in text commands. Cerberus buffers up to 64 KiB per stage and Burmese up to 256 Ki characters. Output redirection creates a new file. The filesystem rejects an occupied destination. Rename and unlink operate on regular files. Removal preserves the archive extent and existing open readers; it does not compact the disk. Members with multiple system overlays cannot be renamed or removed by these commands.

The shells can run `pastebin get ID FILE` through a reachable Satellite Internet Relay. The relay accepts raw Pastebin HTTPS URLs. Downloads have a 1 MiB maximum and publish the destination after EOF. Cerberus also accepts `install d stitch` with the Stitch disc inserted. Its adapter verifies the packaged WASM key handler against the version compiled into the guest and stores it on the HDD. The installed editor activates at boot. Use `stitch --stock` to switch editors for the session.

### Native jobs and logical CPU assignment

OpenOS LTS, Burmese, Cerberus, and DevKit accept `bg [-j CPU] COMMAND` and `fg [-j CPU] COMMAND`. Both launch an independent task. The foreground form moves keyboard and display focus to it. Ctrl+Left and Ctrl+Right cycle through the main terminal and live jobs. Ctrl+T selects the main terminal. Ctrl+C on a job terminates it and its subordinate tasks and restores the main terminal. Previously committed disk writes and peripheral effects persist.

A native worker starts with a checkpoint of its caller, including the guest language environment, then runs in a separate address space. Logical CPU indices start at zero. Automatic placement chooses a least-occupied lane. Runnable jobs sharing a simulated physical core share its execution budget. The host's bounded worker pool executes the metered slices. The OS images do not automatically parallelize serial scripts.

C programs use `ioc_task_fork(foreground, lane)`, `ioc_task_finish(result)`, and `ioc_task_join(id)` from the guest SDK. In Lua, `require("tasks").start(function, foreground, lane)` starts work and `require("tasks").join(id)` retrieves the integer result. In Burmese use `tasks.start(function, *args, lane=n)` and `tasks.join(id)`. A worker can spawn subordinate work. These interfaces exchange a 32-bit result; interpreter objects are private to each task.

Device 8 operation 44 forks at a committed epoch. Address selects foreground (1) or background (0). Value selects automatic placement (0) or logical CPU index plus one. The caller receives the job ID, the worker receives zero, and a rejected request returns -1. Operation 45 exits with the address as result. Operation 46 checks an ID (0 running, 1 completed, -1 unknown). Operation 47 consumes its result. The shell retains up to 128 uncollected results per machine. Signal termination returns 130.


OpenOS LTS automatically distributes sufficiently wide directory summaries (du -s)
among guest tasks. Burmese, Cerberus, and DevKit distribute large disk-usage index
scans. The caller handles one partition, joins the others, and reports one total.
Single-lane systems and small scans use the local path. The scheduler prefers a
less occupied physical core before placing work on another SMT lane. The server
setting clock.hostWorkerThreads sets the global host execution limit at startup.

### Optional disk staging

Cerberus probes device 9 with operation 22 and arguments (0, 2). A reply of
`0x53544731` advertises a private sequential write cache. Other replies select
the ordinary block writer. Probing leaves the current logical drive selected.

Operation 23 takes an absolute disk byte offset and a guest pointer. It transfers
one 32 KiB page and returns 32768 on success. Pages must be consecutive, up to
1 MiB total. The controller charges disk time and records drive activity as the
pages arrive. The guest checkpoint retains these pages separately from the disk.

Operation 24 takes the first byte offset and exact staged byte count. It consumes
the cache and returns the bytes published into an already allocated extent, or
zero on failure. Arguments (0, 0) discard the cache. APC checks the part size
and checksum before reserving disk space and publishing the pages. It writes
any remaining bytes and the archive header using the existing block interface.
