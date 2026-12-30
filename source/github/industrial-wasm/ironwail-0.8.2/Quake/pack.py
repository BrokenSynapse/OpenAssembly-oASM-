import zipfile,sys,os,io,struct,zlib
from pathlib import Path
root=Path(__file__).resolve().parents[4]
sys.path.insert(0,str(root/'.stitch-tools'))
import pycdlib
os.chdir(Path(__file__).parent)
z=zipfile.ZipFile(sys.argv[1] if len(sys.argv)>1 else Path.home()/'Downloads/lite.zip')
files={}
for i in range(2):
 data=z.read(f'lite/id1/pak{i}.pak')
 magic,o,s=struct.unpack_from('<4sII',data)
 assert magic==b'PACK'
 for name,start,length in struct.iter_unpack('<56sII',data[o:o+s]):
  name=name.rstrip(b'\0')
  if not name.endswith(b'.lit'):files[name]=data[start:start+length]
# Keep BSP v29 over the wire. The client samples one light byte per face
# and the top texture mip only. Strip unused lower levels when mastering.
def compact(data):
 lumps=[data[o:o+l] for o,l in struct.iter_unpack('<II',data[4:124])]
 faces=bytearray(lumps[7]);lights=bytearray()
 for i in range(16,len(faces),20):
  n=struct.unpack_from('<i',faces,i)[0]
  if n>=0:
   struct.pack_into('<i',faces,i,len(lights));lights.append(lumps[8][n])
 lumps[7],lumps[8]=faces,lights
 t=lumps[2]
 if len(t)>4:
  count=struct.unpack_from('<I',t)[0]
  out=bytearray(t[:4+4*count])
  for k in range(4,4+count*4,4):
   at=struct.unpack_from('<i',t,k)[0]
   if at<0:continue
   w,h,start=struct.unpack_from('<III',t,at+16)
   struct.pack_into('<I',out,k,len(out))
   out.extend(t[at:at+40+w*h] if start else t[at:at+40])
  lumps[2]=out
 out=bytearray(data[:124])
 for i,l in enumerate(lumps):
  out.extend(bytes(-len(out)%4));struct.pack_into('<II',out,4+i*8,len(out),len(l));out.extend(l)
 return out

# Mesh and skin in page zero. Each following page holds one or more poses.
def mesh(data):
 ns,w,h,nv,nt,nf=struct.unpack_from('<6i',data,48)
 off=84
 for i in range(ns):
  count=1
  if struct.unpack_from('<i',data,off)[0]:
   count=struct.unpack_from('<i',data,off+4)[0];off+=4+4*count
  off+=4
  if not i:skin=bytes(data[off+y*h//64*w+x*w//64] for y in range(64) for x in range(64))
  off+=w*h*count
 end=off+12*nv+16*nt
 first=bytearray(data[:84]+skin+data[off:end]);off=end
 pages=[first,bytearray()]
 for i in range(nf):
  st=off;count=1
  if struct.unpack_from('<i',data,off)[0]:
   count=struct.unpack_from('<i',data,off+4)[0];off+=12+count*4
  off+=4+(24+nv*4)*count
  if len(pages[-1])+off-st>65536:pages.append(bytearray())
  first.extend(struct.pack('<II',len(pages)-1,len(pages[-1])))
  pages[-1].extend(data[st:off])
 assert max(map(len,pages))<=65536 and nv<=1024
 return pages
assert len(files)<512
buf=bytearray(68*512)
for i,(name,data) in enumerate(files.items()):
 if name.endswith(b'.bsp'):data=compact(data)
 mdl=name.endswith(b'.mdl')
 parts=mesh(data) if mdl else [data]
 at=len(buf)
 if mdl:buf.extend(bytes(8*len(parts)))
 for k,part in enumerate(parts):
  a=zlib.compress(part,6)[2:-4]
  assert zlib.decompress(a,-15)==part
  if mdl:struct.pack_into('<II',buf,at+k*8,len(buf),len(a))
  buf.extend(a)
 struct.pack_into('<56sIII',buf,i*68,name,at,len(buf)-at,len(data))
print(len(buf),[n for n in files if n.startswith(b'gfx/')][:12])
Path('lite.bin').write_bytes(buf)
iso=pycdlib.PyCdlib()
iso.new(vol_ident='IRONWAIL_OASM')
for n,b in [('SYSTEM.WAS',Path('iron.wasm').read_bytes()),('LITE.PAK',buf),('COPYING.TXT',z.read('lite/id1/docs/COPYING')),('LICENSE.TXT',Path('../LICENSE.txt').read_bytes()),('PAD.BIN',bytes(16384))]:
 iso.add_fp(io.BytesIO(b),len(b),iso_path='/'+n+';1')
out=root/'fixtures/ioc-iron.iso'
out.parent.mkdir(exist_ok=True,parents=True)
iso.write(str(out));iso.close()
print(out.stat().st_size)
assert out.stat().st_size<=25000000
