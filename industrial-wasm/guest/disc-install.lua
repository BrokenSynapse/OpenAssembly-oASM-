-- Install an oASM application package from the ISO root into the running OpenOS.
local fs = require("filesystem")
local drive = assert(ioc and ioc.mdisc, "oASM optical drive API unavailable")
local _, _, capacity = drive.space()
collectgarbage("collect")
local function read(at, length)
  assert(at >= 0 and length >= 0 and at + length <= capacity, "Invalid disc extent")
  local chunks,words={},{}
  for offset=0,length-1,256 do
    local n=math.min(256,length-offset)
    for i=0,n-1,4 do
      words[i//4+1]=string.pack("<I4",drive.read(at+offset+i)&0xffffffff)
    end
    chunks[#chunks+1]=table.concat(words,"",1,(n+3)//4):sub(1,n)
  end
  return table.concat(chunks)
end
local descriptor = read(32768, 190)
assert(descriptor:sub(1,6) == "\1CD001", "Expected an ISO 9660 disc")
local root = string.unpack("<I4",descriptor,159)*2048
local length = string.unpack("<I4",descriptor,167)
assert(length <= 32768, "Unsupported root directory size")
local directory = read(root,length)
local entries, pos = {}, 1
while pos <= #directory do
  local n = directory:byte(pos)
  if n == 0 then
    pos = ((pos-1)//2048+1)*2048+1
  else
    assert(n >= 34 and pos+n-1 <= #directory, "Invalid directory record")
    local name=directory:sub(pos+33,pos+32+directory:byte(pos+32))
    entries[name]={string.unpack("<I4",directory,pos+2)*2048,string.unpack("<I4",directory,pos+10)}
    pos = pos+n
  end
end
local function entry(name,limit)
  local item=entries[name..";1"]
  assert(item and item[2]<=limit,"Missing or invalid "..name)
  return read(item[1],item[2])
end
local requested=...
local filename="PACKAGE.BIN"
if requested then
  filename=nil
  for line in entry("PACKAGES.IDX",8192):gmatch("[^\r\n]+") do
    local id,file=line:match("^([%w_-]+) ([A-Z0-9_]+%.[A-Z0-9]+)$")
    assert(id,"Invalid optical package index")
    if id:lower()==requested:lower() then filename=file;break end
  end
  assert(filename,"Program not on disc: "..requested)
end
local packageData=entry(filename,256*1024)
assert(packageData and packageData:sub(1,4)=="IOC1", "No oASM application package on disc")
local count, cursor = string.unpack("<I2",packageData,5)
local pending, seen = {}, {}
for i=1,count do
  local start=cursor
  local name,data,oldSize,crc
  name,data,oldSize,crc,cursor = string.unpack("<s2s4I4I4",packageData,cursor)
  assert(name:match("^/[A-Za-z0-9_./%-]+$") and fs.canonical(name)==name
    and name~="/" and not seen[name], "Invalid or duplicate package path")
  seen[name]=true
  if fs.exists(name) then
    local f=assert(io.open(name,"rb"))
    local old=f:read("*a")
    f:close()
    if old~=data then
      assert(old and #old==oldSize,"Keeping existing file: "..name)
      local sum=0xffffffff
      for j=1,#old do
        sum=sum~old:byte(j)
        for bit=1,8 do sum=(sum>>1)~((sum&1)*0xedb88320) end
      end
      assert((sum~0xffffffff)==crc,"Keeping edited file: "..name)
      pending[#pending+1]=start
    end
  else
    pending[#pending+1]=start
  end
end
assert(cursor==#packageData+1,"Invalid package length")
collectgarbage("collect")
for _,start in ipairs(pending) do
  local name,data=string.unpack("<s2s4",packageData,start)
  local dir=fs.path(name)
  local f,why=io.open(name,"wb")
  if not f and not fs.exists(dir) then assert(fs.makeDirectory(dir));f,why=io.open(name,"wb") end
  assert(f,why)
  assert(f:write(data))
  assert(f:close())
  collectgarbage("step",64)
end
print(#pending==0 and "Already installed." or "Installed. Ready to use.")
