# oASM operating systems

Select the optical drive in BIOS, choose the destination HDD by its bay letter,
and enter `install`. Select the installed drive in BIOS to start the OS. Each
primary OS has its own boot image and accepts a blank drive. Preserve the old
drive when moving from OpenOS LTS or from the two-disc Burmese installation.
OpenOS Classic remains available through its legacy optical image.

| OS | Native environment | Starting points |
| --- | --- | --- |
| Selene 1.0.0 | Lua 5.5.1 | `help`, `devices`, `files`, `run FILE`, or enter a Lua expression directly |
| Burmese | CPython 3.15.2 | `python`, `components`, `ls`, `fastfetch` |
| Cerberus | C compiled to wasm32 | `help`, `components`, `methods`, `invoke`, or execute a `.wasm` file |

Each primary shell shows colors and completion as you type. Press Tab to
accept a completion. Press Tab again to cycle matching commands or package IDs.
Use Up or Down to recall input. Burmese also provides
Python namespace completion in its interactive Python console. Run `fastfetch`
for the OS-specific hardware and runtime display.

Selene applications can call `selene.components.list()` and
`selene.components.invoke(address, method, ...)`, use `selene.read` and
`selene.write` on its flat journal volume, and access GPU registers through
`selene.graphics(op, address, value)`. `selene.poll` and `selene.wait` read the
platform input queue. `selene.yield()` yields to the next simulation epoch.
Keep frequently rewritten data small. The journal currently has no compactor.

All three systems use the Satellite Internet Relay (SIR) for packages and Pastebin.
Place the SIR on top of a solid block with clearance for its mast and dish. Use a
Patch Cable on the rear Ethernet jack on the dish head and connect it directly to the
computer or through a powered rack Ethernet Switch. Each cable span can
reach up to 16 blocks. A missing dish panel, unloaded equipment, a cut cable,
or an unpowered switch interrupts the path. On packs with OpenComputers,
its server HTTP settings and address filters still apply.

The default feed is the OpenAssembly GitHub repository's `packages/index.json`.
To use another feed, set `network.githubPackageIndex` in the OpenAssembly Forge config
to a public `https://raw.githubusercontent.com/OWNER/REPO/REF/index.json` URL, then restart.
The GitHub index uses `installers.<os>.file` paths relative to the index.
Host Cerberus installers as `.wasm`, Selene as `.lua`, and Burmese as `.py`.
Existing OS disks keep using `pkg refresh`, `pkg install NAME`, and
`pkg update NAME`. Raw requests for other files are limited to the configured
repository and ref. Leaving the setting blank uses the legacy Pastebin index.

The stock shells also provide OS-specific package commands. Package names may
be quoted. `help` lists the command, and `help apc`, `help spi`, or `help pip`
shows its options on the corresponding OS.

| OS | Install | Update | Refresh catalog | List catalog | Command help |
| --- | --- | --- | --- | --- | --- |
| Cerberus, one drive | `apc -i NAME` | `apc -if NAME` | `apc -y` | `apc -li` | `apc --help` |
| Cerberus, multiple drives | `apc -i /2/ NAME` | `apc -if /2/ NAME` | `apc -y` | `apc -li` | `apc --help` |
| Burmese | `pip install "NAME"` | `pip install --upgrade "NAME"` | `pip refresh` | `pip list` | `pip --help` |
| Selene | `spi -a "NAME"` | `spi -u "NAME"` | `spi -r` | `spi -l` | `spi --help` |

Cerberus counts logical drives. A single RAID volume counts as one drive.
Use `apc -yu` to update all packages on a one-drive machine. With multiple
drives, choose a target such as `apc -yu /2/`. Run `apc --drives` to list
the available numbers. Tab cycles drive numbers when a target is required
and suggests names from the cached catalog in the package position.

The three commands share the oASM package hub and use the existing `pkg`
installation behavior. To add the new shell commands to an existing disk,
insert the updated disc for that OS and run `upgrade` from its prompt.

## Build and verification

Use the local WASI SDK and `pycdlib` to run `build-selene.py`,
`build-cerberus.py`, then `wasi/build.py` and
`wasi/disk.py`. The Burmese BD image includes its Python runtime
and standard library. The Cleanroom Java 25 build packages all three images
from the resource source tree. Startup, editor input, persistent disk writes
and the download protocol can be exercised with `IndependentGuestTest`. The
download test uses a local peripheral fixture and does not make an external
HTTP request. This harness measures fixture start-to-prompt time and the
published WebAssembly linear memory size. The latter includes stack and
runtime pages.

The existing oASM task and GPU interfaces remain available subject to the
hardware ABI. The test does not establish real-server latency, reactor
performance, or world-save recovery.

| Guest | Installed RAM in fixture | Idle WASM linear memory | Start to prompt |
| --- | ---: | ---: | ---: |
| Selene | 512 KiB | 256 KiB | 473 ms |
| Cerberus | 1 MiB | 448 KiB | 612 ms |
| Burmese | 8 MiB | 6,272 KiB | 4,343 ms |

These are individual harness runs on a local development machine. Installed
RAM in the table is the smallest configuration exercised by this test matrix.
The test also exercises native program execution and checks that the installer
refuses an occupied target. Live Pastebin and in-world performance require
separate validation.

On a pixel-addressable display, fastfetch prints a Neofetch-style report
inline with the high-resolution ASCII art on the left. The artwork scrolls
with the output and the shell immediately accepts the next command.
The --text switch selects the character-cell report. Displays without a
native graphics route use that report automatically. Kernel identifies
the guest runtime, and DE: None identifies the terminal-only environment.

Use `pastebin run ID` to execute a paste without creating a copy in
the guest filesystem. Selene runs Lua source, Burmese runs Python
source, and Cerberus accepts standard Base64 text for an oASM-compatible
WASM executable. Line-wrapped Base64 is accepted. Files the installer
creates use ordinary guest storage and survive a cold boot. Use
`pastebin get ID FILE` when you want a local copy of the paste.

## Stock package repository

Cerberus, Selene, and Burmese ship with the same `pkg` commands. The
Satellite Internet Relay serves the OS-specific entries from the shared
Pastebin index `Nmm6eix0`.

- `pkg refresh` polls the live index and lists packages for this OS.
- `pkg list` lists the current session cache. It fetches once if the
  cache has not been loaded.
- `pkg install NAME` and `pkg update NAME` refresh the index, then execute
  the named package's current installer in memory. Replacement behavior
  comes from that installer. This version does not record installed
  versions or run updates in the background.

After a refresh, Tab completes a name after `pkg install` or `pkg update`
without a network call. These commands ship on the new installation
discs. Previously installed boot volumes retain the shell they were
installed with.

## Upgrade an installed HDD

Boot the current installer disc for the OS already on the HDD. Select
the number of that HDD, enter `upgrade`, and wait for the confirmation.
Boot the same HDD and run `pkg refresh` with a connected SIR.

The upgrade replaces Cerberus and Selene boot code while retaining their
data partitions. Burmese also replaces its stock boot script and the
four library files used by the package commands. The remaining archive
members are preserved. A mismatched installer, unsupported disk layout,
or insufficient space leaves the disk unchanged.
