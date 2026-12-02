# OpenAssembly packages

This repository contains installers for Cerberus, Selene, and Burmese. Package metadata lives in [index.json](index.json). The Gauge Demo is available for Cerberus.

Set `network.githubPackageIndex` in the OpenAssembly server configuration to the public raw GitHub URL of `index.json`, then restart Minecraft. Keep the index and its `installers/` directory together.

From a computer with a working Satellite Internet Relay connection, run `pkg refresh`, then `pkg install <package>` or `pkg update <package>`. Launch commands for each OS are listed in the index.

Cerberus installers are WebAssembly binaries. Selene and Burmese installers are Lua and Python files. Use a GitHub branch for a rolling feed or a commit SHA for a fixed snapshot.
