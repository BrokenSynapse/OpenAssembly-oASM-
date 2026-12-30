"""Exercise OAsm campaign worker using the player's own local WADs. No game data written."""
import sys,struct,os,tarfile,zipfile,io
from pathlib import Path
from collections import deque
import wasmtime as wt
root=Path(__file__).resolve().parents[1]
engine=wt.Engine()
build=root/'src/oa/guest/campaigns.wasm'
if '--test' in sys.argv:build=root/'work/mbf/campaigns.wasm'
mod=wt.Module.from_file(engine,str(build))
def run(i,wad,addon,keys,stop,verbose=False,warp=0):
    store=wt.Store(engine)
    handoff='--chain' in sys.argv
    result=None
    progress={}
    look={}
    cheats={}
    motion={126:120,264:120,278:-120,398:120} if '--look' in sys.argv else {}
    args=struct.pack('<III',i | (0x10400 if handoff else 0),len(wad),len(addon))
    q=deque()
    seen=[];req=deque(warp or []);last_warp=-1
    disk=bytearray(2048)
    info=tarfile.TarInfo('home/.apc-doom-1.0.dat')
    info.size=len(wad)+len(addon)
    disk+=info.tobuf(format=tarfile.USTAR_FORMAT)
    disk+=wad;disk+=addon;disk+=bytes((-len(disk)%512)+1024)
    disk[510:512]=b'\x55\xaa'
    struct.pack_into('<B3xII',disk,466,219,4,(len(disk)-2048)//512)
    time=reply=frames=mode=off=0
    screen=bytearray(320*240*2)
    status=[]
    unknown=set()
    class Done(Exception):pass
    def read(reg):
        return {2:1,3:reply,8:24<<20}.get(reg,0)
    def submit(dev,cmd,a,b):
        nonlocal time,reply,frames,mode,off,last_warp
        reply=0
        if dev==14:
            if cmd==4:mem.write(store,args,a)
            reply=len(args)
        elif dev==9:
            if cmd==0:reply=96<<20
            elif cmd==18:reply=len(disk)
            elif cmd in [15,21]:
                data=disk[a:a+(1024 if cmd==15 else 16384)]
                mem.write(store,data,b)
                reply=len(data)
            elif cmd==2:disk.extend(bytes(max(0,a+4-len(disk))))
            elif cmd==19:disk[a:a+1024]=mem.read(store,b,b+1024);reply=1024
            elif cmd==25:
                plan=mem.read(store,b,b+a)
                out=bytearray()
                for src,n in struct.iter_unpack('<iI',plan[1032:]):
                    out.extend(plan[:n] if src==-1 else bytes(n) if src==-3 else disk[src:src+n])
                assert struct.unpack_from('<II',plan,1024)==(len(disk),len(out))
                disk[:]=out
                reply=1
            else:unknown.add((dev,cmd))
        elif dev==8:
            if cmd==5:status.append(chr(b&255))
            if cmd==17:reply=q.popleft() if q else 0
            if cmd==20:
                time+=10
                if time>stop*40+3000:raise Done()
        elif dev==13:
            reply=1
            if cmd==21:reply=time
            elif cmd==1:mode=a
            elif cmd==16:reply=mode
            elif cmd==17:reply=2
            elif cmd==3:off=a
            elif cmd in (45,7):
                screen[off:off+b]=mem.read(store,a,a+b)
                off+=b;reply=b
            elif cmd==5:
                frames+=1
                if frames in keys:
                    k=keys[frames]
                    for key in k if isinstance(k,list) else [k]:
                        if key==32:q.append(0x40ff0008) # held strafe right
                        q.extend([0x40000000|(key<<16),0x60000000|(key<<16)])
                        if key==32:q.append(0x40ff0000)
                if frames in motion:q.append(0x40fd0000 | (motion[frames]&65535))
                if verbose and frames in ([135,170,216,237,250,274,294,351,380,415] if motion else [2,20,48,75,110,142,180,stop]):
                    from PIL import Image
                    rgb=bytearray()
                    for (c,) in struct.iter_unpack('<H',screen):
                        rgb+=bytes([(c>>11)*8,(c>>5&63)*4,(c&31)*8])
                    Image.frombytes("RGB",(320,240),bytes(rgb)).save(root/'work'/f'campaign-{i}-{frames}.png')
                if frames==stop:raise Done()
        elif dev==99:
            if cmd==1:
                if '--cheats' in sys.argv and i==0 and frames==105:reply=0x102
                if handoff and i==2:
                    if frames==65:reply=0x508
                    if frames==110:reply=3
                if frames in (110,150) and '--save' in sys.argv:reply=1 if frames==110 else 2
                if req and frames>=15 and (last_warp<0 or (frames-last_warp>10 and seen and seen[-1][0]==last_warp)):
                    reply=req.popleft()
                    last_warp=frames
            elif cmd==5:cheats[frames]=a&3
            elif cmd==4 and motion:
                look[frames]=(a,b)

            elif cmd==3:progress['skill']=a
            elif cmd==2:
                progress[frames]=(a,b)
                if handoff and frames%100==0:print('chapter',frames,a,b,progress.get('skill'))
                if (not warp or (last_warp>=0 and frames-last_warp>=3 and a==warp[len(seen)])) and a>>16==0 and b>=3 and (not seen or seen[-1][0]!=last_warp):
                    seen.append((last_warp,a,b))
                    print('MAP',a>>8,a&255,'tic',b,'MiB',mem.size(store)/16,flush=True)
                if '--save' in sys.argv and frames%10==0: print('time',frames,a,b,len(disk))
                if warp and not req and seen and seen[-1][0]==last_warp:raise Done()
            elif verbose:print(bytes(mem.read(store,a,a+360)).split(b'\0')[0].decode('latin1').strip())
        else:unknown.add((dev,cmd))
        return 1
    inst=wt.Instance(store,mod,[wt.Func(store,f.type,{"read":read,"submit":submit}[f.name]) for f in mod.imports])
    exp=inst.exports(store)
    mem=exp['memory']
    exp['_initialize'](store)
    try:result=exp['industrial_main'](store)
    except Done:pass
    finally:print(i,'frames',frames,'MiB',mem.size(store)/16,'time',time,'status',''.join(status),'unknown',unknown,flush=True)
    if '--cheats' in sys.argv:
        if i==0:assert progress[135][0]==0x102
        assert [cheats[k] for k in (135,170,210,225,240)]==[0,2,3,2,0],cheats
        print("god, noclip, noclip off, god off passed")
    if motion:
        # Offset of the horizon in the actual renderer. Moving up should
        # lower it on the screen. Negative input restores the original angle.
        assert look[135]==(0,0),look[135]
        assert look[250]==(1,0),look[250]
        assert look[274][0]==1 and look[274][1]>0,look[274]
        assert look[294]==(1,0),look[294]
        assert look[415][0]==3 and look[415][1]<0,look[415]
        print('Vertical look off, up, back to center, inverted:',*[look[k][1] for k in (135,274,294,415)])
    if handoff:
        assert progress[60][0]==(5 if i==2 else 6)*256+1 and progress['skill']==3,progress[60]
        if i==2:assert result==0x4f410103,(result,progress[100])
        else:assert frames==stop
    elif warp:
        assert [a for _,a,b in seen]==warp,seen
    else:
        assert frames==stop and len(set(screen))>12
        if '--test' in sys.argv:
            assert seen and seen[0][1]==[0x101,0x101,0x501,0x601,0x101][i],seen
        if '--save' in sys.argv:
            assert progress[160][1] < progress[150][1] and progress[160][1] >= progress[110][1]
if __name__=='__main__':
    steam=Path(os.environ.get('OASM_CAMPAIGN_SOURCE','work/local-campaigns'))
    for i,k in enumerate(['dtwid','nerve','sigil','sigil2','id1']):
        if len(sys.argv)>1 and str(i) not in sys.argv:continue
        addon=(steam/(k+'.wad')).read_bytes() if i else zipfile.ZipFile(root/'work/dtwid.zip').read('DTWID.wad')
        wad=(steam/('doom2.wad' if i in (1,4) else 'doom.wad')).read_bytes()
        maps=[[e*256+m for e in [1,2,3] for m in range(1,10)],list(range(257,266)),list(range(1281,1290)),list(range(1537,1546)),list(range(257,273))][i]
        if '--chain' in sys.argv:
            assert i in (2,3) and '--test' in sys.argv
            run(i,wad,addon,{k:57 for k in range(145,1750,25)},1750 if i==2 else 120)
        elif '--cheats' in sys.argv:
            assert '--test' in sys.argv
            inputs={10:1,30:28,58:28,84:28}
            god=[23,32,32,16,32]
            clip=[23,32,46,38,23,25]
            inputs.update((140+6*j,k) for j,k in enumerate(god+clip))
            inputs.update({216:clip,231:god})
            run(i,wad,addon,inputs,245,'--preview' in sys.argv)
        elif '--look' in sys.argv:
            assert '--test' in sys.argv
            inputs={10:1,30:28,58:28,84:28}
            def menu(start, events):
                inputs.update((start+5*j,key) for j,key in enumerate(events))
            # Esc, Options, General and the two real menu toggles.
            menu(140,[1,24,28,34,28]+[208]*9+[28,28,1])
            menu(300,[1,24,28,34,28]+[208]*10+[28,28,1])
            run(i,wad,addon,inputs,420,'--preview' in sys.argv)
        elif '--maps' in sys.argv:run(i,wad,addon,{},1600,False,maps)
        else:run(i,wad,addon,{10:1,30:28,58:28,84:28},180,True)

