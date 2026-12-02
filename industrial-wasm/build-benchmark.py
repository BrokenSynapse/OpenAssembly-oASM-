"""Build the BIOS-bootable RedBench M-Disc."""
import io
import subprocess
import pycdlib
from build import ROOT, OUT, SDK

program = OUT / "benchmark.wasm"
subprocess.run([SDK/"bin/clang.exe", "-O2", "-nostdlib", "-Wl,--no-entry,--strip-all,--export=industrial_main",
                ROOT/"guest/benchmark.c", "-o", program], check=True)
data = program.read_bytes()
iso = pycdlib.PyCdlib()
iso.new(vol_ident="REDBENCH")
iso.add_fp(io.BytesIO(data), len(data), iso_path="/SYSTEM.WAS;1")
iso.write(str(ROOT.parent/"src/industrialOc/resources/assets/industrialoc/wasm/benchmark.iso"))
iso.close()
