"""Build the immutable installation CD from its guest shell and boot images."""
from pathlib import Path
import io
import subprocess
import pycdlib

root = Path(__file__).resolve().parent
build = root.parent / "build"
assets = root.parent / "src/industrialOc/resources/assets/industrialoc/wasm"
shell = build / "industrial-wasm/cd_shell.wasm"
import argparse
import struct
parser = argparse.ArgumentParser()
parser.add_argument("--image", action="append", metavar="LABEL=MODULE")
parser.add_argument("--output", type=Path, default=assets/"install.iso")
parser.add_argument("--data-partition", action="store_true")
parser.add_argument("--blank-only", action="store_true")
args = parser.parse_args()
subprocess.run([build / "wasi-sdk-34.0-x86_64-windows/bin/clang.exe", "-O2", *(["-DDATA_PARTITION"] if args.data_partition else []), *(["-DBLANK_ONLY"] if args.blank_only else []), "-nostdlib",
                "-Wl,--no-entry", "-Wl,--export=industrial_main", root / "guest/cd_shell.c",
                "-o", shell], check=True)

images = [(name, Path(path).read_bytes()) for name, path in (v.split("=", 1) for v in args.image)] if args.image else [
    ("IndustrialOS", (assets/"system.wasm").read_bytes()), ("RAM recovery", (assets/"recovery.wasm").read_bytes())]
if not 1 <= len(images) <= 4:
    raise ValueError("Supply one to four volumes")
records = bytearray(struct.pack("<I",len(images)))
payload = bytearray()
for name,data in images:
    label = name.encode("ascii")
    if len(label)>31 or not data.startswith(b"\0asm") or len(data)>(8 << 20):
        raise ValueError("Invalid volume label or WASM image")
    records.extend(struct.pack("<II32s", len(data),4+40*len(images)+len(payload),label))
    payload.extend(data)
    payload.extend(bytes((-len(payload))%512))
iso = pycdlib.PyCdlib()
iso.new(vol_ident="OPENASSEMBLY_INSTALL")
streams = []
for name,data in [("BOOT",shell.read_bytes()),("CATALOG",records+payload)]:
    streams.append(io.BytesIO(data))
    iso.add_fp(streams[-1],len(data),iso_path="/"+name+".BIN;1")
iso.write(str(args.output))
iso.close()
