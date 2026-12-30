"""Build a private M-Disc from the OASM port and a user-provided DOOM IWAD."""
from pathlib import Path
import sys,struct,subprocess,io,os
root=Path(__file__).resolve().parent
src=root/'doom'
out=Path(sys.argv[2]).resolve()
out.mkdir(parents=True,exist_ok=True)
engine=sys.argv[1]=='--engine'
if not engine:
    wad=Path(sys.argv[1]).read_bytes()
    magic,n,at=struct.unpack_from('<4sII',wad)
    assert magic==b'IWAD' and 0<n<=65535 and at+n*16<=len(wad)
    lumps={wad[i+8:i+16].rstrip(b'\0') for i in range(at,at+n*16,16)}
    assert {b'E1M1',b'MAP01'} & lumps and {b'PLAYPAL',b'COLORMAP'} <= lumps
cc=os.getenv('WASI_CC',root.parent/'build/wasi-sdk-34.0-x86_64-windows/bin/clang.exe')
files=sorted(p for p in src.glob('*.c') if not p.name.startswith(('i_','s_sound')))
if os.getenv("OASM_VERIFY"): files.append("-DOASM_VERIFY")
files.extend(['-DCERBERUS',root/'wasi/ioc_wasi.c'])
apc=engine or '--apc' in sys.argv
if apc: files.append('-DOASM_APC')
wasm=out/('doom-apc.wasm' if apc else 'doom.wasm')
subprocess.run([cc,f'-ffile-prefix-map={root}=.','-O2','-fno-common','-fwrapv','-fno-strict-aliasing','-std=gnu11','-Wno-everything','-DNORMALUNIX','-I',src,'-I',root/'guest','-mbulk-memory','-mexec-model=reactor','-Wl,--export=industrial_main,--strip-all,-z,stack-size=131072',*files,'-o',wasm],check=True)
if engine: sys.exit(0)
if apc:
    from local_games import package
    package(out,'doom',wasm,wad)
    sys.exit(0)
import pycdlib
iso=pycdlib.PyCdlib()
iso.new(vol_ident='DOOM_OASM_19')
for name,data in [('SYSTEM.WAS',wasm.read_bytes()),('DOOM.WAD',wad),('LICENSE.TXT',(src/'LICENSE.TXT').read_bytes())]:
    iso.add_fp(io.BytesIO(data),len(data),iso_path='/'+name+';1')
iso.write(str(out/'ioc-doom.iso'))
iso.close()
print('DOOM disc bytes:',(out/'ioc-doom.iso').stat().st_size)
