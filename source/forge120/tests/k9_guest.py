"""Run the packaged desktop with simulated input, a VGA framebuffer and two ustar disks."""
from collections import deque
from pathlib import Path
import struct
import io
import tarfile
import sys
from zipfile import ZipFile
from wasmtime import Engine, Module, Store, Func, Instance

root = Path(__file__).resolve().parents[1]
package = (root/'src/oa/guest/k9/k9.apc').read_bytes()
header = b'APC1\nk9\n1.0\nhome/k9.wasm\n\n\n'
assert package.startswith(header)
if len(sys.argv) > 1 and not sys.argv[1].startswith('--'):
    with ZipFile(sys.argv[1]) as jar:
        assert package == jar.read('assets/industrialoc/apc/k9.apc')
        assert jar.read('assets/industrialoc/wasm/cerberus.iso') == (root/'src/oa/guest/k9/cerberus.iso').read_bytes()
engine = Engine()
store = Store(engine)
mod = Module(engine, package[len(header):])
modes = {1:(640,480,1,800,525), 2:(800,600,3,1056,628),
         3:(1440,1080,1,1880,1125), 4:(2160,1440,32,3040,1500)}
selected, rate, applied = 1,60,[]
screen = bytearray(640*480)
palette = bytearray(768)
frames = []
events = deque()
reply = offset = 0
record_actions=[]
trays={}
media_packet=b""
rects=[]
closed = False
disks = {}
drive = 1
launches = []
bytes_written=0
corrupt_after=0
mounts = b'/1/  Boot  RAID  48 MiB\n/2/  Disk  16 MiB\n/3/  Optical  empty\n'

def send(text):
    events.extend(0x40000000 | ord(c) for c in text)
    events.append(0)

def click(x,y,right=False):
    events.extend([0x20000000 | right<<24 | y<<10 | x, 0x20200000 | right<<24 | y<<10 | x, 0])

def fail(code):
    global reply
    reply=code
    return 1

def submit(device, op, a, b):
    global media_packet,reply, offset, closed, drive, selected, rate, screen, bytes_written, corrupt_after
    reply = 0
    if device == 13:
        reply = 1
        if op == 1:
            w,h=modes[selected][:2]
            assert a == (w<<16 | h) and b == 1
            screen=bytearray(w*h)
        elif op == 4:
            palette[a*3:a*3+3] = b.to_bytes(3, 'big')
        elif op == 3:
            offset = a
        elif op in (7,45):
            assert 0 <= offset <= len(screen)-b
            screen[offset:offset+b] = memory.read(store,a,a+b)
            offset += b
            reply = b
        elif op == 5:
            frames.append(bytes(screen))
            rects.append(tuple(int.from_bytes(palette[i*3:i*3+3],'big') for i in range(207,211)))
        elif op == 6:
            closed = True
        elif op == 60:
            atlas = root/'work'/f'k9-{b}.bin'
            reply=0
            if atlas.exists():
                data=atlas.read_bytes()
                assert b==len(data)
                memory.write(store,data,a)
                reply=b
        elif op in (15,16):
            w,h=modes[selected][:2]
            reply = w<<16 | h
        elif op in (61,62,65):
            w,h,mask,tw,th=modes.get(a,(0,0,0,0,0))
            reply={61:w<<16|h,62:mask,65:tw<<16|th}[op]
        elif op == 64:
            reply=65536|rate
        elif op == 63:
            selected,rate=(a,b) if a else (2,60)
            applied.append((selected,rate))
    elif device == 8 and op == 17:
        reply = events.popleft()
    elif device == 8 and op == 44:
        assert a == 1
        reply = 0  # Follow the launched child in this test.
    elif device == 14 and op == 2:
        request=bytes(memory.read(store,a,a+b))
        start,size=struct.unpack_from('<II',request)
        launches.append((drive,bytes(disks[drive][start:start+size]),request[8:]))
    elif device == 14 and op == 0:
        launches.append((drive,bytes(disks[drive][a:a+b])))
    elif device == 9 and op == 28:
        reply=len(package)
        if a not in (-1,0xffffffff):
            data=package[a:a+1024]
            memory.write(store,data,b)
            reply=len(data)
    elif device == 9 and op == 26:
        req=bytes(memory.read(store,a,a+b))
        if req[0] in (1,2,3,4,5,12):
            op,bay=req[0:2]
            tray=trays[bay]
            path,payload=req[6:].split(b'\0',1)
            at=int.from_bytes(req[2:6],'little')
            media_packet=b''
            if op==5 and path:return fail(-3)
            if op in (2,4,12) and path not in tray:return fail(-3)
            if op==1:media_packet=b''.join(k+b'\n' for k in tray)
            elif op==2:media_packet=tray[path][at:at+16384]
            elif op==3:tray[path]=payload
            elif op==12:
                assert payload not in tray
                tray[payload]=tray.pop(path)
            elif op==4:del tray[path]
        elif req[0]==11:
            record_actions.append((req[1],int.from_bytes(req[2:6],'little'),req[6:]))
            media_packet=b"/3/cat.mdk playing 0 3700 555\n"
        else:
            assert req[0]==0
            media_packet=mounts
        reply=len(media_packet)
    elif device == 9 and op == 27:
        assert b == len(media_packet)
        memory.write(store,media_packet,a)
        reply = len(media_packet)
    elif device == 9 and disks:
        disk=disks[drive]
        if op==22:
            if b==2:
                reply=16 if a in disks else 0
            elif (a or 1) in disks:
                drive=a or 1
                reply=0x41504332
        elif op==0:
            reply=16<<20
        elif op==18:
            reply=len(disk)
        elif op==2:
            disk.extend(bytes(max(0,a+4-len(disk))))
        elif op in (15,21):
            data=disk[a:a+(16384 if op==21 else 1024)]
            memory.write(store,data,b)
            reply=len(data)
        elif op==19:
            disk[a:a+1024]=memory.read(store,b,b+1024)
            bytes_written+=1024
            if corrupt_after and bytes_written>=corrupt_after:
                disk[a+100]^=1
                corrupt_after=0
            reply=1024
        elif op==25:
            plan=memory.read(store,b,b+a)
            out=bytearray()
            for src,n in struct.iter_unpack('<iI',plan[1032:]):
                out.extend(plan[:n] if src==-1 else bytes(n) if src==-3 else disk[src:src+n])
            assert struct.unpack_from('<II',plan,1024)==(len(disk),len(out))
            disk[:]=out
            reply=1
    return 1

def read(reg):
    return 1 if reg == 2 else reply

click(90,180)  # desktop Terminal
send('echo tested\r')
send('fastfetch\r')
events.extend([0x40000000 | 65 << 16,0])
send('K9')
events.extend([0x40000000 | 1 << 16,0,0x40000000 | 1 << 16,0])
click(22,22)
click(104,80)
click(15,424)   # Minimize and restore through the slim taskbar.
click(15,424)
click(16,459)  # Welcome
events.extend([0x40000000 | 1 << 16,0,0x40000000 | 61 << 16,0])
events.extend([0x40000000 | 1 << 16,0])
events.extend([0x20000000 | 68<<10 | 203, 0x20100000 | 41<<10 | 80,
               0x20200000 | 41<<10 | 80,0])  # Drag against the taskbar.
send('k9 exit\r')
guest = Instance(store, mod, [Func(store, i.type, {'submit':submit,'read':read}[i.name]) for i in mod.imports])
memory = guest.exports(store)['memory']
assert guest.exports(store)['industrial_main'](store)==0 and closed
if (root/'work/k9-glyphs.bin').exists():
    colors={bytes(palette[i*3:i*3+3]) for i in set(frames[3])}
    assert bytes.fromhex('ffead5') in colors and bytes.fromhex('ef6c76') in colors
assert len(frames)==17 and len(set(frames))>=12
assert frames[0].count(b'\0')>170000 and frames[0].count(b'\x1b')>1000 and frames[1].count(b'\0')>100000
assert frames[2]!=frames[3] and frames[4]!=frames[5]!=frames[6] and frames[7]==frames[9]
assert frames[10]!=frames[9] and frames[11]==frames[9]==frames[13]==frames[15]
assert frames[16][31*640+34]==6  # left window bevel stays outside the taskbar
assert frames[14][40*640+143]==6 and frames[14][388*640+143]==0
assert all(frames[14][i+34:i+640]==frames[15][i+34:i+640] for i in range(389*640,480*640,640))  # status stays in window
assert frames[0][0:34]==frames[16][0:34]
print('K9 APC, GPU, pointer, terminal, editor, dirty close, Start and desktop exit passed')
if '--preview' in sys.argv:
    from PIL import Image
    for i,frame in enumerate(frames):
        view=Image.frombytes('P',(640,480),frame)
        view.putpalette(palette)
        view.save(root/'work'/f'k9-{i}.png')

# Use the real guest ustar reader and APC installer on a pair of writable volumes.
def blank():
    disk=bytearray(2048)
    disk[510:512]=b'\x55\xaa'
    disk[466]=0xdb
    struct.pack_into('<II',disk,470,2,2)
    return disk

def contents(n):
    with tarfile.open(fileobj=io.BytesIO(disks[n][1024:]),mode='r:') as fs:
        return {m.name:fs.extractfile(m).read() for m in fs if m.isfile()}

def session():
    global memory,drive,closed
    drive,closed=1,False
    frames.clear()
    rects.clear()
    vm=Instance(store,mod,[Func(store,i.type,{'submit':submit,'read':read}[i.name]) for i in mod.imports])
    memory=vm.exports(store)['memory']
    assert vm.exports(store)['industrial_main'](store)==0 and closed
    events.clear()

def shortcut_area(f):
    return b''.join(f[y*640+535:(y+1)*640] for y in range(10,170))

# Minimize and restore each built-in window by title bar and taskbar.
disks={1:blank(),2:blank()}
for key,x,y in [(59,139+392,116),(60,125+470,70),(61,143+415,52),
                (62,134+361,188),(65,128+418,106),(66,192+266,87)]:
    events.extend([0x40000000 | key<<16,0])
    click(x,y)
    click(15,424)
    events.extend([0x40000000 | 60<<16,0])
    send("k9 exit\r")
    session()
    assert frames[1]!=frames[2] and frames[1]==frames[3],key
print("K9 title bar minimize and taskbar restore passed for all six built-in windows")
click(75,174)
send('apc -i /2/ doom\r')
send('apc -if /2/ doom\r')
events.extend([0x40000000 | 1<<16,0])
click(584,28)
click(200,185)
session()
assert launches==[(2,contents(2)['home/doom.wasm'])]
assert shortcut_area(frames[0]).count(0)==105*160
assert frames[-1][28*640+584] in range(240,243)
for x,y,params in [(435,185,b'-doom2\0'),(200,275,b'-plutonia\0'),(435,275,b'-tnt\0')]:
    click(584,28)
    click(x,y)
    session()
    assert launches[-1]==(2,contents(2)['home/doom.wasm'],params)
click(584,28)
click(230,340)
click(160,164)
session()
assert launches[-1]==(2,contents(2)['home/doom.wasm'],b'-doom2\0-file\0ATTACK.WAD\0')
click(584,28)
click(535,90) # minimize the picker
click(14,424)  # restore
events.extend([0x40000000|205<<16,0,0x40000000|28<<16,0])
session()
assert launches[-1]==(2,contents(2)['home/doom.wasm'],b'-doom2\0')
assert frames[1]==frames[3]!=frames[2]
for x,y,params in [(200,185,b'-sigil'),(435,185,b'-sigil2'),(200,275,b'-nrftl'),(435,275,b'-rust'),(230,340,b'-dtwid')]:
    click(584,28)
    click(435,340)
    click(x,y)
    session()
    assert launches[-1]==(2,contents(2)['home/doom.wasm'],params+bytes(1)),launches[-1][-1]
print('DOOM Collection, nine launch choices, Master Levels, keyboard and restore passed')
click(90,180)
send('apc -i /1/ quake\r')
events.extend([0x40000000 | 1<<16,0])
click(584,28)
session()
assert launches[-1]==(1,contents(1)['home/quake.wasm'])
assert shortcut_area(frames[-1])!=shortcut_area(frames[0])

click(260,190,True)
click(282,204) # New file
send('demo.txt\r')
click(584,175) # Document below Quake and DOOM Collection
send('saved')
events.extend([0x40000000 | 67<<16,0,0x40000000 | 1<<16,0])
click(260,190,True)
click(282,204)
send('demo.txt\r')
events.extend([0x40000000 | 1<<16,0])
click(260,190,True)
click(282,284) # Large desktop icons
click(72,120)  # Home
click(390,200,True)
click(414,254) # Small Explorer icons
click(390,200,True)
click(420,213)
send('other.txt\r')
events.extend([0x40000000 | 1<<16,0,0x40000000 | 60<<16,0])
send('apc -rm /2/ doom\r')
send('k9 exit\r')
session()
data=contents(1)
assert data['home/Desktop/demo.txt']==b'saved'
assert data['home/other.txt']==b''
assert data['home/.k9']==bytes([0,1,3,1])
assert 'home/doom.wasm' not in contents(2)
if '--preview' in sys.argv:
    for i,frame in enumerate(frames):
        view=Image.frombytes('P',(640,480),frame)
        view.putpalette(palette)
        view.save(root/'work'/f'k9-ui-{i}.png')
# The desktop and file browser should restore different sizes on boot.
# Use the small drive grid to create an empty file on the second volume.
click(77,30)
click(305,130)
click(305,130)
click(515,304,True)
click(515,318)
send('drive2.txt\r')
events.extend([0x40000000 | 1<<16,0,0x40000000 | 60<<16,0])
send('k9 exit\r')
session()
assert not any(frames[0][y*640+535:(y+1)*640].strip(b'\0') for y in range(180,260))
assert contents(2)['home/drive2.txt']==b'' and 'home/drive2.txt' not in contents(1)
print('K9 multi-drive shortcut discovery, install, reinstall, launch, removal, new files and view preferences passed')

# Fill the first page, then click on page two. Package names may differ
# from executables. A stale receipt, a cache and a loose WASM are not apps.
def volume(entries):
    image=io.BytesIO()
    with tarfile.open(fileobj=image,mode='w',format=tarfile.USTAR_FORMAT) as fs:
        for name,payload in entries.items():
            member=tarfile.TarInfo(name)
            member.size=len(payload)
            fs.addfile(member,io.BytesIO(payload))
    disk=blank()[:1024]+image.getvalue()
    struct.pack_into('<I',disk,474,len(disk)//512-2)
    return disk

entries={'home/.apc-installed-absent':b'APC1\nabsent\n1\nhome/missing.wasm\n\n\n',
         'home/.apc-cache-extra':package,'home/loose.wasm':package[len(header):],
         'home/.apc-installed-k9':header,'home/k9.wasm':package[len(header):]}
for i in range(7):
    entries[f'home/.apc-installed-app{i}']=f'APC1\napp{i}\n1\nhome/test{i}.wasm\n\n\n'.encode()
    entries[f'home/test{i}.wasm']=b'\0asm\1\0\0\0'+bytes([i])
disks={1:volume(entries),2:blank()}
click(624,460)
click(584,26)
session()
assert launches[-1]==(1,entries['home/test6.wasm'])
print('K9 paging, custom targets and stale receipt filtering passed')

def scan(n):
    events.extend([0x40000000 | (n << 16), 0])

disks={1:blank(),2:blank()}
scan(66)  # F8, next resolution, next rate, apply
scan(205)
scan(208)
scan(28)
scan(60)
send('display 1440x1080p 60\r')
send('display 2160x1440i 60\r') # Above the simulated pixel clock
send('display 2160x1440i 50\r')
send('display list\r')
send('display auto\r')
send('k9 exit\r')
session()
assert applied==[(2,75),(3,60),(4,306),(2,60)],applied
assert {len(f) for f in frames}=={640*480,800*600,1440*1080,2160*1440}
print('K9 display panel, terminal mode changes, interlace, invalid timing and default reset passed')

old_binary=b'previous executable'
disks={1:volume({'home/k9.wasm':old_binary, 'home/.apc-installed-k9':header}), 2:blank()}
for fault in (16384,0):
    bytes_written,corrupt_after=0,fault
    scan(60)
    send('apc -if /1/ k9\r')
    send('k9 exit\r')
    session()
    assert bytes_written>=len(package)-len(header),bytes_written
    assert contents(1)['home/k9.wasm']==(old_binary if fault else package[len(header):])
print('K9 full executable writes, corruption rejection, previous file retention and retry passed')

def drag(x,y,u,v):
    events.extend([0x20000000|y<<10|x,0x20100000|v<<10|u,0,0x20200000|v<<10|u,0])

def finish():
    scan(60)
    send('k9 exit\r')
    session()

def shot(name,frame,w=640):
    if '--preview' in sys.argv:
        view=Image.frombytes('P',(w,len(frame)//w),frame)
        view.putpalette(palette)
        view.save(root/'work'/f'k9-{name}.png')

# Three ways to mutate a file. The icon has to disappear after rm without F5.
selected=1
disks={1:volume({'home/Desktop/alpha.txt':b'hello','home/keep.txt':b'preserve'}),2:blank()}
scan(60)
send('rm Desktop/alpha.txt\r')
scan(1)
scan(60)
send('touch Desktop/beta.txt\r')
scan(1)
finish()
assert 'home/Desktop/alpha.txt' not in contents(1)
assert 'home/Desktop/beta.txt' in contents(1)
assert shortcut_area(frames[0]).strip(b'\0')
assert not shortcut_area(frames[3]).strip(b'\0')
assert shortcut_area(frames[6]).strip(b'\0')
# Drag a document, a built-in app and a program. Do not dispatch on press.
saved_frames=frames[6]
drag(584,29,205,98)
drag(79,180,466,358)
finish()
assert frames[0]==saved_frames
assert frames[2]==frames[1] and frames[4]==frames[3]
assert not shortcut_area(frames[4]).strip(b'\0')
saved_frames=frames[4]
shot('moved',saved_frames)
click(205,98,True)
click(232,131)
scan(1) # cancel removal
click(205,98)
scan(1)
finish()
assert frames[0]==saved_frames and frames[3]==saved_frames
assert frames[4]!=frames[3] and frames[5]==saved_frames
assert 'home/Desktop/beta.txt' in contents(1)
shot('confirm',frames[2])
click(205,98,True)
click(232,131)
click(340,273)
click(466,358)
send('touch Desktop/third.txt\r')
scan(1)
finish()
assert 'home/Desktop/beta.txt' not in contents(1)
assert contents(1)['home/Desktop/third.txt']==b''
assert 'home/keep.txt' in contents(1)
print('K9 shell change notifications, document drag, built-in drag, reload, cancel and delete passed')
disks={1:volume({'home/plain.txt':b'file'}),2:blank()}
click(80,103)
click(200,126,True)
click(230,319)
click(340,273)
finish()
assert 'home/plain.txt' not in contents(1)
print('K9 Explorer right-click delete passed')
entries={'home/.apc-installed-quake':b'APC1\nquake\n1\nhome/quake.wasm\n\n\n',
         'home/quake.wasm':b'\0asm\1\0\0\0'}
disks={1:volume(entries),2:blank()}
prior=len(launches)
drag(584,28,317,84)
finish()
assert len(launches)==prior
assert frames[2][105*640+281] in range(249,252)
assert int.from_bytes(palette[211*3:212*3],'big')==(1<<23)|265<<11|89
click(281,105)
session()
assert launches[-1]==(1,entries['home/quake.wasm'])
click(281,105,True)
click(313,138)
finish()
assert not any(p in range(249,252) for p in frames[-1])
assert contents(1)['home/quake.wasm']==entries['home/quake.wasm']
click(300,150,True)
click(320,284)
click(584,28,True)
click(515,82)
click(340,273)
finish()
assert 'home/quake.wasm' not in contents(1)
assert 'home/.apc-installed-quake' not in contents(1)
print('K9 moved game icons, open on release, hide, reset and APC uninstall passed')

# Desktop scale is saved independently from video mode. Test click mapping
# at fractional zoom and the clamp on a smaller monitor.
selected=2
disks={1:blank(),2:blank()}
scan(66)
click(540,479)
scan(1)
click(88,191)
send("touch zoom.txt\r")
scan(1)
finish()
assert 'home/zoom.txt' in contents(1)
assert contents(1)['home/.k9'][4]==1
assert int.from_bytes(palette[238*3:239*3],'big')==727<<12|545
shot('scale110',frames[2],800)
scan(66)
send('+')
send('+')
finish()
assert contents(1)['home/.k9'][4]==2
assert int.from_bytes(palette[238*3:239*3],'big')==640<<12|480
shot('scale125',frames[3],800)
selected=1
finish()
assert int.from_bytes(palette[238*3:239*3],'big')==640<<12|480
assert contents(1)['home/.k9'][4]==2
selected=3
scan(66)
send('+++++++')
finish()
assert contents(1)['home/.k9'][4]==6
assert int.from_bytes(palette[238*3:239*3],'big')==640<<12|480
print('K9 scaling by button and keyboard, consistent input, persistence and mode limits passed')

# A prompt-only repaint must look identical to a complete window redraw (F2).
# Check history after enough output to scroll, movement, and fractional scaling.
for selected,scale in [(1,0),(2,1),(3,0),(3,3)]:
    disks={1:volume({'home/.k9':bytes([0,1,2,0,scale])}),2:blank()}
    scan(60)
    send('help\r')
    scan(200)
    scan(60)
    scan(208)
    scan(60)
    send('apc')
    scan(60)
    scan(14)
    scan(60)
    scan(14)
    scan(14)
    finish()
    assert frames[2]!=frames[3]==frames[4]
    assert frames[2]==frames[5]==frames[6]
    assert frames[6]!=frames[7]==frames[8]
    assert frames[8]!=frames[9]==frames[10]
    assert frames[6]==frames[12]
    if scale==3:
        shot('native-terminal',frames[3],1440)
        scan(66)
        finish()
        shot('native-settings',frames[1],1440)
print('K9 incremental typing, backspace and history match full repaints at three display settings')


# Active frame motion is previewed locally. Only down/up reach the guest.
selected=1
disks={1:blank(),2:blank()}
def settle(x,y,u,v):
    events.extend([0x20000000|y<<10|x,0,0x20200000|v<<10|u,0])
scan(60)
for i in range(36):send('echo shell row %d\r'%i)
events.extend([0x21300000|121<<10|160,0])
scan(60)
events.extend([0x20300000|121<<10|160,0])
scan(201)
scan(209)
settle(626,387,540,325)
settle(127,60,80,34)
settle(202,44,170,62)
send('play /3/cat.mdk\r')
send('pause cat.mdk\r')
send('stop /3/cat.mdk\r')
finish()
assert frames[37]!=frames[38]==frames[39]
assert frames[37]==frames[40]==frames[42]!=frames[41]
assert rects[44][:3]==(0x4b3902,125<<12|58,416<<12|268),rects[44]
assert rects[46][:3]==(0x4b3902,78<<12|32,463<<12|294)
assert rects[48][:3]==(0x4b3902,46<<12|50,463<<12|294)
assert record_actions==[(3,1,b'cat.mdk\0'),(0,2,b'cat.mdk\0'),(3,3,b'cat.mdk\0')],record_actions
print("K9 wheel, pages, corner resizing, drag without intermediate motion and music commands passed")
player=root.parent/'github/build/industrial-wasm/player/1.1.apc'
if player.exists():
    blob=player.read_bytes()
    disks={1:volume({'home/.apc-cache-player@1.1.apc':blob}),2:blank()}
    scan(60)
    send('apc -i /1/ player\r')
    scan(1)
    click(584,28)
    finish()
    assert contents(1)['home/player.wasm']==blob.split(b'\n\n\n',1)[1]
    assert launches[-1]==(1,contents(1)['home/player.wasm'])
    print("Independent player APC installed from cache and launched by K9 shortcut")

# A previously free-positioned game shortcut must reach the stock left rail
# and land exactly one row below Control Panel. Test the persisted result too.
selected=1
disks={1:volume(entries),2:blank()}
drag(584,28,0,394)
finish()
assert int.from_bytes(palette[211*3:212*3],'big')==(1<<23)|63<<11|385
finish()
assert int.from_bytes(palette[211*3:212*3],'big')==(1<<23)|63<<11|385
print("K9 stock column, row pitch and reload passed")
cat=b'Music disc  minecraft:music_disc_cat\nDuration  185 s\nRead-only\n'
trays={3:{b'cat.mdk':cat},4:{}}
disks={1:blank(),2:blank()}
scan(60)
send('copy /3/cat.mdk /1/home/\r')
send('rename /1/home/cat.mdk mix.mdk\r')
send('cp mix.mdk /2/\r')
send('copy /2/mix.mdk /4/song.mdk\r')
send('rename /4/song.mdk b.mdk\r')
send("k9 exit\r")
session()
assert contents(1)['home/mix.mdk']==contents(2)['home/mix.mdk']==trays[4][b'b.mdk']==cat
(root/'work/track-boot.bin').write_bytes(disks[1])
(root/'work/track-data.bin').write_bytes(disks[2])
trays[3]={}
scan(60)
send('cp /4/b.mdk /3/\r')
send('copy /1/home/mix.mdk /3/a.mdk\r')
send('rename /3/a.mdk /3/c.mdk\r')
send('k9 exit\r')
session()
assert trays[3]=={b'b.mdk':cat,b'c.mdk':cat}
print("K9 optical to boot to disk 2 to floppy to swapped multi-track CD-RW passed")
disks={1:volume({'home/plain.txt':b'keep'}),2:blank()}
click(80,103)
click(200,126,True)
click(230,340)
send('renamed.txt\r')
finish()
assert contents(1)=={'home/renamed.txt':b'keep'},list(contents(1))
print("Explorer right click rename preserves contents")

text_data=b'0123456789\tEnd\r\n'*4500
binary_data=bytes(range(256))*300
trays={3:{b'large.dat':binary_data}}
disks={1:volume({'home/long.ini':text_data,'home/edit.wasm':binary_data}),2:blank()}
scan(60)
send('notepad /1/home/long.ini\r')
send('new\r')
scan(209)
scan(67)
scan(60)
send('notepad /3/large.dat\r')
send('7f')
scan(67)
scan(60)
send('notepad /1/home/edit.wasm\r')
send('00fe')
scan(67)
finish()
assert contents(1)['home/long.ini']==b'new\r\n'+text_data
assert contents(1)['home/edit.wasm']==b'\x00\xfe'+binary_data[2:]
assert trays[3][b'large.dat']==b'\x7f'+binary_data[1:]
disks={1:volume({'home/sample.wasm':binary_data}),2:blank()}
click(80,103)
click(200,126,True)
click(230,360)
send('42')
scan(67)
finish()
assert contents(1)['home/sample.wasm']==b'B'+binary_data[1:]
print("Notepad multi-chunk CRLF, editable binary on media and fixed drives, Explorer Edit passed")

# Check exact-capacity saves, including a zero final byte. A failed open must
# leave the original oversize file and the previous editor buffer intact.
limit=bytes(range(256))*(1<<12)
trays={3:{b'full.bin':limit,b'oversize.bin':limit+b'x'}}
disks={1:volume({'home/too.large':limit+b'x'}),2:blank()}
scan(60)
send('notepad /3/full.bin\r')
send('a5')
scan(67)
scan(60)
send('notepad /3/oversize.bin\r')
send('notepad /1/home/too.large\r')
scan(65)
send('b6')
scan(67)
finish()
assert trays[3][b'full.bin']==b'\xa5\xb6'+limit[2:]
assert contents(1)['home/too.large']==trays[3][b'oversize.bin']==limit+b'x'
print("Notepad exact 1 MiB save and safe rejection above limit passed")

disks={1:blank(),2:blank()}
scan(60) # Terminal, then Notepad above it
scan(65)
click(527,105) # maximize Notepad
click(16,424) # foreground Terminal
click(16,392) # foreground still-maximized Notepad
click(589,11) # restore
finish()
assert frames[3]==frames[5] and frames[2]==frames[6] and frames[4]!=frames[3]
assert all(frame[40*640:70*640:640]==frames[0][40*640:70*640:640] for frame in frames)
print("K9 built-in maximize, switch, restore and task rail passed")
