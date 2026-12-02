"""Compile the complete oASM source set for Cleanroom and remap against the Forge hierarchy."""
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import zipfile

root = Path(__file__).resolve().parent
build = root / "build"
classpath = Path(sys.argv[1]).read_text().strip()
cleanroom = Path(os.environ.get("CLEANROOM_HOME", Path.home() / ".cleanroom"))
jdk = Path(os.environ["OASM_JDK25_HOME"]) if "OASM_JDK25_HOME" in os.environ else next(
    cleanroom.glob("java/*25*/**/bin/javac.exe")).parent.parent
install = Path(os.environ.get("CURSEFORGE_INSTALL", Path.home() / "curseforge/minecraft/Install"))
fart = install / "libraries/net/minecraftforge/ForgeAutoRenamingTool/0.1.22/ForgeAutoRenamingTool-0.1.22-all.jar"
asm = cleanroom / "relauncher/libraries/org/ow2/asm"
libs = [asm / module / "9.10.1" / f"{module}-9.10.1.jar" for module in
        ("asm", "asm-tree", "asm-commons", "asm-analysis", "asm-util")]
gradle = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle"))
mapping = gradle / "caches/minecraft/de/oceanlabs/mcp/mcp_snapshot/20171003/1.12.2/srgs/mcp-srg.srg"
target = Path(os.environ.get("OASM_OUTPUT_JAR",
    build / "libs/OpenAssembly-1.12.2-1.0.0-java25.jar"))

def run_argfile(tool, args, work):
    def quote(value):
        return '"' + str(value).replace(chr(92), chr(92)*2).replace('"', chr(92)+'"') + '"'
    argfile = work / "args.txt"
    argfile.write_text("\n".join(map(quote,args)), encoding="utf-8")
    subprocess.run([jdk / "bin" / (tool+".exe"), "@"+str(argfile)], check=True)

with tempfile.TemporaryDirectory(dir=build) as temp:
    work = Path(temp)
    classes = work / "classes"
    classes.mkdir()
    run_argfile("javac", ["--release","25","-proc:none","-encoding","UTF-8","-g","-cp",classpath,
                          "-d",classes,*sorted((root/"src/industrialOc/java").rglob("*.java"))],work)
    raw = work / "compiled.jar"
    with zipfile.ZipFile(raw,"w",zipfile.ZIP_DEFLATED) as out:
        out.writestr("META-INF/MANIFEST.MF","Manifest-Version: 1.0\r\n\r\n")
        for folder in (classes,root/"src/industrialOc/resources"):
            for entry in sorted(folder.rglob("*")):
                if entry.is_file():
                    out.write(entry,entry.relative_to(folder).as_posix())
    remapped = work / "remapped.jar"
    args = ["-cp",os.pathsep.join(map(str,[*libs,fart])),"net.minecraftforge.fart.Main","--input",raw,
            "--output",remapped,"--names",mapping,"--threads","4"]
    for entry in dict.fromkeys(classpath.split(os.pathsep)):
        if Path(entry).is_file() and entry.endswith(".jar"):
            args.extend(["--lib",entry])
    run_argfile("java",args,work)
    with zipfile.ZipFile(remapped) as jar:
        compiled=[n for n in jar.namelist() if n.endswith(".class")]
        assert compiled and all(jar.read(n)[:8]==bytes.fromhex("cafebabe00000045") for n in compiled)
    target.parent.mkdir(exist_ok=True)
    # Retain only compiled classes and project resources, excluding remapper diagnostics.
    with zipfile.ZipFile(raw) as source, zipfile.ZipFile(remapped) as mapped, zipfile.ZipFile(work/"release.jar","w",zipfile.ZIP_DEFLATED) as out:
        for name in source.namelist():
            out.writestr(name,mapped.read(name) if name.endswith(".class") else source.read(name))
    raw.replace(Path(os.environ.get("OASM_DEVELOPMENT_JAR", build/"openassembly-java25"/"development.jar")))
    (work/"release.jar").replace(target)
    print(f"Verified {len(compiled)} Java 25 classes in {target}")

