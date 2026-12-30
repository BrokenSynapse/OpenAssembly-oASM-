"""Rebuild only the private Ironwail worker from the matching OAsm port and WASI SDK."""
from pathlib import Path
import os, shutil, subprocess, sys, tempfile

guest = Path(__file__).resolve().parent
source = Path(sys.argv[1]).resolve()
sdk = Path(sys.argv[2]).resolve()
with tempfile.TemporaryDirectory() as temp:
    root = Path(temp)
    for folder in ("ironwail-0.8.2/Quake", "guest", "wasi"):
        dest = root / folder
        dest.mkdir(parents=True)
        for item in (source / folder).iterdir():
            if item.name == "ironwail.pak" or item.is_file() and item.suffix in {".c", ".h", ".py", ".inc", ".q1"}:
                shutil.copyfile(item, dest / item.name)
    shutil.copyfile(guest / "game_floppy.h", root / "guest/game_floppy.h")
    q = root / "ironwail-0.8.2/Quake"
    # common.c is sliced by line number by the port build. Append to its
    # generated translation unit so we can reuse Ironwail's private pop[].
    make = q / "make.py"
    build = make.read_text()
    marker = "P('collision.c').write_text"
    assert build.count(marker) == 1
    make.write_text(build.replace(marker, "with open('base.c','a') as f: f.write(" + repr(r'''
// The virtual filesystem exposes compressed members through COM_LoadHunkFile.
// Apply the same length and big-endian word checks as COM_CheckRegistered.
void OAsm_CheckRegistered (void)
{
    const byte *image = COM_LoadHunkFile("gfx/pop.lmp", NULL);
    if (!image || com_filesize != sizeof(pop))
        Sys_Error("Missing or incomplete gfx/pop.lmp in id1/pak1.pak");
    for (size_t i = 0; i < sizeof(pop)/sizeof(pop[0]); ++i)
        if (pop[i] != ((unsigned)image[2*i] << 8 | image[2*i+1]))
            Sys_Error("Corrupt gfx/pop.lmp in id1/pak1.pak");
    Cvar_RegisterVariable(&registered);
    Cvar_SetROM("registered", "1");
    if (Cvar_VariableValue("registered") != 1)
        Sys_Error("Cannot initialize registered game data");
}
''') + ")\n" + marker))
    play = q / "play.h"
    code = play.read_text()
    marker = " PR_Init();SV_Init();"
    assert code.count(marker) == 1
    play.write_text(code.replace(marker, " extern void OAsm_CheckRegistered(void);\n OAsm_CheckRegistered();\n" + marker))
    subprocess.run([sys.executable, "make.py", "--apc", "--private"], cwd=q, check=True,
                   env={**os.environ, "WASI_CC": str(sdk)})
    shutil.copyfile(q / "private.wasm", guest / "quake.wasm")
