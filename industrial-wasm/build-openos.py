"""Build the installed, read-only OpenOS system image from the local OC distribution."""
import argparse
import json
import re
import subprocess
import sys
import zipfile
from pathlib import Path
from build import BUILD, SDK, LUA, ROOT, OUT

parser = argparse.ArgumentParser()
parser.add_argument("oc_jar", type=Path)
parser.add_argument("--legacy-openos-test", action="store_true", help="also build the historical ISO in the test output directory")
parser.add_argument("--lua-src", type=Path, default=LUA, help="Lua release src directory")
args = parser.parse_args()
LUA=args.lua_src.resolve()
header=(LUA/"lua.h").read_text()
def version_part(part):
    match=re.search(r"^#define\s+LUA_VERSION_"+part+r'_N\s+(\d+)\b', header, re.M)
    if not match:
        raise ValueError("Unsupported Lua header version format")
    return match.group(1)
release="Lua "+".".join(version_part(p) for p in ("MAJOR","MINOR","RELEASE"))
prefix = "assets/opencomputers/loot/openos/"
with zipfile.ZipFile(args.oc_jar) as jar:
    files = {"/"+p[len(prefix):]:jar.read(p) for p in sorted(jar.namelist())
             if p.startswith(prefix) and not p.endswith("/")}
    files["/usr/share/licenses/OpenComputers"] = jar.read("LICENSE")
assert "/init.lua" in files
def array(name, data):
    return "static const unsigned char "+name+"[]={"+",".join(map(str,data))+"};\n"
def compile_image(profile, module, files):
    offset = 0
    records = []
    for path,data in files.items():
        records.append("{%s,%d,%d}" % (json.dumps(path), offset, len(data)))
        offset += len(data)
    (OUT/"openos_image.h").write_text(array("image", b"".join(files.values()))+
        array("profile",(ROOT/"guest/oc_profile.lua").read_bytes().replace(b"-- INSERT_COMPONENT_BUS",(ROOT/"guest/component_bus.lua").read_bytes()) + profile.read_bytes())+
        "static const struct {const char *path; unsigned start,size;} files[]={"+",".join(records)+"};")
    subprocess.run([SDK/"bin/clang.exe","-O2","-mllvm","-wasm-enable-sjlj","-mllvm","-wasm-use-legacy-eh=false",
        "-mexception-handling","-DL_tmpnam=32","-D_WASI_EMULATED_SIGNAL","-D_WASI_EMULATED_PROCESS_CLOCKS",
        "-I",LUA,"-I",OUT,ROOT/"guest/wasi_platform.c",ROOT/"guest/openos.c",
        *sorted(p for p in LUA.glob("*.c") if p.name not in ("lua.c","luac.c")),
        "-lwasi-emulated-signal","-lwasi-emulated-process-clocks","-lsetjmp","-mexec-model=reactor",
        "-Wl,--strip-all,--export=industrial_main","-o",module],check=True)

assets = ROOT.parent / "src/industrialOc/resources/assets/industrialoc/wasm"
for name in (("openos", "lua551") if args.legacy_openos_test else ("lua551",)):
    # The standalone guest carries program sources for optional installation.
    # Only the OpenOS distribution gets /init.lua and the OS startup scripts.
    contents = files if name=="openos" else {
        "/media"+path:data for path,data in files.items()
        if path.startswith(("/bin/","/lib/","/usr/share/licenses/"))}
    module = OUT/(name+".wasm")
    compile_image(ROOT/"guest"/(name+".lua"), module, contents)
    label = "OpenOS" if name=="openos" else release
    image = OUT/(name+".iso")
    subprocess.run([sys.executable, ROOT/"build-install-cd.py", "--image", label+"="+str(module),
                    "--output", image, *(["--data-partition"] if name=="lua551" else [])],check=True)
    if name == "lua551":
        (assets/(name+".iso")).write_bytes(image.read_bytes())
