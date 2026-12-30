"""Rebuild the Cleanroom package with current guest payloads and legacy block models."""
from compile import *
import json, re
modern=p.parent/'forge120/out/OpenAssembly-1.20.1-1.0.17.jar'
if not modern.exists():modern=p.parents[1]/'releases/1.20.1'/modern.name
target=p/'out/OpenAssembly-1.12.2-1.0.17.jar'
target.parent.mkdir(exist_ok=True)
a='assets/industrialoc/'
classes=w/'classes'
def package():
 with zipfile.ZipFile(base) as src,zipfile.ZipFile(modern) as new:
  # Remove obsolete nested classes as well as replaced top-level classes.
  replaced={i.relative_to(p/'src').with_suffix('').as_posix() for i in (p/'src').rglob('*.java')}
  data={k:src.read(k) for k in src.namelist() if not k.endswith('/') and not (k.endswith('.class') and k[:-6].split('$')[0] in replaced)}
  for f in classes.rglob('*.class'):
   k=f.relative_to(classes).as_posix()
   if k[:-6].split('$')[0] in replaced:data[k]=f.read_bytes()
  for k in new.namelist():
   if k.startswith(('META-INF/prboom/',a+'wasm/',a+'private/',a+'apc/',a+'sounds/drives/')) or k in (a+'hardware-items.json',a+'sounds.json'):
    if not k.endswith('/'):data[k]=new.read(k)
  model=a+'models/item/magtech_x30k.json'
  data[model]=new.read(model).replace(b'industrialoc:item/',b'industrialoc:items/')
  data[a+'textures/items/hardware/magtech_x30k.png']=new.read(a+'textures/item/hardware/magtech_x30k.png')
  data[a+'lang/en_us.lang']+=b'\nitem.industrialoc.magtech_x30k.name=Magtech X30K\nindustrialoc.details.magtech_x30k=Experimental 24 MiB dual-actuator hybrid HDD with 64 KiB flash cache.\n'
  assert not any(k.lower().endswith(('.wad','.pak','.sav','.pk3')) for k in data)
  with zipfile.ZipFile(target,'w',8) as z:
   for k,b in sorted(data.items()):
    entry=zipfile.ZipInfo(k,(2026,1,1,0,0,0));entry.compress_type=8
    z.writestr(entry,b)
 subprocess.run([jdk/'java','-cp',asm,p/'LinkCheck.java',target],check=True)
if __name__=='__main__':package()
