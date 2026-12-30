from pathlib import Path as P
import zipfile,os,sys
os.chdir(P(__file__).parent)
game='librequake' if '--libre' in sys.argv else 'quake'
out=P(sys.argv[sys.argv.index('--out')+1]) if '--out' in sys.argv else P('../../../packages/native')/game
out.mkdir(exist_ok=True,parents=True)
data=P('full.bin').read_bytes()
manifest=f'APC2\n{game}\n1.0\nhome/{game}.wasm\n\n\n{len(data)}\n'
for at in range(0,len(data),1<<20):
 part=data[at:at+(1<<20)]
 (out/f'1.0.apc.{at>>20:02}').write_bytes(part)
 h=2166136261
 for b in part:h=((h^b)*16777619)&0xffffffff
 manifest+=f'{h:08x}\n'
(out/'1.0.apc').write_bytes(manifest.encode()+P(game+'.wasm').read_bytes()+b"\x00\x09\x08apc.data")
z=zipfile.ZipFile(P.home()/'Downloads/full.zip')
print([n for n in z.namelist() if 'COPYING' in n])
(out/'COPYING-LibreQuake.txt').write_bytes(z.read('full/id1/docs/COPYING'))

