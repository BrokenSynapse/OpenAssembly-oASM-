# OpenAssembly packages

This repository contains installers for Cerberus, Selene, and Burmese. Package metadata lives in [index.json](index.json). The Gauge Demo is available for Cerberus.

Set `network.githubPackageIndex` in the OpenAssembly server configuration to the public raw GitHub URL of `index.json`, then restart Minecraft. Keep the index and its `installers/` directory together.

From a computer with a working Satellite Internet Relay connection, run `pkg refresh`, then `pkg install <package>` or `pkg update <package>`. Launch commands for each OS are listed in the index.

Cerberus installers are WebAssembly binaries. Selene and Burmese installers are Lua and Python files. Use a GitHub branch for a rolling feed or a commit SHA for a fixed snapshot.

## Stitch 1.0

On an existing HDD, insert the updated installation disc for the installed OS,
close other tasks and run `upgrade` once. Eject the disc and boot the HDD.
Fresh installs from the updated discs already include the startup hook.

With a Satellite Internet Relay connected, run `pkg refresh` and then
`pkg install stitch`. Cerberus also supports `apc -y` followed by `apc -i stitch`.
Stitch takes over at the next prompt and on subsequent boots. Use `exit` at
the Stitch prompt to return to the original shell until the next boot.

| Guest | Manual launch on older systems | Remove from the stock prompt |
| --- | --- | --- |
| Cerberus | `/home/stitch.wasm` | `rm /home/stitch.wasm` for pkg or `apc -rm stitch` for APC |
| Selene | `run stitch.lua` | `rm stitch.lua` |
| Burmese | `python /home/stitch.py` | `rm /home/stitch.py` |

Selene and Burmese run the installed shell script at startup. Keep the
installed files trusted. Cerberus selects its built-in Stitch adapter from
the installed WASM header so applications can still use the child program slot.

## Notepad-- 1.1

Save and close the editor before updating. On Cerberus with APC, run `apc -y`
and then `apc -i notepad--@1.1`. For a pkg installation use
`pkg update notepad--`. Existing documents stay on disk.

Version 1.1 batches queued input and sends only changed cells. The shared
[editor source](../industrial-wasm/notepad.lua) and
[build script](../industrial-wasm/build-notepad.py) use the Selene toolchain.

## Cerberus Assembly Package Catalogue

Run `apc -y` to synchronize the GitHub catalog, `apc -li` to list releases, and `apc -i dc18` to install DC18. If an earlier installer already put the executable on disk, use `apc -if dc18` to replace it and bring it under APC management. `apc --help` lists the other flags.

An APC bundle starts with the ASCII line `APC1`, followed by five LF-terminated lines for package ID, version, executable path, comma-separated dependencies, and optional configuration path. The raw WebAssembly bytes follow immediately. Paths are relative to the disk root, with the executable and optional configuration under `home/`. Dependencies can specify an exact `@version`. Releases in the index use the `apc` array with one `version` and relative `file` per bundle. Keep `native/` next to the index.
