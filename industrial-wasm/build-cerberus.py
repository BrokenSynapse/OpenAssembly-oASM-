"""Build the standalone Cerberus guest and blank-drive installation disc."""
import io
import json
import struct
import subprocess
import tarfile
import pycdlib
from wasmtime import wat2wasm
from cerberus_stitch_build import editor_source
from build import ROOT, OUT, SDK

def archive(*files):
    stream = io.BytesIO()
    with tarfile.open(fileobj=stream, mode="w", format=tarfile.USTAR_FORMAT) as tar:
        for name, payload in files:
            entry = tarfile.TarInfo(name)
            entry.uname = "Cerberus"
            entry.size = len(payload)
            tar.addfile(entry, io.BytesIO(payload))
    return stream.getvalue()

OUT.mkdir(exist_ok=True)
core = bytes(wat2wasm((ROOT / "stitch/core.wat").read_text()))
editor = editor_source(ROOT, OUT, core).replace("cerberus_prompt_line", "stitch_prompt_line")
(OUT / "stitch_inline.h").write_text(editor)
art = (ROOT / "art/fastfetch/cerberus-hd.txt").read_text(encoding="ascii")
(OUT / "cerberus_fetch_art.h").write_text(
    "static const char fetch_art[] =\n" +
    "\n".join(json.dumps(row + "\n") for row in art.splitlines()) + ";\n",
    encoding="ascii",
)

clang = SDK / "bin/clang.exe"
entry = "-Wl,--export=industrial_main,--strip-all"
guest = OUT / "cerberus.wasm"
installer = OUT / "cerberus-install.wasm"
subprocess.run([clang, "-Os", "-DCERBERUS", "-DSTITCH_INLINE", "-I"+str(OUT), *["-Wl,--wrap=__imported_wasi_snapshot_preview1_"+n for n in ("clock_time_get","fd_write","fd_close","fd_seek")], "-mexec-model=reactor", entry,
                ROOT/"guest/cerberus.c", ROOT/"python-runtime/ioc_wasi.c", "-o", guest], check=True)
subprocess.run([clang, "-Os", "-nostdlib", "-Wl,--no-entry", entry,
                ROOT/"guest/cerberus_install.c", "-o", installer], check=True)
programs = [("home/readme", b"Cerberus native WASM shell. Type help.\n")]
for name, status in (("true",0),("false",1)):
    binary = OUT / (name+".wasm")
    subprocess.run([clang, "-Os", "-nostdlib", "-Wl,--no-entry", entry,
                    "-DEXIT_STATUS="+str(status), ROOT/"guest/status.c", "-o", binary], check=True)
    programs.append(("bin/"+name+".wasm", binary.read_bytes()))
disk = bytearray(512)
for index,(kind,content) in enumerate([(0xda,archive(("boot.wasm",guest.read_bytes()))),
                                       (0xdb,archive(*programs))]):
    record = 446+index*16
    disk[record+4] = kind
    struct.pack_into("<II",disk,record+8,len(disk)//512,len(content)//512)
    disk.extend(content)
disk[510:512] = b"\x55\xaa"
iso = pycdlib.PyCdlib()
iso.new(vol_ident="CERBERUS")
for name,data in [("BOOT",installer.read_bytes()),("CATALOG",struct.pack("<I",len(disk))+bytes(508)+disk)]:
    iso.add_fp(io.BytesIO(data),len(data),iso_path="/"+name+".BIN;1")
iso.write(str(ROOT.parent/"src/industrialOc/resources/assets/industrialoc/wasm/cerberus.iso"))
iso.close()
