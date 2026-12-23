# Stitch guest adapter v1

See [the package guide](../../packages/README.md#stitch-10) for current installation.
Run `python industrial-wasm/package-stitch.py` with the Python wasmtime package
and WASI SDK 34 (set WASI_SDK_PATH if outside build/) to regenerate the three
installers and Cerberus APC file. Rebuild the guest discs when changing the
startup hooks. The Cerberus build also needs wasmtime for the inline editor.

The same stitch.wasm module runs on any WASM implementation that supplies four
function imports under stitch_v1. Call the session export with no arguments.
Each iteration calls draw(), then read() -> i32. EOF (-1) returns to the caller.
Enter (13) calls submit() -> i32, which returns zero to leave the session.
Shared editing exports use cursor() and size() for character offsets, move(i32)
and erase(first:i32,last:i32) for a half-open range. Clamp offsets to the line
bounds. The key(i32) export can be called without running the shell. Remaining
input calls edit(key:i32). The module imports no Minecraft or JVM objects.

The frontend maintains session-local line, cursor, history and render state.
The OpenOS reference frontend exposes require("stitch.session").session(adapter,
options). Options include prompt, language, theme and submit(line). For an
embedded interpreter provide a submit callback returning success, reason.
The OS adapter owns parsing, aliases, PATH, pipes, redirection and execution.
Its execute(line) and interactive(command) return the OS result and error;
commands() returns a name set; complete(prefix) returns full replacement lines.
cwd/chdir, getenv/setenv, list, streams and process expose native OS services.
A new native or Python OS may host the same WASM module and implement these
callbacks against its terminal and shell. No Burmese implementation is bundled.

On updated OpenOS LTS, insert the Stitch Installation M-Disc and run
`install D: stitch`. D identifies the optical source; the destination is the
running OpenOS volume. Case and the colon are optional. Other applications
can publish an ISO root PACKAGES.IDX containing one line per program, with the
program ID, a space, and its ISO filename (e.g. `stitch PACKAGE.BIN`).
The existing OpenOS install flags and the BIOS installer remain available.
Run stitch. The adapter expands the stock PS1 prompt; input is highlighted while typing. Tab cycles completions and Right at the end accepts a prediction. Ctrl+D on an empty line or exit returns to the caller. To uninstall,
boot the disc, select the HDD, enter remove. Edited package files stop removal.
OpenOS starts installed Stitch at boot. Ctrl+D leaves an interpreter and keeps the login shell open. stitch --stock restores
the original boot preference. Removing the package also removes its boot hook.
In the updated native DevKit, insert the Stitch disc and run mount, then
cp /cd/stitch.was /stitch.wasm on an initialized DevKit HDD. Launch stitch.
DevKit commands and .bat scripts continue through the DevKit interpreter.
At either prompt, exit leaves the interactive session. The native DevKit
fastfetch command also works without loading Stitch.
OpenOS applications can run stitch-edit lua new.lua (or c or assembly). Enter
source across lines, then .save, or Ctrl+D on an empty line to discard. The
editor never replaces an existing file. Set theme=NAME or prompt=TEXT in
$HOME/.stitchrc; each theme lives in /usr/share/stitch/themes/NAME.theme.

Up/down recall commands, left/right move, Home/End jump, Tab cycles the OS
completions. Ctrl+U/K/W delete input. Ctrl+Z/Y undo/redo. History is stored
in the current home directory. Printable input in this frontend is ASCII.
Use fastfetch for OS-reported system information. Values are omitted if absent.
Language files contain key=value lines, space-separated keywords, types,
functions and constants, and literal comment/blockopen/blockclose delimiters.
Theme values are hexadecimal RGB. A separate application can call
require("stitch.core").tokens(line, definition, commands, previousState)
and pass the returned state to the next line.

### Terminal contract and portability

All integers are WASM i32. read, submit, cursor, size return one integer.
draw, move, erase and edit return none. A shell adapter must restore console
attributes when the session ends. ASCII printables use their character codes.
The standard editing keys are 715/717 for left/right, 711/719 for Home/End,
723 for forward delete, 712/720 for history, 8 for backspace and 9 for Tab.
The OpenOS adapter uses 300 for a queued clipboard payload. Pass the original
command line to the OS executor and inherit its process streams. An interactive
child retains the terminal until it exits. History and rendering are UI state,
not part of the OS process table. Unknown fields in definitions can be ignored.

For the DevKit, mount the disc and launch stitch directly from the optical
drive. To keep colors after ejecting it, copy /cd/theme.cfg to /default.theme
and /cd/shell.lng to /shell.stlang along with /stitch.wasm. DevKit's
stitch c and stitch assembly use matching .stlang files or their optical .lng
copies. These change token colors only. Use cc or asm to compile as usual.

The portable WASM module and text resources can be reused as distributed.
OpenOS includes a small guest-side loader for the module's integer/control
instructions. The native DevKit uses its regular child WASM engine. Line
rendering, OS process services and optional UI features come from the frontend.
Burmese installs the STITCH.PY adapter from the same disc with `install d stitch`.
The package contains the shared core module, Python keyword definition and theme.
The adapter runs the key export against its line buffer and preserves the OS command
dispatcher and Python evaluator. Tab cycles completions. Right accepts the displayed
suggestion at the end of the line. Python completion inspects available names without
evaluating expressions. Use `stitch --stock` to switch editors for the session and
`stitch` to reactivate it. Installed Stitch activates on a Burmese cold boot.
