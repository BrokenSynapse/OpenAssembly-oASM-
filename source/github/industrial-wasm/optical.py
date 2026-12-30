"""Build installation media from the local reference Lua build and the user's OC JAR."""
import argparse
import hashlib
import io
from pathlib import Path
import tempfile
import zipfile

import pycdlib


def build(oc_jar, reactor, output):
    files = {"LUA.WASM": reactor.read_bytes()}
    prefix = "assets/opencomputers/loot/openos/"
    with zipfile.ZipFile(oc_jar) as source:
        for name in source.namelist():
            if name.startswith(prefix) and not name.endswith("/"):
                files["openos/" + name[len(prefix):]] = source.read(name)
        files["OC-LICENSE"] = source.read("LICENSE")
    if "openos/init.lua" not in files:
        raise ValueError("OpenOS boot files missing")
    files["CHECKSUMS"] = "".join(f"{hashlib.sha256(data).hexdigest()}  {path}\n"
                                 for path, data in sorted(files.items())).encode()
    iso = pycdlib.PyCdlib()
    iso.new(interchange_level=3, rock_ridge="1.09", vol_ident="OPENASSEMBLY_LUA")
    dirs = {"": ""}
    streams = []
    with tempfile.TemporaryDirectory(dir=output.parent) as scratch:
        image = Path(scratch) / "disc.iso"
        for index, (name, data) in enumerate(sorted(files.items())):
            parent = ""
            for child in name.split("/")[:-1]:
                folder = (parent + "/" + child).strip("/")
                if folder not in dirs:
                    dirs[folder] = dirs[parent] + "/D" + str(len(dirs))
                    iso.add_directory(iso_path=dirs[folder], rr_name=child)
                parent = folder
            stream = io.BytesIO(data)
            streams.append(stream)
            iso.add_fp(stream, len(data), iso_path=dirs[parent] + f"/F{index}.BIN;1",
                       rr_name=name.split("/")[-1])
        iso.write(str(image))
        iso.close()
        check = pycdlib.PyCdlib()
        check.open(str(image))
        for name, expected in files.items():
            actual = io.BytesIO()
            check.get_file_from_iso_fp(actual, rr_path="/" + name)
            if actual.getvalue() != expected:
                raise ValueError("Disc verification failed: " + name)
        check.close()
        image.replace(output)
    print(f"Verified {len(files)} files in {output} ({output.stat().st_size} bytes)")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    for arg in ("oc_jar", "reactor", "output"):
        parser.add_argument(arg, type=Path)
    args = parser.parse_args()
    build(args.oc_jar, args.reactor, args.output)
