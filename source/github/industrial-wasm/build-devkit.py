"""Build oASM guest tools from pinned upstream sources in build/."""
from pathlib import Path
import subprocess as sp, shutil, sys, struct, io, tarfile
import pycdlib
root=Path(__file__).resolve().parent; build=root.parent/'build'; out=build/'industrial-wasm/devkit';out.mkdir(parents=True,exist_ok=True)
src=root/'devkit'; tools=build/'devkit-c2wasm'; engine=build/'devkit-engine'
for repo,url,rev in [(tools,'https://github.com/divsmith/c2wasm','4a688fe5bac3405cbbd17ebf3dbb1863a1420961'),(engine,'https://github.com/wasm3/wasm3','28ecb9af6d2040e474a70f7cb7f43666740141fb')]:
    if not repo.exists():
        sp.run(['git','clone',url,repo],check=True);sp.run(['git','-C',repo,'checkout','--detach',rev],check=True)
    assert sp.check_output(['git','-C',repo,'rev-parse','HEAD'],text=True).strip()==rev
clang=build/'wasi-sdk-34.0-x86_64-windows/bin/clang.exe'
def cc(*args):sp.run([clang,'-Os','-Wno-incompatible-pointer-types',*args],check=True)
# Shrink the compiler's default 32 MiB output memory to match oASM machines.
tree=out/'c2wasm';shutil.copytree(tools/'src',tree,dirs_exist_ok=True)
p=tree/'codegen_wat.c';p.write_text(p.read_text().replace(') 512)',') 16)'))
cc('-Dmain=compiler_main','-c',tree/'c2wasm.c','-o',out/'compiler.o')
(out/'cc-main.c').write_text('extern int binary_mode,compiler_main(void); int main(void){binary_mode=1;return compiler_main();}')
cc(out/'compiler.o',tree/'file_io.c',out/'cc-main.c','-Wl,--strip-all','-o',out/'CC.WAS')
cc(tree/'assembler_main.c','-Wl,--strip-all','-o',out/'ASM.WAS')
if '--tools-only' in sys.argv:sys.exit()
engine_src=out/'engine'
shutil.copytree(engine/'source',engine_src,dirs_exist_ok=True)
p=engine_src/'m3_exec_defs.h'
s=p.read_text()
p.write_text(s[:s.index('#define nextOpDirect')] + (src/'dispatch.h').read_text() + s[s.index('d_m3EndExternC'):])
p=engine_src/'m3_env.c'
p.write_text(p.read_text()+'\nDevkitDispatch devkit_dispatch;\n')
p=engine_src/'m3_exec.h'
s=p.read_text().replace('    nextOpDirect();\n}\n\n#define d_m3Commutative', '    return RunCode(d_m3OpAllArgs);\n}\n\n#define d_m3Commutative')
# A child runs synchronously. Its loop backedges can branch directly. The
# outer oASM VM still budgets instructions and snapshots all child state.
start=s.index('d_m3Op(Loop)'); end=s.index('#if d_m3HasExceptionHandling', start)
s=s[:start]+'d_m3Op(Loop) { d_m3ClearRegisters; nextOp(); }\n\n'+s[end:]
start=s.index('d_m3Op(ContinueLoop)');end=s.index('#if d_m3HasStackSwitching',start)
s=s[:start]+s[start:end].replace('return loopId;', 'd_m3ClearRegisters; jumpOp((pc_t)loopId);')+s[end:]
p.write_text(s)
cc('-I',engine_src,'-I',root/'guest','-Dd_m3MaxLinearMemoryPages=192','-Dd_m3LogOutput=0',
   '-Dd_m3MaxNativeStack=131072','-Dd_m3PreloadNextOp=0','-Dd_m3HasStackSwitching=0','-Wl,-z,stack-size=524288','-mexec-model=reactor','-Wl,--export=industrial_main,--strip-all',
   src/'shell.c',src/'process.c',*[p for p in sorted(engine_src.glob('m3_*.c')) if not p.name.startswith('m3_api')],'-o',out/'SYSTEM.WAS')
fs={'SYSTEM.WAS':(out/'SYSTEM.WAS').read_bytes(),'ASM.WAS':(out/'ASM.WAS').read_bytes(),'CC.WAS':(out/'CC.WAS').read_bytes(),
    'IOC.H':(root/'guest/industrial.h').read_bytes(),'PERIPH.H':(root/'guest/peripheral.h').read_bytes(),
    'ABI.TXT':(root/'BOOT-ABI.md').read_bytes(),'WASM3.TXT':(engine/'LICENSE').read_bytes(),'C2WASM.TXT':(tools/'README.md').read_bytes()}
cc('-I',root/'guest','-nostdlib','-Wl,--no-entry,--export=industrial_main,--strip-all',root/'tests/pixels.c','-o',out/'PIXELS.WAS')
fs['VIDEO.TXT']=(root/'GRAPHICS.md').read_bytes()
fs['PIXELS.WAS']=(out/'PIXELS.WAS').read_bytes()
cc('-I',root/'guest','-nostdlib','-Wl,--no-entry,--export=industrial_main,--strip-all',root/'tests/hdpixels.c','-o',out/'HDPIXELS.WAS')
fs['HDPIXELS.WAS']=(out/'HDPIXELS.WAS').read_bytes()
fs['HDPIXELS.C']=(root/'tests/hdpixels.c').read_bytes()
fs['PIXELS.C']=(root/'tests/pixels.c').read_bytes()
fs['GRAPHICS.H']=(root/'guest/graphics.h').read_bytes()
for p in (src/'media').iterdir():fs[p.name]=p.read_bytes()
# HDD boot archive and append-only oASM data partition. Installable image is ordinary disc data.
tar=io.BytesIO()
with tarfile.open(fileobj=tar,mode='w',format=tarfile.USTAR_FORMAT) as archive:
    ent=tarfile.TarInfo('boot.wasm');ent.size=len(fs['SYSTEM.WAS']);ent.uname='oASM DevKit';archive.addfile(ent,io.BytesIO(fs['SYSTEM.WAS']))
archive=tar.getvalue();start=1+len(archive)//512;mbr=bytearray(512)
for i,(kind,lba,count) in enumerate([(0xda,1,start-1),(0xdb,start,32768-start)]):
    p=446+i*16;mbr[p]=128 if not i else 0;mbr[p+4]=kind;struct.pack_into('<II',mbr,p+8,lba,count)
mbr[510:]=b'\x55\xaa'
disk=mbr+archive
for name,data in fs.items():
    if name=='SYSTEM.WAS':continue
    path=('/'+name.lower()).encode();record=struct.pack('<H',len(path))+path+struct.pack('<I',len(data))+data
    disk+=struct.pack('<I',len(record))+record+b'\0'*(-len(record)%4)
fs['INSTALL.IMG']=bytes(disk)+bytes(-len(disk)%512)
iso=pycdlib.PyCdlib();iso.new(vol_ident='OASM_DEVKIT')
streams=[]
for name,data in fs.items():
    streams.append(io.BytesIO(data));iso.add_fp(streams[-1],len(data),iso_path='/'+name+';1')
dest=root.parent/'src/industrialOc/resources/assets/industrialoc/wasm/devkit.iso';iso.write(str(dest));iso.close()
assert dest.stat().st_size<=25000000
print(dest,dest.stat().st_size)

