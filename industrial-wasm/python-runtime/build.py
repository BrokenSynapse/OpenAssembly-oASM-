"""Link CPython 3.15.2 WASI build archives against the oASM peripheral transport."""
from pathlib import Path
import subprocess

root = Path(__file__).resolve().parents[2]
build = root / "build"
objects = build / "python315-link"
subprocess.run([
    build / "wasi-sdk-34.0-x86_64-windows/bin/clang.exe",
    "-O2", "-I" + str(build / "Python-3.15.2/Include"), "-I" + str(objects),
    Path(__file__).with_name("iocmodule.c"), Path(__file__).with_name("ioc_wasi.c"),
    *["-Wl,--wrap=__imported_wasi_snapshot_preview1_" + name for name in
      "fd_readdir fd_read fd_write fd_close fd_seek fd_tell fd_prestat_get fd_prestat_dir_name fd_fdstat_get fd_filestat_get path_open path_filestat_get".split()], objects / "libpython3.15.a",
    *sorted((objects / "Modules").rglob("*.a")), "-ldl",
    "-mexec-model=reactor", "-Wl,-z,stack-size=524288",
    "-Wl,--export=industrial_main", "-Wl,--strip-all",
    "-lwasi-emulated-signal", "-lwasi-emulated-getpid", "-lwasi-emulated-process-clocks",
    "-o", build / "burmese-boot.wasm"
], check=True)


