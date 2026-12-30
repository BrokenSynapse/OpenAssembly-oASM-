"""Build the optional MBF21 campaign worker for Forge. No game files required."""
import hashlib, re, sys, subprocess, os
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor

here=Path(__file__).resolve().parent
forge=here.parents[2]
sdk=forge.parent/"github/build/wasi-sdk-34.0-x86_64-windows/bin/clang.exe"
base=forge.parent/"github/industrial-wasm"
root=Path(sys.argv[1]).resolve() if len(sys.argv)>1 and sys.argv[1]!='--test' else forge/"work/prboom"
out=forge/"work/mbf"
out.mkdir(exist_ok=True)
os.chdir(root)
rules=Path('Makefile.common').read_text().split('# Hardware renderers')[0].split('SOURCES_C := $(ARCHIVE_SOURCES_C)')[1]
src=[]
for prefix, filename in re.findall(r'\$\((\w+)\)/([\w./]+\.c)',rules):
    if filename in ('vfs/vfs_hybrid.c','vfs/vfs_implementation.c','memmap/memmap.c','file/retro_dirent.c','streams/file_stream.c','file/file_path_io.c','compat/fopen_utf8.c','time/rtime.c'):continue
    src.append(Path(dict(LIBRETRO_DIR='libretro',CORE_DIR='src',LIBRETRO_COMM_DIR='libretro/libretro-common')[prefix])/filename)
src.extend([here/'campaigns.c',base/'wasi/ioc_wasi.c'])
opts=[str(sdk),'-O2','-std=gnu11','-fno-strict-aliasing','-fwrapv','-ffunction-sections','-fdata-sections','-fno-common','-Wno-everything','-mbulk-memory',
      '-I.','-Ilibretro','-Isrc','-Ilibretro/libretro-common/include','-I'+str(base/'guest'),'-DSTATIC_LINKING','-DMEMORY_LOW','-DINLINE=inline','-DNDEBUG','-DHAVE_RPNG','-DHAVE_RJPEG','-DHAVE_RWAV','-DHAVE_RVORBIS','-DHAVE_RMP3','-DHAVE_RMODTRACKER','-DCERBERUS','-D_GNU_SOURCE','-D_WASI_EMULATED_MMAN','-D_WASI_EMULATED_SIGNAL','-D_WASI_EMULATED_PROCESS_CLOCKS']
def compile(file):
    # Keep the source tree pristine. Route sound events through OAsm's
    # spatial effects device. No MIDI player or desktop mixer in this worker.
    if file.as_posix() in ('src/s_sound.c','libretro/libretro.c','src/r_patch.c','src/m_misc.c','src/g_game.c','src/m_cheat.c','src/st_stuff.c'):
        text=file.read_text(encoding="utf8")
        if file.stem=='s_sound':
            before='if (nosfxparm)\\n    return;\\n\\n  is_pickup'.replace('\\n','\n')
            after="""if (nosfxparm) {
    extern void oa_effect(const char *,float,float,float,float);
    mobj_t *listener = gamestate==GS_LEVEL ? players[displayplayer].mo : NULL;
    float x=0,y=0,yaw=0;
    sfx_id &= ~PICKUP_SOUND;
    if (sfx_id<1 || sfx_id>=num_sfx) return;
    sfx = &S_sfx[sfx_id];
    if (listener && origin && (void *)listener != (void *)origin) {
      x=((double)origin->x-listener->x)/FRACUNIT;
      y=((double)origin->y-listener->y)/FRACUNIT;
      yaw=listener->angle*(6.283185307179586/4294967296.);
    }
    oa_effect((sfx->link?sfx->link:sfx)->name,x,y,yaw,volume*volscale/1905.f);
    return;
  }

  is_pickup"""
        elif file.stem=='m_cheat':
            # WASM checks exact call signatures. A zero argument handler
            # cannot be called through PrBoom's generic int callback.
            before='cheat[i].func.argi(cheat[i].arg);'
            after="""if (cheat[i].func.argi == cheat_pw || cheat[i].func.argi == cheat_tntkeyxx)
              cheat[i].func.argi(cheat[i].arg);
            else
              ((void (*)(void))cheat[i].func.arg0)();"""
        elif file.stem=='st_stuff':
            # Libretro also synthesizes additional events for WASD. Only
            # the original, ordered key presses should reach the recognizer.
            before="""  else  // if a user keypress...
    if (ev->type == ev_keydown)       // Try cheat responder in m_cheat.c
      return M_FindCheats(ev->data1); // killough 4/17/98, 5/2/98"""
            after=""
            text+="""
void oa_typed_key(int key)
{
  extern dbool chat_on;
  if (gametic >= 3 && gamestate == GS_LEVEL && !menuactive && !chat_on &&
      !demoplayback && players[consoleplayer].mo)
    M_FindCheats(key);
}
int oa_cheat_flags(void) { return players[consoleplayer].cheats; }
"""
        elif file.stem=='m_misc':
            before="  rfwrite(source, 1, length, fp);\n  filestream_close(fp);\n\n  return length;"
            after="""  int ok = filestream_write(fp, source, length) == length;
  return !filestream_close(fp) && ok;"""
        elif file.stem=='g_game':
            # A valid map can contain empty REJECT and geometry lumps.
            before="         int size = W_LumpLength(i);\n         const uint8_t *p = W_CacheLumpNum(i);"
            after=before.replace("         const", "         if (!size) continue;\n         const")
        elif file.stem=='r_patch':
            # Purging a composite must invalidate its owner as well.
            before='Z_Malloc(dataSize, PU_STATIC, NULL)'
            after='Z_Malloc(dataSize, PU_STATIC, (void **)&composite_patch->data)'
        else:
            before='   myargc = argc;'
            after='   argv[argc++] = strdup("-nosound");\n'+before
        assert text.count(before)==(2 if file.stem=='r_patch' else 1)
        patched=out/file.name
        text=text.replace(before,after)
        if not patched.exists() or patched.read_text(encoding='utf8')!=text:patched.write_text(text,encoding='utf8')
        file=patched
    debug='--test' in sys.argv and file.name=='campaigns.c'
    obj=out/(('test' if debug else file.parent.name)+'_'+file.stem+'.o')
    if not obj.exists() or file.stat().st_mtime>obj.stat().st_mtime:
        p=subprocess.run([*opts, *(['-DCAMPAIGN_TEST'] if debug else []),'-c',file,'-o',obj],stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
        if p.returncode:
            print(p.stdout.decode(errors='replace'),flush=True)
            return None
    return obj
assert len(src)==len(set((p.parent.name,p.stem) for p in src))
with ThreadPoolExecutor(max_workers=8) as pool:
    objs=list(pool.map(compile,src))
if None in objs:sys.exit(1)
subprocess.run([sdk,'-mbulk-memory','-mexec-model=reactor','-Wl,--export=industrial_main,-z,stack-size=524288,--error-limit=100',*([] if '--test' in sys.argv else ['-Wl,--strip-all']),*objs,*['-Wl,--wrap=__imported_wasi_snapshot_preview1_'+n for n in ('clock_time_get','fd_close','fd_seek','fd_write')],'-o', (out if '--test' in sys.argv else here)/'campaigns.wasm'],check=True)
