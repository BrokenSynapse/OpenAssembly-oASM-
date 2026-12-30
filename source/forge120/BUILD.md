# OpenAssembly, Leviathan Exchange and Leviathan Energy API for Forge 1.20.1

## Running the release

Use a separate Minecraft 1.20.1 instance with Forge 47.4.29 and Java 17. Install the three 1.20.1 release JARs in its mods directory. LEX and OAsm use LEA. OAsm also needs OpenComputers CE (tested with 1.20.1-1.9.0-2) and its ScalableCatsForce dependency (3.3.1-build-0-with-library). The test pack includes JEI 15.75.0.244. OAsm's bundled guest workers require Windows x64.

Keep the 1.12.2 instance and saves separate. This release has no world conversion step. The internal mod IDs remain `industrialoc`, `superconductingwire` and `powertransportapi`. Game data for private games stays local to the player.

## Upgrading the Forge 1.20.1 release

With Minecraft closed, replace the previous OpenAssembly JAR with 1.0.17 on both client and server. Keep Leviathan Exchange and Leviathan Energy API at 1.0.0. Existing fixed cable endpoints recover their identity from block coordinates and socket numbers when the world loads. Leave the cables in place.

### K9 desktop

**Updating from 1.0.15 or 1.0.16**

Save open documents and close programs. In K9 Terminal run `k9 exit`. In plain Cerberus run `apc -if /1/ k9` for multiple fixed drives or `apc -if k9` for one. The existing Cerberus OS disc and Player package are unchanged.

The stacked optical drive now saves its inserted item, item data, tray state and playback state through the OpenComputers server hooks. An old world save without a stored disc entry cannot restore that disc.

**Coming from versions before 1.0.15**

Insert the current Cerberus OS disc. Close other programs and run `k9 exit` in K9 Terminal. Run `upgrade` in the plain shell and reboot the virtual PC. If the old desktop starts, exit it again. From the plain shell run `apc -if /1/ k9` with multiple fixed volumes, or `apc -if k9` with one. Existing game installs, private media, preferences and saves can stay in place.

Desktop shortcuts, documents and built-in icons snap to the same grid, including the left column. Apps start in windows. Use the title bar to move, minimize, maximize or close an app. Each running app has a button above the K9 badge on the left. Click a button to raise that window or click its active button to minimize it. Each window keeps its own maximized or restored size. Maximizing leaves the rail visible. F10 toggles fullscreen in games and Player. A minimized Player keeps playing.

Plain Cerberus and K9 Terminal accept the mouse wheel and Page Up/Down. The plain shell keeps 256 rows of scrollback. Typing returns to the live prompt. Resize K9 windows by dragging an edge or corner. Focused windows show an outline locally until release. Explorer and Notepad adjust their layout and Terminal wraps its history at the new width. Resizing leaves font size and game render modes alone. Use F12 to release a captured game mouse before dragging and F10 to toggle fullscreen. K9 draws the desktop and its text at the monitor resolution when the mode can fit its minimum 640 by 480 layout.

On Windows, supported private games use the host GPU through OpenCL when available. Classic DOOM and DOOM II send column and span commands. Quake sends triangle batches. The engine, unsupported commands and campaigns that supply their own completed pixel buffers still use the CPU. `-Doasm.softwareShaders=true` forces the CPU path. Look for `Private game shaders active on` in the client log to confirm the device.

### Music discs

Insert a Minecraft music disc into a connected optical drive, close its tray and attach a speaker to the sound card directly or through the DAC. `ls /` shows the drive number. An audio disc exposes one read-only .mdk file. For a Cat disc in drive 3, run `play /3/cat.mdk`, `pause /3/cat.mdk`, then `play /3/cat.mdk` to resume or `stop /3/cat.mdk` to reset. A unique filename also works from Home. These commands require no graphical package. Playback uses the Minecraft client's registered sound and the Jukebox/Note Blocks volume.

**HOWL** is a separate optional APC package. For local distribution place the standalone file at `config/OpenAssembly/media/local-apc/player/1.1.apc` in the test profile or server. Run `apc -i /1/ player` on a networked PC or `apc -i player` for a single fixed volume. Launch its K9 shortcut or run `player.wasm` from the install directory. If you have HOWL 1.0, run `apc -if /1/ player` on its install drive after updating Cerberus and K9. Use Left/Right to switch tracks by full path, Space to play or pause, S to stop, and Esc to close the player. Playback can continue after you close the app. The visualizer measures decoded audio locally. The APC contains no tracks.

HOWL 1.1 finds `.mdk` files on fixed disks, floppies and writable optical media. Each file identifies a registered Minecraft record. The audio stays in the client's resources. Keep the `.mdk` extension and use names without spaces. To make a compilation using one optical drive, run `ls /` to find the drive, then copy the track to Home before changing discs.

```text
cp /3/cat.mdk /1/home/
rename /1/home/cat.mdk track01.mdk
```

Insert a CD-RW, close the tray and run the following commands.

```text
copy /1/home/track01.mdk /3/
play /3/track01.mdk
```

`copy` and `cp` take a destination filename or an existing folder. Cross-drive copies support files up to 1 MiB. `rename` accepts a new filename or a full path on the same drive. Explorer also supports Copy, Paste and right-click Rename. A copy or rename refuses an existing destination. Original music discs are read-only.

To build the player separately, run `github/industrial-wasm/build-player.py` with the WASI SDK used for Cerberus. The output is `github/build/industrial-wasm/player/1.1.apc`. Run `tests/k9_guest.py` first to generate test disk images in `work`. Run `tests/DesktopRegression.java` from this directory with assertions enabled, the original OpenComputers jar appended to the development classpath for `application.conf`, and the parent of the player directory as its argument. `tests/player_guest.py` exercises the APC in a simulated machine.

### Desktop input and upgrades

Cerberus and K9 can resume a blocking input read between world ticks, using only the remaining CPU budget for that tick. The foreground task can take up to five turns per tick. K9 redraws only the prompt on edits and history recall. Private games each have a client worker. Forked WASM applications use a separate server worker pool within the configured host limit when at least two workers are available. Automatic placement reserves logical CPU 0 for the shell on multithreaded virtual machines. Explicit affinity settings still apply.

When upgrading a Cerberus disk that predates K9 support, insert the current Cerberus OS disc and run `upgrade` from the plain shell with other tasks closed. Fresh installations already include the APC support. The desktop is an optional local APC package supplied by OpenAssembly, available offline. Connect a graphics card and a PS/2 keyboard for commands. For an existing K9 installation, run `k9 exit` in Terminal before upgrading Cerberus. After reboot, run `k9 exit` again if the old desktop starts, then use `apc -if k9` or `apc -if /1/ k9` to replace it. The release keeps the local K9 package name and version so a forced reinstall is required. The game launchers and private media can stay in place.

APC writes the package payload to the selected volume at the simulated storage rate, including installs from the offline catalogue. It reports byte progress while writing and verifying the staged executable. The transfer depends on drive type, spin state, striping and cache. A small package such as K9 can still take less than a second on warm storage. Private game assets are imported separately on the player's PC.

* Run `apc -i k9` with one fixed volume, or `apc -i /1/ k9` with multiple fixed volumes. K9 installs on the boot volume and opens immediately. Future boots open the desktop.
* Click the three dots in the top left or press F10 for Start. Use the buttons above the K9 badge to minimize and restore applications. Drag a title bar to move a window. Click the bottom K9 badge or press F1 for Welcome.
* The DOOM package creates one **DOOM Collection** shortcut on each volume where it is installed. Click a game or use arrows and Enter to launch DOOM, DOOM II, The Plutonia Experiment, TNT: Evilution, or one of the 20 Master Levels WADs. The chooser minimizes when launching. Each selection runs that volume's `doom.wasm` with the appropriate options, such as `-doom2` or `-doom2 -file ATTACK.WAD`. Removing the package removes its shortcut. Quake has a separate APC.
* Supply `DOOM.WAD`, `DOOM2.WAD`, `PLUTONIA.WAD` and `TNT.WAD` in `config/OpenAssembly/media/import/doom/` for the games you want to play. The Master Levels use DOOM II and the individual WADs from `base/master/wads/` in `import/doom/extra/`. The chooser lists the supported titles even if files are missing. The local client asks for missing media when you launch.
* Optional local PNGs named `doom.png`, `doom2.png`, `plutonia.png` and `quake.png` under `config/OpenAssembly/media/icons/` replace built-in artwork. DOOM Collection uses `doom.png` on the desktop. TNT uses a built-in dynamite badge, with an optional `tnt.png` for the taskbar. Use at most 1024 x 1024 pixels and 2 MiB per image. Restart the Minecraft client after changing them. These images stay on the client and are excluded from guest disks and server packets.
* Use **F8 → App and text size** to change the size of windows, labels, buttons and the taskbar. Click the minus or plus buttons or press those keys. The maximum keeps at least 640 × 480 logical pixels on screen. For example, 800 × 600 allows 125% and 1440 × 1080 allows 225%. K9 remembers the preferred scale when switching to smaller modes.
* Drag a desktop icon to move it. A click without dragging opens it. Position and visibility are saved in `/1/home/.k9-layout`. Right-click blank desktop space and choose **Reset desktop icons** to restore hidden shortcuts and default positions.
* Right-click a document on the desktop or in Explorer and choose **Delete**. Confirm to remove the file permanently. For a managed app, **Remove shortcut** hides its icon, while **Uninstall** invokes APC on its own drive after confirmation. Built-in apps remain available in Start. The desktop and Explorer refresh after successful Terminal file operations such as `rm`, `touch`, `cp` and `mv`.
* K9 lists installed APC programs along the right edge, with the logical drive under each program. Click once to launch. If you have more icons than will fit, use the arrows below the last icon. Installing, updating, or removing packages in K9 Terminal updates these shortcuts automatically. F5 rescans the drives for changes made by other tasks.
* Right-click the desktop or My Computer to create a file or choose small, medium, or large icons. My Computer also has a list view. The views are saved separately. Desktop files live in `/1/home/Desktop/`. My Computer creates files in the folder you're browsing. At the drive list, choose **New file in Home** to use `/1/home/`. Enter a name without spaces or slashes and press Enter to create an empty file. Open it in Notepad and press F9 to save edits.
* F2 opens Terminal. Use `fastfetch` to check the active desktop. Run `k9 exit` to unload K9 and resume the parent Cerberus prompt for this session. Type `k9` to return. The `exit` command alone closes the Terminal window. Upgrade the OS or remove the desktop from the plain shell. Use `apc -rm k9` or `apc -rm /1/ k9` to stop launching K9 on boot.
* F3 opens My Computer. Select a drive, folder, file or WASM program and choose Open. F4 opens Run, F5 refreshes the file browser and F6 cycles windows. F7 opens Notepad. Tab changes fields and F9 saves. F8 opens Control Panel. The first wallpaper choice restores Cerberus.
* In My Computer, right-click a file and choose **Edit in Notepad** to open any extension, including a program. You can also run `notepad /1/home/example.ini` in K9 Terminal. Files up to 1 MiB open from fixed and removable volumes. ASCII text keeps its existing line endings. Binary and non-ASCII files open as hex. Type two hex digits per byte to overwrite, use Insert to add a byte, and use Delete or Backspace to remove one. System files and write-protected media retain their write restrictions.
* K9 uses the same command parser, logical volumes and executable launch mechanism as Cerberus. Programs run as guest tasks and keep the existing Ctrl+Arrow controls. K9 Terminal uses the Cerberus glyphs, highlighting, command hints and colored Fastfetch art. K9 does not run Windows executables.
* Launch private DOOM or Quake from a desktop shortcut or Terminal. Drag the title bar, click inside to capture the mouse, press F12 to release it and press F10 to toggle fullscreen. Click the dash to minimize a running game. Its button appears just above the K9 badge on the left. Click the button to return to that session. The square toggles fullscreen and X closes the game. Minimized games keep their RAM and may continue playing, so pause before switching away. Other players do not receive the private game pixels. Launching from plain Cerberus still uses the whole monitor.

### DOOM campaigns in 1.0.12

Open **DOOM Collection → More campaigns** after upgrading K9. The existing DOOM APC launcher can also run the following commands directly. Store each IWAD under `config/OpenAssembly/media/import/doom/` and its add-on in the `extra/` subfolder. Capitalization does not matter.

| Campaign | Command | Base | Add-on | Guest RAM reservation |
| --- | --- | --- | --- | --- |
| DOOM the Way id Did | `doom.wasm -dtwid` | DOOM.WAD | DTWID.wad | 32 MiB |
| No Rest for the Living | `doom.wasm -nrftl` | DOOM2.WAD | nerve.wad | 32 MiB |
| SIGIL | `doom.wasm -sigil` | DOOM.WAD | sigil.wad | 32 MiB |
| SIGIL II | `doom.wasm -sigil2` | DOOM.WAD | sigil2.wad | 32 MiB |
| Legacy of Rust | `doom.wasm -rust` | DOOM2.WAD | id1.wad | 40 MiB |

The original DOOM worker still uses 4 MiB. Finishing E4M8 in unmodified Ultimate DOOM shows its normal ending and holds the end card for five seconds. With the next add-on present at launch, the current window then starts SIGIL at E5M1. The E5M8 ending can continue to SIGIL II at E6M1 in the same way. Each episode resets the inventory and retains the difficulty. A direct launch shows the selected campaign's own menu. DOOM II, unrelated add-ons, quitting, demos and secret exits never trigger these handoffs.

Each of the five campaigns uses the local MBF21 worker, 320 × 240 output and a separate private save volume per player and computer. Use F2 and F3 for saves and loads. These slots are local to the campaign. The original worker's removable disk selector is absent from this menu. The adapter routes sound effects through OAsm and omits the music mixer. No game data is embedded in the JAR.

In 1.0.13 these five campaigns receive both captured mouse axes. Choose **Options → General → Enable Vertical Mouse Look** to look up and down. **Invert Vertical Mouse** reverses the vertical direction. The campaign changes apply to the existing DOOM launcher. For the new desktop features, update K9 as described above.

During single-player gameplay in these campaigns, type `iddqd` for god mode or `idclip` for no clipping. Repeat a code to turn it off. Use the focused game with menus closed. Movement aliases no longer interrupt codes, including rapid double letters.

For a source rebuild, extract [libretro PrBoom at 3ce6902](https://github.com/libretro/libretro-prboom/tree/3ce69027f03212a19ac257e7f6490dbc68e2e597) into `forge120/work/prboom` with Makefile.common at the top. The archive hash and credits are in `src/oa/guest/prboom`. Use the same WASI SDK and Python setup as for the other workers. Run from the repository root.

~~~powershell
python forge120/src/oa/guest/rebuild_campaigns.py
python forge120/src/oa/guest/rebuild_doom.py github/industrial-wasm github/build/wasi-sdk-34.0-x86_64-windows/bin/clang.exe
~~~

For optional local smoke tests place the [unmodified DTWID archive](https://mirrors.lug.mtu.edu/idgames/levels/doom/megawads/dtwid.zip) at `forge120/work/dtwid.zip`. The tests use the player's own rerelease directory on D by default. The test build stays in `work/mbf`. It exposes test-only map and save controls that are omitted from the shipped worker.

~~~powershell
python forge120/src/oa/guest/rebuild_campaigns.py --test
python forge120/tests/campaigns.py 0 1 2 3 4 --test --maps
python forge120/tests/campaigns.py 0 1 2 3 4 --test --save
python forge120/tests/campaigns.py 2 3 --test --chain
python forge120/tests/campaigns.py 0 1 2 3 4 --test --look
python forge120/tests/campaigns.py 0 1 2 3 4 --test --cheats
~~~

### Display settings

F8 opens K9 Control Panel. Use the resolution and refresh arrows, then Apply. From the keyboard, use Left and Right to choose a resolution, Up and Down to choose a rate and Enter to apply. In either shell, `display` shows the current signal, `display list` lists valid modes and `display auto` restores the monitor default. Use `display 1440x1080p 60` for progressive or `display 2160x1440i 50` for interlaced. Settings belong to the monitor and survive reboot. BIOS no longer selects display resolution.

The CRT defaults to 800×600p60 and keeps a 4:3 viewing area, including when the game or signal uses a different pixel aspect ratio. Flat panels default to 1280×720p60. The simulated tube accepts a 30–70 kHz horizontal scan rate and up to a 135 MHz pixel clock. Both limits include blanking intervals. When interlaced, each refresh sends half the lines. The model halves the scan and pixel rates at the same refresh number, reserves full-frame VRAM and darkens the image by 25% to approximate the look. It does not draw alternating fields or constrain an application's FPS counter.

| CRT signal | Horizontal scan | Pixel clock | Result with enough VRAM |
| --- | ---: | ---: | --- |
| 1440×1080p60 | 67.5 kHz | 126.9 MHz | Available |
| 2160×1440i50 | 37.5 kHz | 114 MHz | Available |
| 2160×1440i60 | 45 kHz | 136.8 MHz | Outside the pixel clock limit |
| 2160×1440p60 | 90 kHz | 273.6 MHz | Outside both limits |

The private Quake engine's automatic mode tops out at 1280×960. A larger CRT desktop continues to use its own selected signal.

To rebuild the guest assets from the workspace root, use the WASI SDK under `github/build` and Python with pycdlib and wasmtime. Run the following commands in PowerShell before the normal Forge build. Leaving OASM_K9_OUTPUT unset retains the standalone legacy build.

~~~powershell
$env:OASM_K9_OUTPUT = (Resolve-Path forge120/src/oa/guest/k9).Path
python github/industrial-wasm/build-cerberus.py
Remove-Item Env:OASM_K9_OUTPUT
python forge120/tests/k9_guest.py
~~~

Launch DOOM or DOOM II with the existing APC launcher. Widescreen menu pages and status bars now use the center 320 columns in the private game image. The first launch with affected art can show the copy progress again. Keep the original WADs and save files in place.

For a private Quake installation, keep both original PAK files in `config/OpenAssembly/media/import/quake/id1`. The bundled private worker now validates the full-game marker before starting QuakeC. The APC launcher does not need to be reinstalled.

In DOOM or Quake, press F2 to save or F3 to load. Use Left and Right to cycle through the game disk, attached floppies and supported optical media. Match the volume number to `ls /` in Cerberus. For optical saves, insert a blank or OAsm data CD-RW, M-Disc or BD M-Disc and close the tray. A CD-RW reclaims space on overwrite. Each new M-Disc session consumes recording capacity. Installer discs and read-only ISOs stay out of the list. Save files travel with their selected medium. The game disk remains the default and WADs and PAKs stay local.

Version 1.0.8 keeps every mechanical hard disk spinning for 12,000 idle ticks (10 minutes at 20 TPS) after its last access. Power-off still parks the drive. Idle network drives still wait for first access. Optical drives keep their 15-second timeout. A successful removable save now plays the selected mechanism's write sound even during a seek or spin-up. Larger floppy writes play several bursts. Ejecting the disk cancels pending bursts. Both game workers ship in the mod, so existing private installations use the updated menus on launch.

Version 1.0.7 displays plain hardware names in the RAID menu, CPU tuning screen and processor reports. The RAID menu keeps the drive name and status in separate columns, abbreviating custom names longer than 30 characters. This affects display only. Existing arrays and caches need no changes.

Version 1.0.6 adds the Magtech X30K, a 24 MiB experimental hybrid drive with two opposing actuators and a 30,000 RPM spindle. Each actuator has three times the VelociRex transfer rates. A continuous run can use both actuators. The simulated seek takes 1.27 ms and rotational wait averages 0.5 ms with both arms free. The spindle takes 160 ticks to start. The VelociRex specification is 10,000 RPM and retains the Seagate recording.

Each X30K has a 64 KiB Simtongue-speed cache. The controller tracks 16 recently accessed 4 KiB pages and absorbs short write bursts. Data stays in the usual disk image. Each RAID member has its own cache, separate from optional external cache drives. The cache timing state is transient. Private game workers track their own addresses locally.

Version 1.0.5 halves playback gain for EA Brown and Velocirex motors, transfers, seeks, reads, writes and deletes. It keeps the same recordings, timing and pitch as 1.0.4. Optical and floppy volumes are unchanged.

For a storage check, install two EA Browns with a Simtongue SSD cache. Power on, wait for the 10-minute idle timeout, then install Cerberus from the optical drive. Listen for two motors starting a quarter second apart. Disk activity should follow spin-up and settle back into a hum when the write finishes.

While using the shell, type in the current directory and use `cd /2` with a mounted volume. Check that activity extends the idle window on the selected drive. Without activity the Brown, VelociRex and X30K all park after 12,000 game ticks. A cold game load waits for all mechanical members of the volume to spin up. The nominal stagger is 5 ticks. The first motor on each machine uses the unshifted recording. Extra drives vary by at most 0.15 percent.

To check the power fix, place a Draconic Evolution creative OP capacitor directly below a duplex outlet. Connect one IEC cable to an Apollyon and the other to a CRT. With a compatible board, CPU, memory and power supply installed, press Power and check that the PC enters its self-test. Repeat after saving and reopening the world. An empty drive should lead to the BIOS boot volume prompt. Removing the CRT should leave the PC powered and produce no monitor rendering errors.

To check the 1.0.2 display fixes, connect the Apollyon to the CRT over VGA. During POST and BIOS, look at the back and sides of the CRT. Its housing should hide the text, and a solid block between the camera and the equipment should hide both the screen and any cables behind it. Click the screen to check the BIOS text and selection colors. After booting Cerberus, open the screen again and check that the same shell prompt appears in both views. Close it with Shift+Escape and verify that the surrounding terrain is still lit.

## Rebuilding on Windows

This archive contains the Forge-side Java sources for the release and their build tools. The starting point was the distributed 1.12.2 builds, reconstructed using Vineflower and adapted to 1.20.1. The build reuses the original resource files, OS images, guest modules and native workers. The separate guest source ZIP covers the game engines and 10 in 1 pack.

1. Install Python 3.11 or newer and a JDK. The release build used JDK 25 with Java 17 as the bytecode target.
2. In Modrinth App with the standard Windows data directory, create and launch a Forge 1.20.1-47.4.29 profile once. Include OpenComputers CE, ScalableCatsForce and JEI as listed above. The launcher supplies the local Forge and Minecraft artifacts under `%APPDATA%\ModrinthApp\meta`.
3. Use the matching Leviathan Exchange 1.12.2 JAR provided in releases/1.12.2. OpenAssembly assets come from the adjacent forge112/inputs/host.zip. The build verifies both inputs by SHA-256.
4. Put ASM 9.10.1 core and commons in a tools directory. Extract this archive into a fresh writable directory and run PowerShell there, changing the paths to match your installation.

```powershell
python build.py "C:\build\legacy" --jdk "C:\tools\jdk-25" `
  --asm "C:\tools\asm-9.10.1.jar;C:\tools\asm-commons-9.10.1.jar" `
  --profile "$env:APPDATA\ModrinthApp\profiles\Forge 1.20.1 Test Instance"
```

The first build retrieves the client mappings listed in the local Minecraft version metadata and JetBrains annotations 24.1.0 from Maven Central. It checks both downloads. For offline builds, place those same files at `work/moj.txt` and `work/annotations.jar`. The scripts use the local MCP mapping table and ASM to create a named compile classpath, then convert member references back to Forge production names. Only project classes and packaged mod resources go in the output.

Install the three files from `out`. The `work` directory contains local build intermediates and must stay out of distributions. Use a fresh directory when changing versions or input JARs.

The 1.0.8 build includes private DOOM and Quake workers, drive sounds and the corresponding rebuild scripts in `src/oa/guest`. The normal build needs no private source media. To regenerate the optional overrides from the matching industrial-wasm tree and local recordings, run the following with NumPy, FFmpeg and the WASI SDK available. The WAV inputs are 48 kHz signed 16-bit PCM.

```powershell
python src/oa/guest/rebuild_doom.py ../github/industrial-wasm ../github/build/wasi-sdk-34.0-x86_64-windows/bin/clang.exe
python src/oa/guest/rebuild_quake.py ../github/industrial-wasm ../github/build/wasi-sdk-34.0-x86_64-windows/bin/clang.exe
python src/oa/guest/drive_audio.py ../fixtures/drive-sfx/brown.wav ../fixtures/drive-sfx/rex.wav ffmpeg ../fixtures/drive-sfx/cd.wav
```

## Media regression tests

After a fresh build, run the following in PowerShell with JDK 25 on PATH. These tests use synthetic data and the development classes. They check the final pixel in a complete shader readback, a maximum-size removable write, and classic and widescreen WAD pages.

```powershell
$cp = "$(Get-Content work/last);out/OpenAssembly-1.20.1-1.0.17.jar;$((Get-Content work/cp -Raw).Trim())"
javac --release 17 -proc:none -cp $cp -d work/tests tests/MediaRegression.java tests/X30KRegression.java tests/K9Regression.java tests/InputRegression.java
java -ea -cp "work/tests;$cp" dev.industrialoc.MediaRegression
java -ea -cp "work/tests;$cp" dev.industrialoc.X30KRegression
java -ea -cp "work/tests;$cp" dev.industrialoc.K9Regression
java -ea -cp "work/tests;$cp" dev.industrialoc.InputRegression
```

The native input test loads the shell and desktop from the release JAR. It measures 50 warm keystrokes each at 800 × 600 with a synthetic drive. The times exclude network, Minecraft scheduling and display latency.

The normal build uses the pre-rendered files in `src/oa/guest/x30k`. To rebuild just the Magtech sounds, run `python src/oa/guest/x30k_audio.py path/to/MFM-30000-v3 path/to/ffmpeg.exe path/to/previews` with NumPy and the original MFM-30000-v2 and MFM-30000-v3 edit folders side by side. The script isolates a second latch from the difference between the cuts and mixes the heads separately from the motor.

The motor tests cover playback speed, staggering, the 12,000-tick idle boundary, and shutdown. To render the previews, pass an existing output directory as the first argument to MediaRegression.

The optional menu test uses the local import folder and simulated floppy and CD-RW drives. It checks packet framing, saving and reading back each save through the games. It creates temporary save data and does not change the user's saves.

```powershell
javac --release 17 -proc:none -cp $cp -d work/tests tests/PrivateMediaCheck.java
java -ea -cp "work/tests;$cp" dev.industrialoc.PrivateMediaCheck "$env:APPDATA/ModrinthApp/profiles/Forge 1.20.1 Test Instance/config/OpenAssembly/media"
```


See the top-level SOURCE-GUIDE.md for current regression coverage and independent media installation.
