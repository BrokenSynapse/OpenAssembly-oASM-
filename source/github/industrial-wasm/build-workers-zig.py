"""Windows x64 fallback for the pinned native worker builds."""
import os,sys,subprocess,shutil
from build import M3,ROOT,OUT,PIN
if subprocess.check_output(['git','-C',M3,'rev-parse','HEAD'],text=True).strip()!=PIN:
    raise RuntimeError("Unexpected wasm3 revision")
native=ROOT/'native'
for smp in ([False] if '--worker-only' in sys.argv[2:] else [False,True]):
    src=M3/'source'
    name='smp' if smp else 'worker'
    if smp:
        src=shutil.copytree(src,OUT/'smp-source',dirs_exist_ok=True)
        header=src/'m3_exec_defs.h'
        old='#define m3MemData(mem)              (u8*)(((M3MemoryHeader*)(mem))+1)'
        text=header.read_text()
        assert text.count(old)==1
        header.write_text(text.replace(old,'extern _Thread_local u8 *industrial_ram;\n#define m3MemData(mem) (industrial_ram ? industrial_ram : (u8*)(((M3MemoryHeader*)(mem))+1))'))
    else:
        src=shutil.copytree(src,OUT/'worker-source',dirs_exist_ok=True)
        # The single guest's memory controller charges bytes moved in addition
        # to the VM's flat bulk opcode cost. Do not alter the pinned checkout.
        header=src/'m3_exec.h'
        text=header.read_text()
        for op,traffic in [('MemCopy',2),('MemFill',1)]:
            start=text.index('d_m3Op('+op+')')
            pos=text.index('nextOp();',start)
            text=text[:pos]+f"""extern u64 ioc_gas_per_kib;
            m3MemRuntime(_mem)->gasRemaining -= (i64)((size*{traffic}*ioc_gas_per_kib)>>10);
            """+text[pos:]
        header.write_text(text)
        # Redirect only the linear memory allocation in this copy of wasm3.
        env=src/'m3_env.c'
        text=env.read_text()
        alloc='m3_Realloc("Wasm Linear Memory", memory->mallocated, numBytes, numPreviousBytes)'
        release='m3_Free(io_memory->mallocated);'
        marker='M3Result ResizeMemory ('
        assert text.count(alloc)==text.count(release)==text.count(marker)==1
        text=text.replace(marker, 'extern void *ioc_resize_linear(void *, size_t, size_t);\n'
                                  'extern void ioc_release_linear(void *);\n'+marker)
        env.write_text(text.replace(alloc,'ioc_resize_linear(memory->mallocated, numBytes, numPreviousBytes)')
                       .replace(release,'ioc_release_linear(io_memory->mallocated); io_memory->mallocated=NULL;'))
    # Locals (get/set/tee) are register or stack operations. Keep the full
    # access cost for globals, tables and actual linear memory instructions.
    compiler=src/'m3_compile.c'
    text=compiler.read_text()
    marker='if (i_opcode >= 0x20 and i_opcode <= 0x3e) {'
    assert text.count(marker)==1
    compiler.write_text(text.replace(marker, 'if (i_opcode >= 0x20 and i_opcode <= 0x22) return c_gasArith;\n    '+marker))
    snapshot=OUT/('snapshot-'+name+'.c')
    subprocess.run([sys.executable,native/'prepare-snapshot.py',src/'m3_snapshot.c',snapshot],check=True)
    files=[p for p in src.glob('m3_*.c') if p.stem!='m3_snapshot' and not p.stem.startswith('m3_api_')]
    flags=[] if smp else ['-DIOC_PAGE_WATCH','-Dd_m3ContinuationMaxFrames=2048','-Wl,--stack,16777216']
    subprocess.run([sys.argv[1],'cc','-O3','-std=gnu11','-fms-extensions','-I',src,*flags,native/(name+'.c'),snapshot,*files,'-o',OUT/('industrial-'+name+'.exe')],check=True)

