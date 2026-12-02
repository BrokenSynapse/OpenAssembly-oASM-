"""Build the OpenAssembly execution worker and the reference Lua guest on Windows."""
from pathlib import Path
import hashlib
import os
import subprocess

ROOT = Path(__file__).resolve().parent
BUILD = ROOT.parent / "build"
SDK = BUILD / "wasi-sdk-34.0-x86_64-windows"
ZIG = BUILD / "wasm-toolchain" / "ziglang" / "zig.exe"
M3 = BUILD / "wasm3"
LUA = BUILD / "lua-5.5.1" / "src"
OUT = BUILD / "industrial-wasm"
PIN = "28ecb9af6d2040e474a70f7cb7f43666740141fb"


def build():
    OUT.mkdir(exist_ok=True)
    if subprocess.check_output(["git", "-C", M3, "rev-parse", "HEAD"], text=True).strip() != PIN:
        raise ValueError("Unexpected wasm3 revision")
    archive = BUILD / "lua-5.5.1.tar.gz"
    if hashlib.sha256(archive.read_bytes()).hexdigest() != "1c4b4068d67061f2a2231ad2b5422e77acea1487ea9890f6320af614f4373dce":
        raise ValueError("Unexpected Lua source archive")
    compiler = SDK / "bin" / "clang.exe"
    flags = [compiler, "-O2", "-mllvm", "-wasm-enable-sjlj", "-mllvm", "-wasm-use-legacy-eh=false",
             "-mexception-handling", "-DL_tmpnam=32", "-D_WASI_EMULATED_SIGNAL",
             "-D_WASI_EMULATED_PROCESS_CLOCKS", "-I", LUA, ROOT / "guest/wasi_platform.c"]
    libs = ["-lwasi-emulated-signal", "-lwasi-emulated-process-clocks", "-lsetjmp"]
    reference = sorted(p for p in LUA.glob("*.c") if p.name not in ("lua.c", "luac.c"))
    subprocess.run([*flags, *reference, LUA / "lua.c", *libs, "-o", OUT / "lua.wasm"], check=True)
    subprocess.run([*flags, *reference, ROOT / "guest/lua_boot.c", *libs, "-mexec-model=reactor",
                    "-Wl,--export=industrial_main", "-o", OUT / "lua-ioc.wasm"], check=True)
    subprocess.run([compiler, "-O1", "-nostdlib", "-Wl,--no-entry", "-Wl,--export=industrial_main",
                    ROOT / "tests/dual.c", "-o", OUT / "dual.wasm"], check=True)
    subprocess.run([str(ROOT / "build-native.bat")], check=True)



if __name__ == "__main__":
    build()
