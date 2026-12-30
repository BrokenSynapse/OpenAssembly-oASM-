# Build-time camera extraction for the two supplied LibreQuake protocol 15 demo1 recordings.
# Read player 1 updates only. No textures, sounds or music are embedded.
from pathlib import Path
import struct, zipfile, sys, math
for edition,expected,level in [('full',2918,'lq_e1m4'),('lite',4528,'lq_e0m1')]:
    with zipfile.ZipFile(Path(sys.argv[1] if len(sys.argv)>1 else Path.home()/'Downloads')/(edition+'.zip')) as z:
        pak=z.read(edition+'/id1/pak0.pak')
    magic,offset,length=struct.unpack_from('<4sII',pak)
    assert magic==b'PACK'
    pos,size=next((p,n) for name,p,n in struct.iter_unpack('<56sII',pak[offset:offset+length]) if name.rstrip(b'\0')==b'demo1.dem')
    demo=pak[pos:pos+size]
    assert ('maps/'+level+'.bsp').encode() in demo[:500]
    i=demo.index(b'\n')+1
    rows=[]
    while i<len(demo):
        n,pitch,yaw,roll=struct.unpack_from('<Ifff',demo,i)
        i+=16
        data=demo[i:i+n]
        i+=n
        if data[0]!=7: continue
        # svc_time, optional view change, svc_clientdata, then the first entity.
        # These recordings use U_FRAME, U_ANGLE1/2 and all three origin fields.
        k=data.find(b'\xdf\x01\x01',0,66)
        assert k in (22,23,27,28,32)
        x,_,y,_,z=struct.unpack_from('<hBhBh',data,k+4)
        assert all(math.isfinite(v) for v in (pitch,yaw,roll))
        rows.append((x,y,z,*[round(v*65536/360)%65536 for v in (pitch,yaw,roll)]))
    assert len(rows)==expected
    # The attract recordings hold three fixed views for long periods.
    from collections import Counter
    counts=Counter(rows)
    rows=[row for row in counts if counts[row]>100]
    assert len(rows)==3
    with Path(__file__).with_name(edition+'_camera.h').open('w') as out:
        print('#define DEMO_MAP "'+level+'"\nstatic const Camera route[]={',file=out)
        for row in rows:print('{'+','.join(map(str,row))+'},',file=out)
        print('};',file=out)
