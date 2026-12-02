"""Build Selene directly from its Lua kernel and the oASM hardware ABI."""
import subprocess
import sys

from build import ROOT, OUT, SDK, LUA

generated = OUT / "selene"
generated.mkdir(parents=True, exist_ok=True)
profile = b"local components, types, component = {}, {}, {}\n" + (
    ROOT / "guest/component_bus.lua").read_bytes() + b"\n" + (
    ROOT / "guest/selene.lua").read_bytes().replace(
        b"-- INSERT_FETCH_ART",
        b"local hd_art = [=[\n" + (ROOT / "art/fastfetch/selene-hd.txt").read_bytes().replace(b"\r\n", b"\n") + b"]=]"
    )
(generated / "openos_image.h").write_text(
    "static const unsigned char image[]={0};\n"
    "static const struct {const char *path; unsigned start,size;} files[]={{0,0,0}};\n"
    "static const unsigned char profile[]={" + ",".join(map(str, profile)) + "};\n")
module = OUT / "selene.wasm"
subprocess.run([
    SDK / "bin/clang.exe", "-Os", "-mllvm", "-wasm-enable-sjlj", "-mllvm",
    "-wasm-use-legacy-eh=false", "-mexception-handling", "-DL_tmpnam=32",
    "-D_WASI_EMULATED_SIGNAL", "-D_WASI_EMULATED_PROCESS_CLOCKS", "-I", LUA, "-I", generated,
    ROOT / "guest/wasi_platform.c", ROOT / "guest/openos.c",
    *sorted(p for p in LUA.glob("*.c") if p.name not in ("lua.c", "luac.c")),
    "-lwasi-emulated-signal", "-lwasi-emulated-process-clocks", "-lsetjmp",
    "-mexec-model=reactor", "-Wl,--strip-all,--export=industrial_main", "-o", module,
], check=True)
assets = ROOT.parent / "src/industrialOc/resources/assets/industrialoc/wasm"
subprocess.run([sys.executable, ROOT / "build-install-cd.py", "--image",
                "Selene 1.0.0=" + str(module), "--output", assets / "selene.iso",
                "--data-partition", "--blank-only"], check=True)
