"""Prepare the pinned wasm3 sources for fixed, shared case RAM and assemble the diagnostic."""
from pathlib import Path
import shutil
import subprocess
from wasmtime import wat2wasm

root = Path(__file__).resolve().parent
build = root.parent / "build"
engine = build / "wasm3"
if subprocess.check_output(["git", "-C", engine, "rev-parse", "HEAD"], text=True).strip() != "28ecb9af6d2040e474a70f7cb7f43666740141fb":
    raise RuntimeError("Unexpected wasm3 revision")
dest = build / "industrial-wasm/smp-source"
shutil.copytree(engine / "source", dest, dirs_exist_ok=True)
header = dest / "m3_exec_defs.h"
text = header.read_text()
needle = "#define m3MemData(mem)              (u8*)(((M3MemoryHeader*)(mem))+1)"
assert text.count(needle) == 1
header.write_text(text.replace(needle, """/* Only the two executing CPU threads map guest physical RAM.
   During setup/checkpointing the coordinator sees each context's empty backing. */
extern __declspec(thread) u8 *industrial_ram;
#define m3MemData(mem) (industrial_ram ? industrial_ram : (u8*)(((M3MemoryHeader*)(mem))+1))"""))
out = root.parent / "src/industrialOc/resources/assets/industrialoc/wasm"
(out / "smp.wasm").write_bytes(wat2wasm((root / "guest/smp.wat").read_text()))
(out / "system.wasm").write_bytes(wat2wasm((root / "guest/system.wat").read_text()))
(out / "recovery.wasm").write_bytes(wat2wasm((root / "guest/recovery.wat").read_text()))
subprocess.run([str(root / "build-smp.bat")], check=True)
shutil.copy2(build / "industrial-wasm/industrial-smp.exe", out)
