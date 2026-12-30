"""Exercise the standalone APC payload, with no music files or network."""
from pathlib import Path
import struct
import wasmtime as wt
root=Path(__file__).resolve().parents[1]
package=(root.parent/'github/build/industrial-wasm/player/1.1.apc').read_bytes()
header=b'APC1\nplayer\n1.1\nhome/player.wasm\n\n\n'
assert package.startswith(header)
engine=wt.Engine()
module=wt.Module(engine,package[len(header):])
store=wt.Store(engine)
pixels=bytearray(640*480)
palette=bytearray(768)
paths=[(1,'home/cat.mdk'),(1,'home/music/pigstep.mdk'),(3,'cat.mdk'),(4,'first.mdk'),(4,'second.mdk')]
states=['stopped']*len(paths)
ticks=offset=result=0
actions=[]
events=iter([0x20000000|350<<10|205,0,0x40000020,0,0x40000020,0,0x40000073,0,0x40cd0000,0,0x401c000d,0]+[0x40cd0000,0,0x40000020,0]*3+[0x40010000])
def read(r):
    return {2:1,3:result,6:ticks}.get(r,0)
def submit(dev,op,a,b):
    global result,offset,ticks,data
    result=1
    if dev==9 and op==26:
        q=bytes(memory.read(store,a,a+b))
        action=int.from_bytes(q[2:6],'little')
        assert q[0]==11
        if action:
            assert q[-1]==0
            i=paths.index((q[1],q[6:-1].decode()))
            states[i]=['','playing','paused','stopped'][action]
            actions.append((i,action))
        data=''.join(f'/{bay}/{name} {states[i]} 300 2960 {111*(i+1)}\n' for i,(bay,name) in enumerate(paths)).encode()
        result=len(data)
    elif dev==9 and op==27:
        assert b==len(data)
        memory.write(store,data,a)
        result=b
    elif dev==8 and op==17:result=next(events)
    elif dev==8 and op==20:ticks+=5
    elif dev==13 and op==4:palette[3*a:3*a+3]=b.to_bytes(3,'big')
    elif dev==13 and op==3:offset=a
    elif dev==13 and op in (7,45):
        assert offset+b<=len(pixels)
        pixels[offset:offset+b]=memory.read(store,a,a+b)
        result=b
        offset+=b
    elif dev==13 and op==5:
        assert palette[-3:]==b'MDK'
        if states[0]=='playing':
            from PIL import Image
            preview=Image.frombytes('P',(640,480),bytes(pixels))
            pal=bytearray(palette)
            for i,level in enumerate([6,9,11,7,8,5,7,10,6,4,5,2,6,7,4,2]):
                for j in range(12):
                    dest=3*(48+i*12+j)
                    color=240+j if j<level else 47
                    pal[dest:dest+3]=palette[color*3:color*3+3]
            preview.putpalette(pal)
            preview.save(root/'work/player.png')
    elif dev!=13 or op not in (1,6):raise AssertionError((dev,op))
    return 1
instance=wt.Instance(store,module,[wt.Func(store,i.type,{'submit':submit,'read':read}[i.name]) for i in module.imports])
memory=instance.exports(store)['memory']
assert instance.exports(store)['industrial_main'](store)==0
assert actions==[(0,1),(0,2),(0,1),(0,3),(1,1),(1,3),(2,1),(2,3),(3,1),(3,3),(4,1)],actions
assert int.from_bytes(palette[762:765],'big')==555
print("Standalone APC player, pointer, keyboard, nested HDD, duplicate names, floppy, two tracks on one CD-RW, pause/resume, switch, stop and exit passed")
