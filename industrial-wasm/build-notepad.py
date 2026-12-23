"""Build the native and Lua Notepad-- packages with the Selene toolchain."""
import base64
import subprocess
from build import ROOT, OUT, LUA, SDK

dest = ROOT.parent / 'packages/installers/notepad--'
native = ROOT.parent / 'packages/native/notepad--'
out = OUT / 'notepad'
out.mkdir(parents=True, exist_ok=True)
program = (ROOT / 'notepad.lua').read_text(encoding='utf8').encode()
assert b']==]' not in program

def array(name, data):
    return 'static const unsigned char ' + name + '[]={' + ','.join(map(str,data)) + '};\n'

(out / 'openos_image.h').write_text(
    'static const unsigned char image[]={0};\n'
    'static const struct {const char *path; unsigned start,size;} files[]={{0,0,0}};\n'
    + array('profile', program))

def build(output, extra):
    subprocess.run([SDK/'bin/clang.exe','-Oz','-DCERBERUS','-I',out,
        ROOT/'guest/notepad.c',ROOT/'python-runtime/ioc_wasi.c',*extra,
        '-mexec-model=reactor','-Wl,--strip-all,--export=industrial_main',
        *['-Wl,--wrap=__imported_wasi_snapshot_preview1_'+n
          for n in ('clock_time_get','fd_write','fd_close','fd_seek')],
        '-o',output],check=True)

build(out/'notepad.wasm',[
    '-mllvm','-wasm-enable-sjlj','-mllvm','-wasm-use-legacy-eh=false',
    '-mexception-handling','-DL_tmpnam=32','-D_WASI_EMULATED_SIGNAL',
    '-D_WASI_EMULATED_PROCESS_CLOCKS','-I',LUA,ROOT/'guest/wasi_platform.c',
    *sorted(p for p in LUA.glob('*.c') if p.name not in ('lua.c','luac.c')),
    '-lwasi-emulated-signal','-lwasi-emulated-process-clocks','-lsetjmp'])
app = (out/'notepad.wasm').read_bytes()
(out/'notepad_image.h').write_text(array('editor',app))
build(dest/'cerberus.wasm',['-DNOTEPAD_INSTALL'])
(native/'1.1.apc').write_bytes(b'APC1\nnotepad--\n1.1\nhome/notepad.wasm\n\n\n'+app)
(dest/'selene.lua').write_bytes(b'local program = [==[\n'+program+b''']==]
local ok, old = pcall(selene.read, "notepad.lua")
if not ok or old ~= program then selene.write("notepad.lua", program) end
print("Installed Notepad-- 1.1. Run: run notepad.lua")
''')
template = (ROOT/'notepad-burmese.in').read_bytes()
(dest/'burmese.py').write_bytes(template.replace(b'@PAYLOAD@',base64.encodebytes(app)))

