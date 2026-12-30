"""Compile OpenAssembly's Cleanroom compatibility layer against the pinned 1.12.2 host."""
from pathlib import Path
import os,sys,subprocess,zipfile,shutil
p=Path(__file__).resolve().parent
w=p/'work'; w.mkdir(exist_ok=True)
old=p.parent/'forge120/work/dist/1.12.2'
if not old.is_dir():old=p.parents[1]/'releases/1.12.2'
base=p/'inputs/host.zip'
mods=Path(os.environ['APPDATA'])/'ModrinthApp/profiles/Mod Testing Pack/mods'
clean=Path.home()/'.cleanroom'
jdk=Path(os.environ['JAVA_HOME'])/'bin'
libs=clean/'relauncher/libraries'
forge=next(clean.rglob('cleanroom-*-universal.jar'))
asm=os.pathsep.join(map(str,(libs/'org/ow2/asm').rglob('*.jar')))
def build():
 if not (w/'mapped.jar').exists() or (w/'mapped.jar').stat().st_mtime < (p/'MapClient.java').stat().st_mtime:
  subprocess.run([jdk/'java','-cp',asm,p/'MapClient.java',forge,next(clean.rglob('minecraft-1.12.2.jar')),w/'mapped.jar'],check=True)
 deps=[base,w/'mapped.jar',forge,*mods.glob('OpenComputers-MC1.12.2*.jar'),*mods.glob('scalar*.jar'),*mods.glob('jei*.jar'),*mods.glob('CoFHCore*.jar'),*old.glob('Leviathan-Energy*.jar'),*libs.rglob('*.jar'),*clean.rglob('lwjgly*.jar')]
 if not (w/'forge-api.jar').exists():
  subprocess.run([jdk/'java','-cp',asm,p/'MapClient.java',forge,next(clean.rglob('minecraft-1.12.2.jar')),w/'forge-api.jar','forge'],check=True)
 deps=[w/'forge-api.jar',*mods.glob('RedstoneFlux*.jar'),*mods.rglob('scala-library*.jar'),*deps]
 # Use an argument file so long Windows classpaths never hit the shell's command line limit.
 cp=os.pathsep.join(f.as_posix() for f in dict.fromkeys(deps))
 (w/'cp').write_text(cp)
 files=sorted((p/'src').rglob('*.java'))
 (w/'sources').write_text('"-cp"\n"'+cp+'"\n'+'\n'.join('"'+i.as_posix()+'"' for i in files))
 r=subprocess.run([jdk/'javac','-encoding','UTF-8','-proc:none','-Xmaxerrs','3000','-d',w/'classes','@'+str(w/'sources')],stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
 (w/'javac.log').write_bytes(r.stdout)
 print(r.stdout.decode('utf8','replace')[-680:])
 return r.returncode
if __name__=='__main__':sys.exit(build())
