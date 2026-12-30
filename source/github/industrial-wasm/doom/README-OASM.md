# DOOM for OpenAssembly with private APC media

This single-player OASM port uses id Software's linuxdoom 1.10 engine and your own classic DOOM game data. See LICENSE.TXT for the supplied GPL v2 license and README.TXT for upstream history. The game data stays separate from the source package. Keep the built ISO private.

## Playing

Install the same private-media build on client and server. For an existing Cerberus machine, close other tasks, insert the updated Cerberus disc, and run `upgrade`. A new installation from that disc is already current.

1. Install the launcher with `apc -i doom` on a single drive or `apc -i /2/ doom` on drive 2. This works offline on updated Cerberus. If you previously installed the old multipart package, back up saves first. Remove the old package with `apc -rm doom` or `apc -rm /2/ doom` before installing the private launcher. This removes the old guest data.
2. Put the selected base IWAD in `config/OpenAssembly/media/import/doom/` in your Minecraft profile. The client creates this directory and its `extra/` subfolder. Keep the files there. You can also launch first and drop the missing files in while the monitor is waiting.
3. Run the launcher from the monitor. Use `/1/home/doom.wasm` or `/2/doom.wasm` when outside the install directory. An existing private launcher also works.

| Command | Required base file |
| --- | --- |
| `doom.wasm` or `doom.wasm -DOOM` | `DOOM.WAD` (including Ultimate DOOM) |
| `doom.wasm -DOOM2` | `DOOM2.WAD` |
| `doom.wasm -PLUTONIA` | `PLUTONIA.WAD` |
| `doom.wasm -TNT` | `TNT.WAD` |

For classic add-ons, put the PWADs in `doom/extra/` and use their filenames. For example, `/2/doom.wasm -DOOM2 -file BLACKTWR.WAD` starts New Game on MAP25. Up to eight filenames can follow `-file`. The first add-on map determines the start. Later files override earlier resources. Play individual map packs separately if they replace the same map. Filenames are case insensitive and .WAD is optional for add-ons. Use classic maps and resources compatible with the original engine. PK3, UDMF, Hexen-format maps and embedded DeHackEd patches are unsupported. F8 is disabled with add-ons.

On first use or after a file changes, the client copies the selected data into a private virtual disk at the simulated drive's write rate. Keep the monitor open to see progress. A local receipt skips that delay on repeat launches. The client reads the original files again to reconstruct the disk. Other players see a private task. Ctrl+Left and Ctrl+Right switch tasks. Ctrl+C ends the focused task.

The private task reserves 4 MiB of RAM and 1 MiB of VRAM in addition to the shell and other tasks. Connect a PS/2 keyboard and optionally a PS/2 mouse. Press Escape or backtick for the menu. Use arrows and Enter to choose an episode and difficulty. WASD moves, mouse motion or left and right arrows turn, Shift runs, F or left click fires, E opens doors, number keys select weapons and Tab opens the map. Shift+Escape releases the focused monitor. The game uses horizontal turning and automatic vertical aiming. A connected sound card and speakers play effects on the player's client.

Press minus to see guest frame rate. In a focused single-player monitor, DOOM samples mouse turns between the 35 Hz game ticks. The next tick applies that turn once. F8 runs the demo1 benchmark without interactive pacing or camera prediction.

F2 saves and F3 loads. Six slots live in a private save volume under `config/OpenAssembly/media/private-saves/<game>/<player UUID>/<computer UUID>.bin`. The original `doom` slots stay in place. DOOM II, TNT, Plutonia and each ordered add-on set get separate slots. Keep that file when moving profiles. The private game has no access to server floppies or older saves stored on the server.

## Build

Install Python 3 and WASI SDK 34. Set WASI_CC to the absolute path of the SDK clang executable. From the directory containing build-doom.py run

    python build-doom.py --engine out

This builds the data-free engine `out/doom-apc.wasm`. The mod build also compiles `guest/doom_launcher.c` and embeds the launcher in Cerberus. Building the engine and launcher requires no IWAD.

The historical standalone disc builder also requires pycdlib and private game data.

    python build-doom.py path/to/DOOM.WAD out

The builder checks the IWAD directory for DOOM or DOOM II map markers and palette resources. It writes doom.wasm and ioc-doom.iso. The ISO contains the guest executable, IWAD and license.

## Port changes on 2026-12-23

OpenAssembly changes to d_main.c, w_wad.c, g_game.c, m_misc.c and m_menu.c adapt startup, ticking, demo compatibility, settings, resource loading and save slots. oasm.c and oasm_save.h supply the platform layer, 320×240 indexed display, input and Cerberus storage. The build replaces the original Unix platform and sound backends. The engine runs as a WebAssembly guest.

## Rendering and controls in 1.1

d_net.c leaves command collection to the synchronous game loop. The monitor sends continuous keyboard state and relative horizontal motion when the guest requests capture through GPU operation 47. The guest drops stale held controls after 800 ms. This version requires both the updated mod and the disc.

r_draw.c, r_main.c and oasm_shader.c submit indexed texture runs to GPU operation 46 in high detail. The guest CPU computes visibility, clipping, perspective steps and light table selection. The simulated shader processes runs in warp-sized groups with per-card sample, bandwidth and instruction budgets. It returns the framebuffer for CPU overlays. Low detail, special effects, unsupported devices and lists that still exceed the budget after a retry use software drawing. Set OASM_VERIFY=1 when building a diagnostic ISO to compare each submitted list with the original software drawing loops. Leave this variable unset for normal play.

## Display recovery in 1.2

The guest now checks the framebuffer size and format before each presentation and restores the active palette after a video mode loss. The updated mod can also recover an existing 1.1 guest that lost its framebuffer. Leave the DOOM M-Disc inserted during recovery. Existing saved VMs keep executing their original program until the next optical boot.

## Optical streaming in 1.3

The engine reads the registered WAD directory at boot. Requested lumps come from 16 KiB optical pages, and the least recently used page is replaced first. The engine also retains decoded resources in its purgeable zone. The startup screen reports the zone and page cache sizes. Save operations reuse shader staging space between frames. The stack is 128 KiB.

With 4 MiB installed, the normal build has a 2,696 KiB zone and 128 KiB of disc cache. At 8 MiB these grow to 4,668 KiB and 2,176 KiB. The zone grows up to 6 MiB and the page cache can retain the whole WAD. Pages are populated on demand. The diagnostic shader verification build uses extra scratch memory.

OASM charges optical boot programs for a sector-rounded transfer and one seek on cold boot. Uncached asset reads use the existing 1.5 MiB/s optical drive model with 7 ms seeks. Cache hits bypass the drive. Actual startup time also depends on the guest CPU and scheduling.

## FPS overlay in 1.4

Press the main minus key during play to toggle the upper-right counter. It starts off. Shift + minus or keypad minus reduces the viewport, and equals enlarges it. Minus still zooms out on the automap.

The counter measures successful guest presentations over one-second intervals using elapsed time. It includes stalls. Compare the same scene, view size and detail level on both machines. Normal gameplay targets 35 ticks per second. The overlay can count more frames during transitions. Minecraft's own FPS and the monitor delivery rate are separate.

## Uncapped play and timedemo in 1.5

Cold boot from the disc after updating both the JAR and ISO. During active gameplay the renderer runs as fast as the guest and host permit. The game still simulates 35 ticks per second. oasm_motion.c, p_tick.c, r_main.c and r_things.c interpolate the camera, weapon movement, moving sprites and sector heights between simulation ticks. A long stall or restored checkpoint resets accumulated wall time. Menus, the automap and title screens retain their original pacing. A local integrated server shares its latest completed guest frame with the client monitor. Remote players use the normal monitor updates.

Press F8 on the title screen or during an automatic demo to run the engine's timedemo demo1. F8 during a player game keeps the original messages toggle. The benchmark disables interpolation and skips the transition wipe. It starts timing after loading the level, renders once for each recorded command and counts successful presentations. Uncached asset reads during playback count toward the time. The results show frames, elapsed seconds and average guest FPS. Press Enter to return to the title. Backtick cancels a run.

For comparisons use the same view size, detail setting and FPS overlay setting. Compare cold runs after optical boot with other cold runs, or compare the second run on each machine to include the effect of a warm cache. Host load and Minecraft tick rate can affect scores.

## Timedemo display recovery in 1.6

The completed benchmark keeps its score in both the graphics and text displays until Enter or keypad Enter is pressed. A missing graphics buffer triggers a redraw from guest memory without rerunning the demo. Backtick still cancels a running benchmark. Cold boot from the updated disc once to replace a previously running 1.5 guest.
