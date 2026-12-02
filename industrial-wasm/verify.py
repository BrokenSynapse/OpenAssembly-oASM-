from mnemosyne import BIN, Machine
import tempfile
from pathlib import Path

with tempfile.TemporaryDirectory() as directory:
    checkpoint = Path(directory) / "machine.mnemosyne"
    m = Machine(BIN / "dual.wasm")
    try:
        m.step()
        m.save(checkpoint)
    finally:
        m.close()
    m = Machine(BIN / "dual.wasm", checkpoint=checkpoint)
    try:
        for _ in range(8):
            if not m.processes:
                break
            m.step()
        assert [c["result"] for c in m.state["cores"]] == [41, 43], m.state
        assert m.state["ram"] == {"0": 2} and m.state["disk"] == {"0": 40, "1": 42}
        print("Two-core restore, atomic fetch-add, drive write/read passed")
    finally:
        m.close()

script = b'assert(not pcall(error,"test")); return coroutine.wrap(function() return 42 end)()'
m = Machine(BIN / "lua-ioc.wasm", cores=1, boot=script)
try:
    for _ in range(200):
        if not m.processes:
            break
        m.step()
    assert m.state["cores"][0]["result"] == 42, m.state
    print("Native Lua protected error and coroutine passed")
finally:
    m.close()

from borglink import DisplayLink

for fast in (False, True):
    link = DisplayLink(320, 100, borglink=fast, source_tier=4, display_tier=4)
    for row in range(100):
        link.write(0, row, bytes([1])*320)
    link.write(100, 0, b"abc")
    assert link.refresh() == (32000 if fast else 2048)
    while link.refresh():
        pass
    assert link.display == link.source
    link.write(100, 0, b"abc")
    assert link.refresh() == 0
    link.write(100, 0, b"xyz")
    assert link.refresh() == 3
print("BorgLink and ordinary link bandwidth, backpressure and partial update passed")
