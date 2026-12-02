"""Assemble a sector-aligned oASM boot disk and guest system partition."""
import io
import os
from pathlib import Path
import struct
import tarfile
import subprocess
import pycdlib

root = Path(__file__).resolve().parents[2]
build = root / "build"
def archive(files, owner):
    buffer = io.BytesIO()
    with tarfile.open(fileobj=buffer, mode="w", format=tarfile.USTAR_FORMAT) as tar:
        for name, data in files:
            header = tarfile.TarInfo(name)
            header.uname = owner
            if name == "boot.wasm":
                header.gname = "IOC-T4-editor-2"
            header.size = len(data)
            tar.addfile(header, io.BytesIO(data))
    return buffer.getvalue()

boot = archive([("boot.wasm", (build / "burmese-boot.wasm").read_bytes())], "Burmese")
osroot = root / "industrial-wasm/burmese"
files = [(p.relative_to(osroot).as_posix(), p.read_bytes()) for p in sorted(osroot.rglob("*.py"))]
for name, status in (("true",0),("false",1)):
    module = build / ("burmese-"+name+".wasm")
    subprocess.run([build/"wasi-sdk-34.0-x86_64-windows/bin/clang.exe", "-Os", "-nostdlib",
                    "-Wl,--no-entry,--export=industrial_main,--strip-all", "-DEXIT_STATUS="+str(status),
                    root/"industrial-wasm/guest/status.c", "-o",module],check=True)
    files.append(("bin/"+name+".wasm",module.read_bytes()))
files.append(("lib/fastfetch-hd.txt", (root / "industrial-wasm/art/fastfetch/burmese-hd.txt").read_bytes()))
files += [("lib/python3.15/LICENSE", (build/"python315-wasi/LICENSE").read_bytes()), ("boot/hashseed", os.urandom(4)), ("home/.keep", b"")]
stdlib = build / "python315-wasi/lib/python3.15"
for p in sorted(stdlib.rglob("*.py")):
    rel = p.relative_to(stdlib)
    if len(rel.parts) == 1 or rel.parts[0] in ("pathlib","encodings","collections","importlib","re","json","_pyrepl"):
        files.append(("lib/python3.15/" + rel.as_posix(), p.read_bytes()))
data = archive(files, "Burmese")
disk = bytearray(512)
for index, (kind, start, length) in enumerate([(0xda, 1, len(boot)//512),
                                              (0xdb, 1+len(boot)//512, len(data)//512)]):
    pos = 446+16*index
    disk[pos+4] = kind
    struct.pack_into("<II", disk, pos+8, start, length)
disk[510:] = b"\x55\xaa"
disk.extend(boot)
disk.extend(data)
if len(disk)>16<<20:
    raise ValueError("Distribution exceeds oASM HDD capacity")
(build / "burmese-hdd.img").write_bytes(disk)

def disc(name, source, payload):
    shell = build / (name + "-installer.wasm")
    subprocess.run([build / "wasi-sdk-34.0-x86_64-windows/bin/clang.exe", "-O2", "-nostdlib",
                    "-Wl,--no-entry", "-Wl,--export=industrial_main", Path(__file__).with_name(source),
                    "-o", shell], check=True)
    iso = pycdlib.PyCdlib()
    iso.new(vol_ident=name.upper())
    for entry, blob in [("BOOT", shell.read_bytes()), ("CATALOG", struct.pack("<I",len(payload))+bytes(508)+payload)]:
        iso.add_fp(io.BytesIO(blob),len(blob),iso_path="/"+entry+".BIN;1")
    iso.write(str(build/(name+".iso")))
    iso.close()

disc("burmese", "installer.c", disk)
assets = root / "src/industrialOc/resources/assets/industrialoc/wasm"
(assets / "burmese.iso").write_bytes((build / "burmese.iso").read_bytes())
