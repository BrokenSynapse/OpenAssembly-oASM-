"""Build the three Forge 47.4.29 mods against an installed Modrinth instance."""
from pathlib import Path
import argparse, hashlib, json, os, shutil, subprocess, sys, urllib.request, zipfile
import names

p=names.p
work=names.work
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument("legacy",type=Path,help="directory with the matching 1.12.2 release jars")
parser.add_argument("--profile",type=Path,default=names.profile)
parser.add_argument("--jdk",type=Path,default=os.environ.get("JAVA_HOME"))
parser.add_argument("--asm",default=os.environ.get("ASM_CP"),help="classpath containing ASM core and commons")
args=parser.parse_args()
os.chdir(p)
if not args.jdk or not args.asm:
    parser.error("set JAVA_HOME and ASM_CP or supply --jdk and --asm")
names.profile=args.profile.resolve()
work.mkdir(exist_ok=True)
def require(data,expected):
    digest=hashlib.new("sha256" if len(expected)==64 else "sha1",data).hexdigest()
    if digest!=expected.lower():raise ValueError("Input checksum mismatch: "+digest)
def fetch(path,url,expected):
    if not path.exists():
        with urllib.request.urlopen(url,timeout=90) as r:data=r.read()
        require(data,expected)
        path.write_bytes(data)
    require(path.read_bytes(),expected)
for key,label,namespace,sha in [
    ("oa","OpenAssembly","industrialoc","7a0dac73c622d0abc672fc416b127e0a62dfbcb6aaa4a8a210edd14b0a2adb03"),
    ("lex","Leviathan-Exchange","superconductingwire","9a1fc8692b6250e174bdb924da86b4cd2b5fec65249bf95c8c2cded4adea9da2")]:
    path=p.parent/'forge112/inputs/host.zip' if key=='oa' else args.legacy/(label+"-1.12.2-1.0.0.jar")
    require(path.read_bytes(),sha)
    with zipfile.ZipFile(path) as z:
        for name in z.namelist():
            if name.startswith("assets/"+namespace+"/"):z.extract(name,work/key)
mapping=json.loads((names.meta/'versions'/names.version/(names.version+'.json')).read_text())['downloads']['client_mappings']
fetch(work/'moj.txt',mapping['url'],mapping['sha1'])
fetch(work/'annotations.jar',"https://repo.maven.apache.org/maven2/org/jetbrains/annotations/24.1.0/annotations-24.1.0.jar",
      "27a770dc7ce50500918bb8c3c0660c98290630ec796b5e3cf6b90f403b3033c6")
names.gen()
java=[args.jdk/'bin/java',"-cp",args.asm,"Names.java"]
subprocess.run(java,check=True)
source=sorted(Path("src").rglob("*.java"))
(work/"files").write_text("\n".join('"'+f.as_posix()+'"' for f in source))
import tempfile
classes=Path(tempfile.mkdtemp(dir=work)).relative_to(p)
prod=Path(tempfile.mkdtemp(dir=work)).relative_to(p)
cp=(work/'cp').read_text().strip()+os.pathsep+str(work/'annotations.jar')
subprocess.run([args.jdk/'bin/javac','--release','17','-J-Xmx3g','-encoding','utf-8','-proc:none','-cp',cp,'-d',classes,'@work/files'],check=True)
subprocess.run(java+[classes,prod],check=True)
(work/'prod').write_text(prod.name)
(work/'last').write_text(classes.as_posix())
subprocess.run([sys.executable,'package_mods.py','lea','lex','oa'],check=True)
