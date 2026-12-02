from pathlib import Path
import io,struct,subprocess
import pycdlib,wasmtime
from build import ROOT,SDK,OUT
base=ROOT/'stitch'
wasm=wasmtime.wat2wasm((base/'core.wat').read_text())
files={'/usr/share/stitch/stitch.wasm':bytes(wasm),'/usr/share/stitch/adapter.txt':(base/'ADAPTER.md').read_bytes()}
for p in (base/'openos').glob('*.lua'):
    if p.name=='boot.lua':
        files['/boot/99_stitch.lua']=p.read_bytes();continue
    files[('/bin/' if p.stem in ('stitch','stitch-edit') else '/lib/stitch/')+p.name]=p.read_bytes()
# Use the OpenOS evaluator and its persistent environment for interactive Lua.
repl=(ROOT.parent.parent/'opencomputers/src/main/resources/assets/opencomputers/loot/openos/lib/core/lua_shell.lua').read_text()
head,loop=repl.split('while term.isAvailable() do\n',1)
evaluate=loop[loop.index('  local code, reason'):].removesuffix('end\n')
assert evaluate.endswith('  end\n')
entry="""if select("#",...)>0 then return assert(loadfile("/bin/lua.lua"))(...) end
"""
# LTS uses yellow for its Lua prompt.
head=head.replace(r'\27[32mlua> ',r'\27[33mlua> ')
files['/usr/share/stitch/bin/lua.lua']=(entry+head+
    'require("stitch.session").session(require("stitch.adapter"), {language="lua",prompt=env._PROMPT,submit=function(command)\n'+
    evaluate+'  return true\nend})\n').encode()
for p in (base/'data').iterdir():
    if p.suffix=='.art':continue
    folder={'.art':'art','.stlang':'languages','.theme':'themes'}[p.suffix]
    files['/usr/share/stitch/'+folder+'/'+p.name]=p.read_bytes()
files["/usr/share/stitch/bin/clear.lua"]=(ROOT/"guest/clear.lua").read_bytes()
installer=(ROOT/'guest/disc-install.lua').read_bytes()
files['/bin/disc-install.lua']=installer
package=b'IOC1'+struct.pack('<H',len(files))
for path,data in sorted(files.items()):
    name=path.encode()
    previous={'/boot/99_stitch.lua':(213,0xc4db1f5b),'/bin/stitch.lua':(1476,0x4cd330fb),'/bin/disc-install.lua':(3319,0xdcc7c373),'/lib/stitch/session.lua':(7271,0xe9b00129),'/lib/stitch/adapter.lua':(3223, 1826592683),'/lib/stitch/core.lua':(4533, 3214353981),'/usr/share/stitch/adapter.txt':(5712,0x00531bf7)}.get(path,(0xffffffff,0))
    package+=struct.pack('<H',len(name))+name+struct.pack('<I',len(data))+data+struct.pack('<II',*previous)
del files['/bin/disc-install.lua']  # Shared OpenOS utility is outside the boot installer's ownership.
table=bytearray(struct.pack('<4sI',b'LTS1',len(files))+bytes(16*len(files)))
for i,(path,data) in enumerate(sorted(files.items())):
    name=path.encode();record=struct.pack('<H',len(name))+name+struct.pack('<I',len(data))+data;at=len(table)
    table+=struct.pack('<I',len(record))+record+bytes(-len(record)%4)
    original_at=len(table)
    original_size=0xffffffff
    if path in ('/lib/stitch/core.lua','/lib/stitch/adapter.lua'):
        original=(ROOT/'guest/upgrade-baselines'/('fetch-'+path.split('/')[-1])).read_bytes()
        original_size=len(original)
        table+=original
    struct.pack_into('<IIII',table,8+16*i,at,original_at,original_size,0)
boot=OUT/'stitch-install.wasm'
subprocess.run([SDK/'bin/clang.exe','-Os','-nostdlib','-DSTITCH_PACKAGE','-DPACKAGE_NAME="Stitch"','-Wl,--no-entry,--strip-all,--export=industrial_main',ROOT/'guest/lts_cd.c','-o',boot],check=True)
iso=pycdlib.PyCdlib();iso.new(vol_ident='STITCH');streams=[]
disc_data=[('THEME.CFG',(base/'data/default.theme').read_bytes())]
for name in ('lua','c','assembly','shell'):
    disc_data.append((name.upper()+'.LNG',(base/'data'/(name+'.stlang')).read_bytes()))
theme=dict(line.split('=') for line in (base/'data/default.theme').read_text().splitlines())
keywords=next(line[9:].split() for line in (base/'data/python.stlang').read_text().splitlines() if line.startswith('keywords='))
adapter=(base/'burmese.py').read_bytes()+(
    "\nTHEME = "+repr({k:int(v,16) for k,v in theme.items()})+
    "\nKEYWORDS = "+repr(tuple(keywords))+
    "\nKEY, IMPORTS = load_key("+repr(bytes(wasm))+")\n").encode()
disc_data.append(('STITCH.PY',adapter))
for name,data in disc_data+[('PACKAGES.IDX',b'stitch PACKAGE.BIN\n'),('PACKAGE.BIN',package),('BOOT.BIN',boot.read_bytes()),('CATALOG.BIN',table),('STITCH.WAS',wasm),('ADAPTER.TXT',(base/'ADAPTER.md').read_bytes())]:
    streams.append(io.BytesIO(data));iso.add_fp(streams[-1],len(data),iso_path='/'+name+';1')
target=ROOT.parent/'src/industrialOc/resources/assets/industrialoc/wasm/stitch.iso';iso.write(str(target));iso.close()
# Existing HDDs can bootstrap the guest installer from the ISO system area.
assert len(installer)<=4096
with target.open('r+b') as image:
    image.write(installer.ljust(4096,b' '))
print('WASM bytes',len(wasm),'Installed file bytes',sum(map(len,files.values())),'ISO bytes',target.stat().st_size)
