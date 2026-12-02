"""Bridge the peripheral registers of a Wasmtime test guest to the Forge test world."""
import subprocess
from contextlib import contextmanager


@contextmanager
def speaker_bus(linker, module):
    child = subprocess.Popen(["java", "dev.industrialoc.ComputerCraftSpeakerTest", "--packet-server"],
                             stdin=subprocess.PIPE, stdout=subprocess.PIPE)
    try:
        while True:
            line = child.stdout.readline()
            if not line:
                raise RuntimeError("Forge speaker fixture failed to initialize")
            if b"IOC_PACKET_READY" in line:
                break
        request = bytearray()
        reply = b""
        result = 0

        def submit(device, command, index, word):
            nonlocal reply, result
            assert device == 12
            result = 1
            if command == 0:
                request[:] = bytes(index)
            elif command == 1:
                request[index:index+4] = (word & 0xffffffff).to_bytes(4, "little")[:len(request)-index]
            elif command == 2:
                child.stdin.write(len(request).to_bytes(2, "big") + request)
                child.stdin.flush()
                size = int.from_bytes(child.stdout.read(2), "big")
                reply = child.stdout.read(size)
                assert len(reply) == size and size > 0
            elif command == 3:
                result = len(reply)
            elif command == 4:
                result = int.from_bytes(reply[index:index+4], "little")
            else:
                raise ValueError(command)
            return 1

        for imp in module.imports:
            if imp.module == "industrial_v1":
                linker.define_func(imp.module, imp.name, imp.type,
                                   submit if imp.name == "submit" else lambda reg: 1 if reg == 2 else result)
        yield
        child.stdin.close()
        assert child.wait(timeout=20) == 0
    finally:
        child.kill()
        child.wait()
