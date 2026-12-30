# Cerberus package catalog

APC resolves packages using [index.json](index.json) and the local launcher catalog. Keep both the index and its relative package paths together. Set the server's GitHub package index to the public raw URL of the JSON file. Connect the PC through an Internet Relay.

Run `apc -i notepad--` with one fixed volume or `apc -i /2/ notepad--` with multiple volumes. Use `apc -if /2/ notepad--` to refresh that copy. K9, DOOM and Quake resolve locally in 1.0.17. Imported WADs and PAKs stay with each player. The older network Quake entry contains LibreQuake data. It is separate from the local private launcher.

HOWL is optional. Download player-1.1.apc from either current release and store it as `config/OpenAssembly/media/local-apc/player/1.1.apc` on the host. Then run `apc -i player` or specify the volume. See the [source guide](../SOURCE-GUIDE.md) for the two loader versions and media layout.
