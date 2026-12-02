from pathlib import Path
from wasmtime import wat2wasm
s=Path('industrial-wasm/guest/smp.wat').read_text()
# Every page changes each epoch, forcing the native writer to block on a partially read frame.
s=s.replace('(loop $dispatch','(local $i i32)\n    (loop $dispatch\n      i32.const 512 local.set $i\n      (loop $dirty local.get $i local.get $n i32.store local.get $i i32.const 4096 i32.add local.tee $i i32.const 65536 i32.lt_u br_if $dirty)')
Path('build/fault-smp.wasm').write_bytes(wat2wasm(s))
