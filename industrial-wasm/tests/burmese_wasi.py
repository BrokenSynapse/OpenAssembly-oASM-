"""Run Burmese against the pinned WASI CPython distribution in a temporary guest disk."""
from pathlib import Path
import argparse
import hashlib
import shutil
import tempfile
import zipfile
import wasmtime as wt

parser = argparse.ArgumentParser()
parser.add_argument("--speaker", action="store_true")
speaker = parser.parse_args().speaker
ROOT = Path(__file__).resolve().parents[2]
ARCHIVE = ROOT / "build/python315-wasi.zip"
DIGEST = "b8a63559c56760bbdc310dedb74fd69d10bcbafae26b705bea0ad353ad256888"
if speaker:
    import subprocess
    subprocess.run(["java", "dev.industrialoc.ComputerCraftSpeakerTest", "--burmese",
                    ROOT / "build/burmese.iso"], check=True)
    raise SystemExit(0)
if hashlib.sha256(ARCHIVE.read_bytes()).hexdigest() != DIGEST:
    raise RuntimeError("Unexpected CPython WASI archive")
with tempfile.TemporaryDirectory() as tmp:
    disk = Path(tmp) / "disk"
    shutil.copytree(ROOT / "industrial-wasm/burmese", disk)
    with zipfile.ZipFile(ARCHIVE) as archive:
        archive.extractall(disk)
    (disk / "home").mkdir()
    (disk / "home/check.py").write_text(
        "from component import Bus, encode\n"
        "assert Bus(lambda p: bytes([1,1])+encode({'addr':'speaker'})).discover()=={'addr':'speaker'}\n"
        "assert Bus(lambda p: bytes([1,1])+encode(2**60+1)).invoke('addr','read')==(2**60+1,)\n"
        "print('component codec passed')\n")
    commands = Path(tmp) / "stdin"
    commands.write_bytes(b'sysinfo "two words"\npython check.py\nexit\n')
    output = Path(tmp) / "stdout"
    engine = wt.Engine()
    module = wt.Module.from_file(engine, str(disk / "python.wasm"))
    wasi = wt.WasiConfig()
    wasi.argv = ["python", "-u", "/boot/init.py"]
    wasi.env = [("PYTHONHOME", "/"), ("PYTHONDONTWRITEBYTECODE", "1")]
    wasi.preopen_dir(str(disk), "/")
    wasi.stdin_file = commands
    wasi.stdout_file = output
    wasi.inherit_stderr()
    store = wt.Store(engine)
    store.set_wasi(wasi)
    linker = wt.Linker(engine)
    linker.define_wasi()
    try:
        instance = linker.instantiate(store, module)
        try:
            instance.exports(store)["_start"](store)
        except wt.ExitTrap as error:
            if error.code:
                raise
    finally:
        store.close()
    result = output.read_text()
    print(result)
    for expected in ("3.15.2 wasi", "1267650600228229401496703205376", "['two words']", "component codec passed"):
        assert expected in result, expected

