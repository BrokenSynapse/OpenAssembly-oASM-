"""Build the private DOOM worker with the Forge removable-media menu."""
from pathlib import Path
import os, shutil, subprocess, sys, tempfile

guest = Path(__file__).resolve().parent
source = Path(sys.argv[1]).resolve()
sdk = Path(sys.argv[2]).resolve()
with tempfile.TemporaryDirectory() as temp:
    root = Path(temp)
    for folder in ("doom", "guest", "wasi"):
        dest = root / folder
        dest.mkdir()
        for item in (source / folder).iterdir():
            if item.is_file() and item.suffix in {".c", ".h", ".inc"}:
                shutil.copyfile(item, dest / item.name)
    shutil.copyfile(source / "build-doom.py", root / "build-doom.py")
    shutil.copyfile(guest / "game_floppy.h", root / "guest/game_floppy.h")
    # Exit with a typed continuation only after the E4 finale and its end card.
    # Passing a flag separately keeps unmodified Ultimate DOOM saves compatible.
    port = root / 'doom/oasm.c'
    text = port.read_text(encoding='utf8')
    for old, new in [
        ('oasm_modded=setup[5];', 'oasm_modded=setup[5]&1;oasm_next=setup[5]&2;'),
        ('int OASM_Due(void){', '''static unsigned oasm_next, oasm_result;
int OASM_Due(void){
    extern int finalestage, finalecount;
    if (oasm_next && !oasm_modded && !oasm_mission && !demoplayback &&
        gamestate == GS_FINALE && gameepisode == 4 && gamemap == 8 &&
        finalestage == 1 && finalecount >= 175 && !menuactive && !paused) {
        oasm_result = 0x4f410100u | (unsigned)gameskill;
        oasm_quit = 1;
        return 0;
    }'''),
        ('#ifdef OASM_APC\n    return 0;\n#else\n    return 82;', '#ifdef OASM_APC\n    return oasm_result;\n#else\n    return 82;')
    ]:
        assert text.count(old) == 1, old
        text = text.replace(old, new)
    target = guest / 'doom.wasm'
    if '--test-finale' in sys.argv:
        # Test-only fixture. Start the final map, then exercise Doom's real exit
        # action, text scroll, end card and guest exit through the Windows runner.
        target = guest.parents[2] / 'work/finale/assets/industrialoc/private/doom.wasm'
        target.parent.mkdir(parents=True, exist_ok=True)
        main = root / 'doom/d_main.c'
        source_text = main.read_text(encoding='utf8')
        assert source_text.count('D_StartTitle ();') == 1
        main.write_text(source_text.replace('D_StartTitle ();', 'G_InitNew (sk_hard,4,8);'), encoding='utf8')
        text = text.replace('extern int finalestage, finalecount;', '''extern int finalestage, finalecount;
    if (gamestate == GS_LEVEL && gametic >= 5) {
        extern void G_ExitLevel(void);
        G_ExitLevel();
    }''')
    port.write_text(text, encoding='utf8')
    subprocess.run([sys.executable, "build-doom.py", "--engine", "out"], cwd=root,
                   env={**os.environ, "WASI_CC": str(sdk)}, check=True)
    shutil.copyfile(root / "out/doom-apc.wasm", target)
