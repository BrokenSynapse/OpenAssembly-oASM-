"""Generate the pinned serializer with RAM externalization enabled only for oASM page frames."""
from pathlib import Path
import sys

source, destination = map(Path, sys.argv[1:])
code = source.read_text()
needle = "if (hasData) {\n_           (PutMemoryChunks"
if code.count(needle) != 1:
    raise ValueError("Unexpected wasm3 memory serializer")
destination.write_text("extern int ioc_split_snapshot;\n" +
                       code.replace(needle, "if (hasData && !ioc_split_snapshot) {\n_           (PutMemoryChunks"))
