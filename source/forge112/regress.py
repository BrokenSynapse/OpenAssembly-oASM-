"""Use the same regression vectors as Forge, with legacy names for Minecraft NBT calls."""
from package import *
tests=p/'tests'
media=mods.parents[1]/'Forge 1.20.1 Test Instance/config/OpenAssembly/media'
cp=os.pathsep.join([str(w/'tests'),str(target),(w/'cp').read_text(),*map(str,mods.rglob('config-*.jar'))])
(w/'classpath').write_text('-cp\n"'+cp.replace('\\','/')+'"')
def regression():
 options='@'+str(w/'classpath')
 r=subprocess.run([jdk/'javac','-encoding','utf8','-proc:none',options,'-d',w/'tests',*sorted(tests.glob('*.java'))],stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
 (w/'testcompile.log').write_bytes(r.stdout)
 if r.returncode:print(r.stdout.decode('utf8','replace')[:800]);return 1
 args={'CampaignRegression':[media/'import/doom',media/'import/doom/extra'],'DesktopRegression':[media/'local-apc'],'PrivateMediaCheck':[media]}
 bad=0
 for f in sorted(tests.glob('*.java')):
  if len(sys.argv)>1 and f.stem not in sys.argv[1:]:continue
  r=subprocess.run([jdk/'java','-Xmx3G','-ea',options,'dev.industrialoc.'+f.stem,*args.get(f.stem,[])],cwd=p,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=140)
  result=r.stdout.decode('utf8','replace').replace(str(Path.home()),'<home>').replace(Path.home().as_posix(),'<home>')
  (w/(f.stem+'.log')).write_text('Exit code '+str(r.returncode)+'\n'+result,encoding='utf8')
  print(f.stem,r.returncode, result[-270:] if r.returncode else '',flush=True)
  bad+=int(r.returncode!=0)
 return bad
if __name__=='__main__':sys.exit(regression())
