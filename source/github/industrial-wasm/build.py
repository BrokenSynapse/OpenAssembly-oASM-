"""Tool locations shared by the Cerberus and native worker build scripts."""
from pathlib import Path
ROOT = Path(__file__).resolve().parent
BUILD = ROOT.parent / "build"
SDK = BUILD / "wasi-sdk-34.0-x86_64-windows"
ZIG = BUILD / "wasm-toolchain" / "ziglang" / "zig.exe"
M3 = BUILD / "wasm3"
OUT = BUILD / "industrial-wasm"
PIN = "28ecb9af6d2040e474a70f7cb7f43666740141fb"
