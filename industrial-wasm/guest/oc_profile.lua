-- Lua 5.5 makes generic-for bindings constant. Older OC sources reassign them.
local nativeLoad=load
function load(source,name,mode,env)
  if env==nil then env=_G end
  local fn,err=nativeLoad(source,name,mode,env)
  if type(source)~="string" then return fn,err end
  local changed={}
  while not fn do
    local var=err:match("attempt to assign to const variable '([%w_]+)'")
    if not var or changed[var] then break end
    changed[var]=true
    source=source:gsub("(for%s+([%w_%s,]+)%s+in%s+[^\n]-%s+do%f[%W])",function(header,names)
      for id in names:gmatch("[%w_]+") do
        if id==var then return header.." local "..var.."="..var.."; " end
      end
      return header
    end)
    fn,err=nativeLoad(source,name,mode,env)
  end
  return fn,err
end
-- Guest adapters for the installed system volume and serial console.
local files = volume
volume = nil
local components, types, handles = {}, {}, {}
local sequence = 0
local root = "00000000-0000-4000-8000-000000000001"
local function register(id, kind, device)
  device.address, device.type = id, kind
  components[id], types[id] = device, kind
end
local function path(s)
  return "/" .. s:gsub("^/+", ""):gsub("/+$", "")
end
local fs = {}
-- Build the mounted volume's directory index once, on first lookup.
local directories
local function indexFile(name)
  local parent="/"
  for entry in name:gmatch("[^/]+/?") do
    directories[parent]=directories[parent] or {}
    directories[parent][entry]=true
    parent=parent..entry
  end
end
local function directory(s)
  if not directories then
    directories={}
    for name in pairs(files) do indexFile(name) end
  end
  return directories[s=="/" and "/" or s.."/"]
end
function fs.list(s)
  local result={}
  for entry in pairs(directory(path(s)) or {}) do result[#result+1]=entry end
  table.sort(result)
  return result
end
function fs.isDirectory(s) s=path(s); return s=="/" or directory(s)~=nil end
function fs.exists(s) s=path(s); return files[s]~=nil or s=="/" or directory(s)~=nil end
function fs.open(s,mode)
  if mode and not mode:match("^r") then return nil,"read-only system volume" end
  local data=files[path(s)]
  if not data then return nil,"file not found" end
  sequence=sequence+1
  handles[sequence]={data=data,pos=1}
  return sequence
end
function fs.read(h,n)
  local f=assert(handles[h],"bad handle")
  if f.pos>#f.data then return nil end
  local s=f.data:sub(f.pos,f.pos+math.min(n,8192)-1)
  f.pos=f.pos+#s
  return s
end
function fs.close(h) handles[h]=nil; return true end
function fs.size(s) return #(files[path(s)] or "") end
function fs.lastModified() return 0 end
function fs.isReadOnly() return true end
function fs.getLabel() return "OpenOS" end
register(root,"filesystem",fs)
component={}
local component=component
-- INSERT_COMPONENT_BUS
function checkArg(n,x,...)
  for i=1,select("#",...) do if type(x)==select(i,...) then return end end
  error("bad argument #"..n.." ("..type(x)..")",3)
end
local events={}
local heap=ioc_heap
ioc_heap=nil
computer={uptime=uptime,getBootAddress=function() return root end,tmpAddress=function() end,
  address=function() return "00000000-0000-4000-8000-000000000000" end,
  totalMemory=function() return heap(false) end,freeMemory=function() return heap(true) end}
local computer=computer
function computer.getProgramLocations()
  for address in component.list("computer",true) do
    if address~=computer.address() and component.methods(address).getProgramLocations then
      local ok,locations=pcall(component.invoke,address,"getProgramLocations")
      if ok and type(locations)=="table" then return locations end
    end
  end
  return {}
end
function computer.pushSignal(...) events[#events+1]=table.pack(...); return true end
local screen,keyboard,gpu="ioc-screen","ioc-keyboard","ioc-gpu"
function computer.pullSignal(timeout)
  local deadline=uptime()+(timeout or math.huge)
  repeat
    if #events>0 then local e=table.remove(events,1);return table.unpack(e,1,e.n) end
    if not signalTopology then signalTopology=computer.pushSignal end
    if uptime()>=untilTime then discover() end
    local c=console(17,(timeout==nil or timeout>0) and 1 or 0)
    if c & 0x40000000 ~= 0 then
      local scan,char=(c>>16)&255,c&65535
      return c & 0x20000000 == 0 and "key_down" or "key_up",keyboard,char,scan,"player"
    end
    if c>0x10000 then
      local n=c-0x10000
      local text={}
      for i=1,n do text[i]=string.char(console(2)) end
      return "clipboard",keyboard,table.concat(text),"player"
    end
    if c>0 then
      local key=c==10 and 28 or c==8 and 14 or c==16 and 200 or c==14 and 208 or c==2 and 203 or c==6 and 205 or 0
      if key>=200 then c=0 end
      c=c==10 and 13 or c
      computer.pushSignal("key_up",keyboard,c,key,"player")
      return "key_down",keyboard,c,key,"player"
    end
  until uptime()>=deadline
end
local w,h,fg,bg=80,25,0xffffff,0
local display={}
local cursorCell=-1
function display.getScreen() return screen end
function display.getViewport() return w,h end
display.getResolution=display.getViewport
display.maxResolution=display.getViewport
function display.setResolution(x,y) return x==w and y==h end
function display.getDepth() return 8 end
display.maxDepth=display.getDepth
function display.getForeground() return fg end
function display.getBackground() return bg end
function display.setForeground(v) local old=fg; fg=v; if old~=v then console(14,fg,bg) end; return old end
function display.setBackground(v) local old=bg; bg=v; if old~=v then console(14,fg,bg) end; return old end
function display.set(x,y,s)
  if y<1 or y>h then return false end
  for _,c in utf8.codes(s) do
    if x>=1 and x<=w then
      local cell=(y-1)*w+x-1
      console(5,cell,c)
      if bg==0xffffff and fg==0 then
        cursorCell=cell; console(12,cell)
      elseif cursorCell==cell then
        cursorCell=-1; console(12,-1)
      end
    end
    x=x+1
  end
  return true
end
local function rect(x,y,width,height)
  return (x-1) | ((y-1)<<8) | (width<<16) | (height<<24)
end
function display.copy(x,y,width,height,dx,dy)
  return console(7,rect(x,y,width,height),(dx&255)|((dy&255)<<8))==1
end
function display.fill(x,y,width,height,s)
  return console(6,rect(x,y,width,height),utf8.codepoint(s))==1
end
function display.get(x,y)
  local i=(y-1)*w+x-1
  return utf8.char(console(8,i)),console(15,i),console(16,i)
end
register(gpu,"gpu",display)
register(screen,"screen",{getKeyboards=function() return {keyboard} end})
register(keyboard,"keyboard",{})
unicode={len=utf8.len,char=utf8.char,lower=string.lower,upper=string.upper}
local unicode=unicode
function unicode.sub(s,a,b)
  local n=utf8.len(s)
  a=a<0 and n+a+1 or math.max(a,1)
  b=b and (b<0 and n+b+1 or b) or n
  if a>b or a>n or b<1 then return "" end
  return s:sub(utf8.offset(s,a), (utf8.offset(s,math.min(b,n)+1) or (#s+1))-1)
end
unicode.wlen=unicode.len
unicode.wtrunc=function(s,n) return unicode.sub(s,1,n-1) end
unicode.charWidth=function() return 1 end
unicode.isWide=function() return false end
