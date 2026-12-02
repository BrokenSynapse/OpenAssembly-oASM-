"""Exercise two simultaneous execution contexts and detect RAM/continuation rollback."""
from pathlib import Path
import subprocess
import tempfile

assets = Path(__file__).resolve().parents[2] / "src/industrialOc/resources/assets/industrialoc/wasm"
with tempfile.TemporaryDirectory() as directory:
    image = Path(directory) / "machine.smp"
    command = [assets / "industrial-smp.exe", assets / "smp.wasm", image]
    for tick in range(20, 201, 20):
        run = subprocess.run(command + ([image] if tick > 20 else []),
                             capture_output=True, text=True, check=True)
        assert run.stdout.strip() == f"SMP {tick} {tick-1} {(tick-1)*3}"
    # B must consume A's outstanding descriptor after restore. Changing just its
    # payload while preserving both stacks must prevent a successful next commit.
    intact = image.read_bytes()
    damaged = bytearray(intact)
    ram_offset = 12
    pending_slot = 64 + (tick & 1)*16
    damaged[ram_offset + pending_slot + 12] ^= 1
    image.write_bytes(damaged)
    bad = subprocess.run(command + [image], capture_output=True, text=True)
    assert bad.returncode != 0 and "unreachable" in bad.stderr.lower(), bad
    image.write_bytes(intact)
    assert subprocess.check_output(command + [image], text=True).strip() == "SMP 220 219 657"
    print("Ten epochs, separate processes, both saved CPU stacks and pending RAM descriptor verified.")
