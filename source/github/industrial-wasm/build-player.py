"""Separate local APC payload. Not included in either Cerberus or K9."""
from build import ROOT, OUT, SDK
import subprocess

out = OUT / "player"
out.mkdir(parents=True,exist_ok=True)
exe = out/"player.wasm"
subprocess.run([SDK/"bin/clang.exe","-Os","-mexec-model=reactor",
                "-Wl,--export=industrial_main,--strip-all", ROOT/"guest/player.c",
                "-o",exe],check=True)
package = out/"1.1.apc"
package.write_bytes(b"APC1\nplayer\n1.1\nhome/player.wasm\n\n\n" + exe.read_bytes())
print(package,package.stat().st_size)
