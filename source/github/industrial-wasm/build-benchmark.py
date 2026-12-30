"""Build the BIOS-bootable RedBench M-Disc."""
import io
import subprocess
import pycdlib
from build import ROOT, OUT, SDK, ZIG
import os

program = OUT / "benchmark.wasm"
subprocess.run([SDK/"bin/clang.exe", "-O2", "-mbulk-memory", "-nostdlib", "-Wl,--no-entry,--strip-all,--export=industrial_main",
                ROOT/"guest/benchmark.c", "-o", program], check=True)
kernel = ROOT.parent/"src/industrialOc/resources/assets/industrialoc/wasm/redbench-kernel.wasm"
subprocess.run([SDK/"bin/clang.exe", "-O3", "-nostdlib", "-Wl,--no-entry,--strip-all,--export=industrial_main",
                ROOT/"guest/redbench_kernel.c", "-o", kernel], check=True)
subprocess.run([SDK/"bin/clang.exe", "-O3", "-DGPU_TRACE", "-nostdlib", "-Wl,--no-entry,--strip-all,--export=industrial_main",
                ROOT/"guest/redbench_kernel.c", "-o", kernel.with_name("redbench-shader.wasm")], check=True)
# Compile only the fixed scene. All guest programs still run in the WASM VM.
zig = os.environ.get("REDBENCH_ZIG", ZIG)
subprocess.run([zig, "cc", "-O3", "-ffp-contract=off", "-fno-math-errno", "-DNATIVE_TRACE", "-s",
                ROOT/"guest/redbench_kernel.c", "-o", kernel.with_name("redbench-shader.exe")], check=True)
data = program.read_bytes()
iso = pycdlib.PyCdlib()
iso.new(vol_ident="REDBENCH")
iso.add_fp(io.BytesIO(data), len(data), iso_path="/SYSTEM.WAS;1")
iso.write(str(ROOT.parent/"src/industrialOc/resources/assets/industrialoc/wasm/benchmark.iso"))
iso.close()
