"""Tick coordinator and Mnemosyne checkpoint store for the standalone native worker."""
import hashlib
import json
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile

BIN = Path(__file__).resolve().parents[1] / "build/industrial-wasm"


class Machine:
    def __init__(self, module, cores=2, boot=b"", checkpoint=None):
        self.temp = tempfile.TemporaryDirectory()
        self.processes = {}
        self.directory = Path(self.temp.name)
        self.module = Path(module)
        self.boot = boot
        self.identity = [hashlib.sha256(x).hexdigest() for x in (self.module.read_bytes(), boot)]
        self.state = dict(version=1, identity=self.identity, tick=0, ram={}, disk={},
                          cores=[dict(ready=0, reply=0, result=None) for _ in range(cores)])
        try:
            if checkpoint:
                with zipfile.ZipFile(checkpoint) as archive:
                    state = json.loads(archive.read("machine.json"))
                    if state["version"] != 1 or state["identity"] != self.identity:
                        raise ValueError("Checkpoint format or boot software mismatch")
                    self.state = state
                    for index, core in enumerate(state["cores"]):
                        if core["result"] is None:
                            self.path(index).write_bytes(archive.read(f"{index}.vm"))
            for index, core in enumerate(self.state["cores"]):
                if core["result"] is None:
                    args = [BIN / "industrial-worker.exe", module, str(index), self.path(index)]
                    if checkpoint:
                        args.append(self.path(index))
                    self.processes[index] = subprocess.Popen(args, stdin=subprocess.PIPE,
                                                             stdout=subprocess.PIPE, text=True)
        except BaseException:
            self.close()
            raise

    def path(self, index):
        return self.directory / f"{index}.vm"

    @staticmethod
    def send(proc, line):
        proc.stdin.write(line + "\n")
        proc.stdin.flush()

    def access(self, device, op, address, value):
        if device == 3 and op == 0:
            return len(self.boot)
        if device == 3 and op == 1 and address < len(self.boot):
            return int.from_bytes(self.boot[address:address+4], "little")
        if device not in (1, 2) or op not in (0, 1) or address >= 65536:
            raise ValueError("Invalid hardware request")
        bank = self.state["ram" if device == 1 else "disk"]
        key = str(address)
        previous = bank.get(key, 0)
        if op == 1:
            bank[key] = (previous + value) & 0xffffffff if device == 1 else value
        return previous

    def step(self):
        self.state["tick"] += 1
        for i, proc in self.processes.items():
            c = self.state["cores"][i]
            self.send(proc, f'STEP {self.state["tick"] & 0xffffffff} {c["ready"]} {c["reply"]}')
        for i, proc in list(self.processes.items()):
            response = proc.stdout.readline().split()
            core = self.state["cores"][i]
            if response[:1] == ["DONE"]:
                core["result"] = int(response[1])
                proc.stdin.close()
                proc.stdout.close()
                if proc.wait() != 0:
                    raise RuntimeError("Worker exited abnormally")
                del self.processes[i]
            elif response[:1] == ["PAUSED"] and len(response) == 6:
                pending, *request = map(int, response[1:])
                if pending:
                    core.update(ready=1, reply=self.access(*request))
            else:
                raise RuntimeError(f"Core {i} stopped at tick {self.state['tick']}: {response}")

    def save(self, destination):
        destination = Path(destination)
        with tempfile.NamedTemporaryFile(dir=destination.parent, delete=False) as f:
            staging = Path(f.name)
        try:
            with zipfile.ZipFile(staging, "w") as image:
                for index, proc in self.processes.items():
                    self.send(proc, "SAVE")
                    if proc.stdout.readline().strip() != "SAVED":
                        raise RuntimeError("Checkpoint failed")
                    image.write(self.path(index), f"{index}.vm")
                image.writestr("machine.json", json.dumps(self.state))
            with staging.open("r+b") as f:
                os.fsync(f.fileno())
            os.replace(staging, destination)
        finally:
            staging.unlink(missing_ok=True)

    def close(self):
        for proc in self.processes.values():
            proc.kill()
            proc.wait()
            proc.stdin.close()
            proc.stdout.close()
        self.temp.cleanup()
