-- Read the installer-created data partition. Each record publishes its size last.
local ioDisk=storage
local function word(pos)
  local aligned=pos-pos%4
  local a=ioDisk(1,aligned)
  if aligned==pos then return a end
  return ((a >> (8*(pos%4))) | (ioDisk(1,aligned+4) << (32-8*(pos%4)))) & 0xffffffff
end
local first,last
for i=0,3 do
  local p=446+16*i
  if word(p+4)&255==0xdb then
    first=word(p+8)*512
    last=first+word(p+12)*512
    break
  end
end
assert(first and first>=512 and last<=ioDisk(0) and first<last,"missing Lua data partition")
local tail=first
local function unpackRecord(data)
  local name,source=string.unpack("<s2s4",data)
  if directories and not files[name] then indexFile(name) end
  files[name]=source
end
local cachedAt,cache=-1,""
local function readDisk(pos,n)
  local parts={}
  while n>0 do
    if pos<cachedAt or pos>=cachedAt+#cache then
      cachedAt=pos
      cache=blockread(9,pos)
    end
    if #cache==0 then return table.concat(parts)..string.rep("\0",n) end
    local offset=pos-cachedAt
    local count=math.min(n,#cache-offset)
    parts[#parts+1]=cache:sub(offset+1,offset+count)
    pos,n=pos+count,n-count
  end
  return table.concat(parts)
end
while tail+4<=last do
  local len=string.unpack("<I4",readDisk(tail,4))
  if len==0 then break end
  assert(len<=last-tail-4,"damaged data partition")
  unpackRecord(readDisk(tail+4,len))
  tail=tail+4+((len+3)//4)*4
end
local function store(name,source)
  local data=string.pack("<s2s4",name,source)
  local padded=data..string.rep("\0",(-#data)%4)
  assert(tail+8+#padded<=last,"data partition full")
  for i=1,#padded,4 do ioDisk(2,tail+3+i,string.unpack("<I4",padded,i)) end
  ioDisk(2,tail+4+#padded,0)
  ioDisk(2,tail,#data)
  tail=tail+4+#padded
  if directories and not files[name] then indexFile(name) end
  files[name]=source
  return true
end
local function write(s)
  for i=1,#s do console(1,s:byte(i)) end
end
function print(...)
  for i=1,select("#",...) do
    if i>1 then write("  ") end
    write(tostring(select(i,...)))
  end
  write("\n")
end
local history={}
local function readLine(remember)
  local line,pos="",0
  local entry,draft=#history+1,""
  console(11,1)
  while true do
    local c=console(13)
    if c==4 then console(11,0);write("\n");return nil end
    if c==10 or c==13 then
      console(11,0); write("\n")
      if remember and line~="" and line~=history[#history] then
        history[#history+1]=line
        if #history>64 then table.remove(history,1) end
      end
      return line
    end
    local old,was=line,pos
    if c==2 then pos=math.max(0,pos-1)
    elseif c==6 then pos=math.min(#line,pos+1)
    elseif remember and (c==16 or c==14) then
      if entry==#history+1 then draft=line end
      entry=math.max(1,math.min(#history+1,entry+(c==16 and -1 or 1)))
      line=history[entry] or draft; pos=#line
    elseif c==8 and pos>0 then
      line=line:sub(1,pos-1)..line:sub(pos+1); pos=pos-1
    elseif c>=32 and c<127 then
      line=line:sub(1,pos)..string.char(c)..line:sub(pos+1); pos=pos+1
    end
    if old~=line then
      local prefix=(c>=32 and c<127 and was==#old) and #old or 0
      while prefix<#old and prefix<#line and old:byte(prefix+1)==line:byte(prefix+1) do prefix=prefix+1 end
      if prefix<#old then console(10,#old-prefix) end
      write(line:sub(prefix+1))
    end
    if old~=line or was~=pos then console(11,#line-pos+1) end
  end
end
function io.write(...)
  for i=1,select("#",...) do write(tostring(select(i,...))) end
  return true
end
io.read=function() return readLine(false) end
local readOpen,readClose=fs.open,fs.close
function fs.open(name,mode)
  if not mode or mode:sub(1,1)=="r" then return readOpen(name,mode) end
  name=path(name)
  if name:match("^/media/") or not mode:match("^[wa]b?$") then return nil,"invalid mode or read-only media" end
  sequence=sequence+1
  handles[sequence]={name=name,data=mode:sub(1,1)=="a" and (files[name] or "") or ""}
  return sequence
end
function fs.write(h,data)
  local f=assert(handles[h],"bad handle")
  if not f.name then return nil,"not open for writing" end
  f.data=f.data..data
  return true
end
function fs.close(h)
  local f=handles[h]
  if f and f.name then store(f.name,f.data) end
  return readClose(h)
end
function fs.isReadOnly() return false end
-- Scratch words follow the journal terminator and are never replayed as files.
local function transfer(device,op,data)
  data=data or ""
  local base=tail+4
  assert(base+#data+3<=last,"insufficient transfer space")
  local padded=data..string.rep("\0",(-#data)%4)
  for i=1,#padded,4 do ioDisk(2,base+i-1,string.unpack("<I4",padded,i)) end
  assert(device(op,base,#data)==1,"device busy, missing, or write protected")
  local status
  repeat status=device(6) until status~=0
  assert(status==1,"medium changed or operation refused")
  return true
end
ioc={}
local function floppyFiles()
  local size,token=floppy(0),floppy(1)
  local chunks={}
  for at=0,size-1,1024 do chunks[#chunks+1]=blockread(10,at) end
  local image=table.concat(chunks)
  assert(#image==size and floppy(1)==token,"floppy changed during read")
  local entries,pos={},1
  while pos<=size do
    local len=string.unpack("<I4",image,pos)
    local name,source,finish=string.unpack("<s2s4",image,pos+4)
    assert(finish==pos+4+len and name:sub(1,1)=="/" and not entries[name],"invalid volume")
    entries[name]=source
    pos=pos+4+((len+3)//4)*4
  end
  assert(pos==size+1,"invalid volume length")
  return entries,size,token
end
ioc.floppy={
  refresh=function() return transfer(floppy,8) end,
  list=function() local names={} for name in pairs(floppyFiles()) do names[#names+1]=name end; table.sort(names); return names end,
  read=function(name) return (floppyFiles())[path(name)] end,
  writable=function() return floppy(3)==1 end,
  write=function(name,data)
    assert(type(name)=="string" and type(data)=="string","expected path and file contents")
    return transfer(floppy,4,string.pack("<s2",name:gsub("^/+",""))..data)
  end
}
ioc.mdisc={
  open=function() return transfer(optical,8) end,
  close=function() return transfer(optical,9) end,
  tray=function() return optical(10) end,
  space=function() assert(optical(0)==1,"no disc"); return optical(1),optical(2),optical(3) end,
  record=function(image) return transfer(optical,4,image) end,
  clear=function() return transfer(optical,5) end,
  read=function(offset) return optical(7,offset) end
}
package.loaded.mdisc=ioc.mdisc
package.loaded.floppy=ioc.floppy
local function bootInstalled()
  return assert(load(files["/init.lua"],"=/init.lua","t"))()
end
if files["/init.lua"] then return bootInstalled() end

-- Import a mounted volume as a single append. Check every destination before publication.
function installVolume()
  local imported,size,token=floppyFiles()
  assert(size>0,"no readable OC floppy mounted")
  assert(tail+size+4<=last,"insufficient HDD space")
  for name,source in pairs(imported) do
    assert(not files[name] or files[name]==source,"destination exists: "..name)
    assert(not name:match("^/media/"),"reserved media path")
  end
  assert(imported["/init.lua"],"volume has no /init.lua")
  assert(load(imported["/init.lua"],"=/init.lua","t"))
  assert(floppy(2,tail,token)==1,"volume changed or HDD write refused")
  tail=tail+size
  for name,source in pairs(imported) do files[name]=source end
  directories=nil
  print("Installation complete. Cold boot this HDD to start /init.lua.")
  return true
end
package.loaded.filesystem=fs
function install(name,source)
  if name=="openos" and not source then return installVolume() end
  assert(type(name)=="string" and name:match("^[%w_-]+$"),"use a program name")
  if source==nil then source=files["/media/bin/"..name..".lua"] end
  if source==nil then
    print("Enter Lua source; finish with a line containing only .")
    local lines={}
    while true do local line=readLine(); if not line or line=="." then break end; lines[#lines+1]=line end
    source=table.concat(lines,"\n")
  end
  assert(load(source,"="..name,"t"))
  return store("/bin/"..name..".lua",source)
end
function loadfile(name,mode,env)
  local source=files[path(name)]
  if not source then return nil,"file not found" end
  return load(source,"="..name,mode or "t",env or _G)
end
function dofile(name) return assert(loadfile(name))() end
function run(name,...) return assert(loadfile("/bin/"..name..".lua"))(...) end
table.insert(package.searchers,2,function(name)
  local file="/bin/"..name:gsub("%.","/")..".lua"
  return loadfile(file) or loadfile("/media/lib/"..name:gsub("%.","/")..".lua") or ("no installed module "..name)
end)
package.loaded.component=component
package.loaded.computer=computer
package.loaded.unicode=unicode
package.loaded.event={pull=function(timeout,filter)
  if type(timeout)=="string" then filter,timeout=timeout,nil end
  local deadline=computer.uptime()+(timeout or math.huge)
  repeat
    local e=table.pack(computer.pullSignal(deadline-computer.uptime()))
    if not filter or e[1]==filter then return table.unpack(e,1,e.n) end
  until computer.uptime()>=deadline
end,push=computer.pushSignal}
fs.getLabel=function() return "Lua programs" end
print(ioc_lua_release)
while true do
  write("lua> ")
  local source=readLine(true)
  if not source then return end
  local fn,err=load("return "..source,"=stdin","t")
  if not fn then
    fn,err=load(source,"=stdin","t")
    while not fn and err:match("<eof>") do
      write(">> ");local extra=readLine();if not extra then return end
      source=source.."\n"..extra;fn,err=load(source,"=stdin","t")
    end
  end
  if fn then
    local values=table.pack(pcall(fn))
    if not values[1] then print(values[2])
    elseif values.n>1 then print(table.unpack(values,2,values.n)) end
  else print(err) end
end
