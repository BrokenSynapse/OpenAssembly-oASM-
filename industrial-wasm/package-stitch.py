"""Build Stitch 1.0 from the shared key module and current guest shells."""
import base64
import json
import os
from pathlib import Path
import subprocess
import tempfile

from wasmtime import wat2wasm
from cerberus_stitch_build import editor_source
from build import ROOT, SDK

packages = ROOT.parent / "packages"
dest = packages / "installers/stitch"
native = packages / "native/stitch"


def read(path):
    return (ROOT / path).read_text(encoding="utf-8")


def splice(source, start, stop, replacement):
    a = source.index(start)
    b = source.index(stop, a)
    return source[:a] + replacement + source[b:]


def cerberus(tmp, core):
    runtime = read("python-runtime/ioc_wasi.c").replace(
        '#include "../guest/cerberus_editor.h"', editor_source(ROOT, tmp, core))
    shell = read("guest/cerberus.c").replace("Cerberus | native wasm32 shell", "Stitch 1.0 / Cerberus")
    shell = shell.replace('"%s # "', '"stitch:%s # "')
    art = read("art/fastfetch/cerberus-hd.txt")
    (tmp / "cerberus_fetch_art.h").write_text("static const char fetch_art[] =\n" +
        "\n".join(json.dumps(row + "\n") for row in art.splitlines()) + ";\n", encoding="ascii")
    (tmp / "runtime.c").write_text(runtime, encoding="utf-8")
    clang = Path(os.getenv("WASI_SDK_PATH", SDK)) / "bin/clang"
    if os.name == "nt":
        clang = clang.with_suffix(".exe")

    def build(name, source):
        path = tmp / (name + ".c")
        path.write_text(source, encoding="utf-8")
        binary = path.with_suffix(".wasm")
        subprocess.run([clang, "-Oz", "-DCERBERUS", "-I", tmp, "-I", ROOT / "guest",
                        "-I", ROOT / "python-runtime", "-mexec-model=reactor",
                        "-Wl,--export=industrial_main,--strip-all",
                        *["-Wl,--wrap=__imported_wasi_snapshot_preview1_" + n for n in
                          ("clock_time_get", "fd_write", "fd_close", "fd_seek")],
                        path, tmp / "runtime.c", "-o", binary], check=True)
        return binary.read_bytes()

    app = build("stitch", shell)
    # A named WASM custom section identifies the package to the native shell.
    app = app[:8] + b"\x00\x07\x06Stitch" + app[8:]
    installer = build("install", r'''
extern const char *ioc_addfile(const char *,const unsigned char *,unsigned);
extern void cerberus_print(const char *);
static const unsigned char app[] = {''' + ",".join(map(str, app)) + r'''};
unsigned industrial_main(void){
    const char *error=ioc_addfile("home/stitch.wasm",app,sizeof(app));
    cerberus_print(error?error:"Installed Stitch. Older Cerberus discs require upgrade for autostart.");
    cerberus_print("\n");
    return error!=0;
}
''')
    (native / "1.0.apc").write_bytes(b"APC1\nstitch\n1.0\nhome/stitch.wasm\n\n\n" + app)
    (dest / "cerberus.wasm").write_bytes(installer)


def burmese(core):
    theme = dict(row.split("=") for row in read("stitch/data/default.theme").splitlines())
    words = next(row[9:].split() for row in read("stitch/data/python.stlang").splitlines()
                 if row.startswith("keywords="))
    adapter = read("stitch/burmese.py").replace('"exit", "stitch",', '"exit",')
    adapter += "\nTHEME = " + repr({k: int(v, 16) for k, v in theme.items()})
    adapter += "\nKEYWORDS = " + repr(tuple(words))
    adapter += "\nKEY, IMPORTS = load_key(" + repr(core) + ")\n"
    shell = read("burmese/boot/init.py")
    shell = splice(shell, '    os.chdir("/home")', "    editor = readline",
                   '    print("Stitch 1.0 / Burmese")\n')
    shell = splice(shell, "            # BEGIN default shell", "            line = (editor", "")
    program = "# Stitch shell v1\n" + shell.replace("def execute(line,", adapter + "\ndef execute(line,")
    compile(program, "stitch.py", "exec")
    payload = base64.b64encode(program.encode())
    installer = f'''from base64 import b64decode
from _ioc import install_file
install_file("home/stitch.py", b64decode({payload!r}))
print("Installed Stitch. Older Burmese discs require upgrade for autostart.")
'''
    (dest / "burmese.py").write_bytes(installer.encode())


def selene(core):
    runtime = read("stitch/openos/wasm.lua")
    blob = "".join("\\%03d" % byte for byte in core)
    shell = read("guest/selene.lua")
    shell = splice(shell, "  -- BEGIN default shell", "  local text = line()", "")
    shell = "-- Stitch shell v1\nlocal component = selene.components\n" + shell
    shell = shell.replace("-- INSERT_FETCH_ART", "local hd_art = [=[\n" +
                          read("art/fastfetch/selene-hd.txt") + "]=]")
    shell = shell.replace("local function line()", "local runtime = (function()\n" + runtime +
                          '\nend)()\nlocal core = "' + blob + '"\nlocal function line()')
    shell = shell.replace("  local base, choices, index", """  local base, choices, index
  local keymap = runtime(core, {
    read=function() return -1 end, draw=function() end, submit=function() return 0 end,
    cursor=function() return pos end, size=function() return #text end,
    move=function(n) pos=math.max(0, math.min(n,#text)) end,
    erase=function(a,b)
      a,b=math.max(a,0),math.min(b,#text)
      if a<b then text=text:sub(1,a)..text:sub(b+1); pos=a end
    end,
    edit=function(c)
      if c>=32 and c<127 and #text<1024 then
        text=text:sub(1,pos)..string.char(c)..text:sub(pos+1); pos=pos+1
      end
    end
  })""")
    shell = splice(shell, "    elseif c == 2 then", "    elseif c == 16", "")
    shell = splice(shell, "    elseif c >= 32 and c < 127", "\n    end",
                   "    else keymap.key(({[2]=715,[6]=717,[127]=8})[c] or c)")
    shell = shell.replace("selene> ", "stitch> ").replace("Selene 1.0.0", "Stitch 1.0 / Selene")
    shell = shell.replace("prompt, 0x9dbaff", "prompt, 0xf0ab59").replace("color = 0x9dbaff", "color = 0x60cf79")
    assert "]==]" not in shell
    installer = "local program = [==[\n" + shell + """]==]
local ok, old = pcall(selene.read, "stitch.lua")
if not ok then selene.write("stitch.lua", program)
elseif old ~= program then error("Back up and remove the existing stitch.lua first") end
print("Installed Stitch. Older Selene discs require upgrade for autostart.")
"""
    (dest / "selene.lua").write_bytes(installer.encode())


if __name__ == "__main__":
    dest.mkdir(parents=True, exist_ok=True)
    native.mkdir(parents=True, exist_ok=True)
    core = bytes(wat2wasm(read("stitch/core.wat")))
    burmese(core)
    selene(core)
    with tempfile.TemporaryDirectory() as work:
        cerberus(Path(work), core)

