from pathlib import Path as P
import subprocess,sys,re,os
import tempfile, oasm_menu
os.chdir(P(__file__).parent)
def part(file,*ranges):
 a=P(file+'.c').read_text().splitlines()
 return '\n'.join('\n'.join(a[i-1:j]) for i,j in ranges)+'\n'
P('base.c').write_text(part('common',(1,1775)))
P('collision.c').write_text(part('gl_model',(1,29),(45,49),(143,255),(469,469),(948,959),(1427,1495),(1549,1599),(1613,1656),(1700,1740),(1923,2061),(2150,2182),(2207,2243)))
cc=os.getenv('WASI_CC','../../../build/wasi-sdk-34.0-x86_64-windows/bin/clang.exe')
tmp=tempfile.TemporaryDirectory()
private='--private' in sys.argv
oasm_menu.build(P(tmp.name),part,private)
maps=re.findall(r'"([a-z0-9_]+)"',P('levels.h').read_text())
if '--apc' not in sys.argv:maps=[name for name in maps if name.startswith('lq_e0m')]
(P(tmp.name)/'oasm_maps.h').write_text(','.join('"'+name+'"' for name in maps))
sources='base mathlib zone sv_main sv_user sv_move sv_phys world pr_cmds pr_exec pr_edict cvar crc miniz strlcpy strlcat port'.split()
flags='-O2 -fno-strict-aliasing -fwrapv -std=gnu11 -Wno-everything -DCERBERUS -DMINIZ_NO_TIME -DMINIZ_NO_STDIO -DMINIZ_NO_ARCHIVE_APIS -I. -I../../guest -mbulk-memory -mexec-model=reactor -Wl,--export=industrial_main,--strip-all,-z,stack-size=131072,--error-limit=0'.split()
flags+=['-DOASM_QUAKE','-I'+tmp.name]
if '--apc' in sys.argv:flags+=['-DOASM_APC','-O3']
if private:flags+=['-DOASM_PRIVATE']
if '--libre' in sys.argv:flags+=['-DOASM_LIBRE']
if '--maps' in sys.argv:flags+=['-DCHECK_ALL','-Wl,--max-memory=20971520']
if "--test" in sys.argv:flags.extend(["-DCHECK_MAPS","-Wl,--max-memory=8388608","-Wl,-Map=iron.map"])
sys.exit(subprocess.call([cc,*flags,*[s+'.c' for s in sources],'../../wasi/ioc_wasi.c','-o','private-check.wasm' if private and '--maps' in sys.argv else 'private.wasm' if private else 'librequake.wasm' if '--libre' in sys.argv else 'check.wasm' if '--test' in sys.argv else 'quake.wasm' if '--apc' in sys.argv else 'iron.wasm']))
