-- Power Monitor installer for Selene
local program = [==[
-- Runtime services for the original DC18 Lua controller.
local function dashboard(physical, readFile, writeFile, args, programPath)
  local screen, keyboard = "ioc-screen", "ioc-keyboard"
  local native = type(console_cells)=="function"
  local resolution = native and console(38,1) or 0
  local W,H=resolution>0 and resolution>>16 or 80,resolution>0 and resolution&65535 or 25
  local fg,bg=0xffffff,0
  local frame={}
  local function flushDisplay()
    if not native then return end
    local packets={}
    for cell, record in pairs(frame) do
      packets[#packets+1]=record
      if #packets==1000 then
        assert(console_cells(table.concat(packets)),"Console batch rejected")
        packets={}
      end
    end
    if #packets>0 then assert(console_cells(table.concat(packets)),"Console batch rejected") end
    frame={}
  end
  local function setCell(cell, glyph)
    if native then frame[cell]=string.pack(">I2I2I4I4",cell,glyph<=65535 and glyph or 63,fg,bg)
    else console(5,cell,glyph) end
  end
  local cursorX, cursorY = 1, 1
  local terminal = {}
  local function rect(x,y,w,h)
    return (x-1) | ((y-1)<<8) | (w<<16) | (h<<24)
  end
  function terminal.getScreen() return screen end
  function terminal.getResolution() return W,H end
  terminal.maxResolution = terminal.getResolution
  function terminal.bind(address) return address == screen end
  function terminal.setResolution(w,h) return w==W and h==H end
  function terminal.getForeground() return fg end
  function terminal.getBackground() return bg end
  function terminal.setForeground(value)
    local old=fg; fg=value
    if not native and fg~=old then console(14,fg,bg) end
    return old
  end
  function terminal.setBackground(value)
    local old=bg; bg=value
    if not native and bg~=old then console(14,fg,bg) end
    return old
  end
  function terminal.set(x,y,value)
    if y<1 or y>H then return false end
    for _,cp in utf8.codes(value) do
      if x>=1 and x<=W then setCell((y-1)*W+x-1,cp) end
      x=x+1
    end
    return true
  end
  function terminal.fill(x,y,w,h,value)
    local x2,y2=math.min(W,x+w-1),math.min(H,y+h-1)
    x,y=math.max(1,x),math.max(1,y)
    if x2<x or y2<y then return false end
    local glyph=utf8.codepoint(value)
    if native then
      for cy=y,y2 do for cx=x,x2 do setCell((cy-1)*W+cx-1,glyph) end end
      return true
    end
    return console(6,rect(x,y,x2-x+1,y2-y+1),glyph)==1
  end
  local term = {
    gpu=function() return terminal end,
    clear=function()
      terminal.fill(1,1,W,H," ")
      cursorX,cursorY=1,1
    end,
    setCursor=function(x,y) cursorX,cursorY=x,y end,
  }
  local function printLine(...)
    if cursorY>H then
      flushDisplay()
      console(7,rect(1,2,W,H-1),0xff00)
      terminal.fill(1,H,W,1," ")
      cursorY=H
    end
    local out={}
    for i=1,select("#",...) do out[i]=tostring(select(i,...)) end
    terminal.set(cursorX,cursorY,table.concat(out,"  "))
    cursorX,cursorY=1,cursorY+1
  end

  local function getSignal()
    local code = console(17,0)
    if code & 0x10000000 ~= 0 then
      local kind=({"touch","drag","drop","scroll"})[(code>>16&3)+1]
      local button=code>>18&7
      if kind=="scroll" then button=button==0 and -1 or 1 end
      return kind,screen,code&127,code>>7&63,button,"player"
    elseif code & 0x40000000 ~= 0 then
      if code & 0x20000000 ~= 0 then return "key_up",keyboard,code&65535,(code>>16)&255,"player" end
      return "key_down",keyboard,code&65535,(code>>16)&255,"player"
    elseif code==3 or code==4 then
      return "interrupted"
    elseif code>0x10000 then
      for _=1,code-0x10000 do console(2) end
    elseif code>0 then
      return "key_down",keyboard,code,({[2]=203,[6]=205,[14]=208,[16]=200,[10]=28,[9]=15})[code] or 0,"player"
    end
  end
  local function pull(timeout, filter)
    flushDisplay()
    if timeout==0 then
      local signal=table.pack(getSignal())
      if not filter or signal[1]==filter then return table.unpack(signal,1,signal.n) end
      return
    end
    local deadline=uptime()+(timeout or math.huge)
    repeat
      local signal=table.pack(getSignal())
      if signal[1] and (not filter or signal[1]==filter) then return table.unpack(signal,1,signal.n) end
      console(20)
    until uptime()>=deadline
  end
  local function truncate(text, limit)
    if limit<=0 then return "" end
    local offset=utf8.offset(text,limit)
    return offset and text:sub(1,offset-1) or text
  end
  local function serialize(value)
    if type(value)=="table" then
      local result={}
      for key, child in pairs(value) do
        result[#result+1]="["..serialize(key).."]="..serialize(child)
      end
      return "{"..table.concat(result,",").."}"
    elseif type(value)=="string" then return string.format("%q",value)
    elseif type(value)=="number" or type(value)=="boolean" then return tostring(value) end
    error("Unsupported cache value")
  end
  local function unicodeSub(text, first, last)
    local size=utf8.len(text)
    if first<0 then first=size+first+1 end
    if not last then last=size elseif last<0 then last=size+last+1 end
    first,last=math.max(first,1),math.min(last,size)
    if last<first then return "" end
    return text:sub(utf8.offset(text,first),utf8.offset(text,last+1)-1)
  end
  local components=setmetatable({}, {__index=function(_,kind)
    local address=physical.list(kind,true)()
    return address and physical.proxy(address)
  end})
  components.list=physical.list
  components.proxy=physical.proxy
  components.invoke=physical.invoke
  function components.get(prefix, kind)
    local found
    for address in physical.list(kind,true) do
      if address:sub(1,#prefix)==prefix then
        if found then return nil,"Ambiguous component address" end
        found=address
      end
    end
    return found
  end
  function components.isAvailable(kind) return physical.list(kind,true)()~=nil end
  local modules={
    component=components,
    term=term,
    event={pull=pull},
    computer={pullSignal=pull,uptime=uptime,flushDisplay=flushDisplay,controlBarrier=function() console(20) end},
    unicode={wlen=utf8.len,wtrunc=truncate,sub=unicodeSub,char=utf8.char},
    filesystem={exists=function(path) return readFile(path)~=nil end},
    serialization={serialize=serialize,unserialize=function(text)
      return assert(load("return "..text,"=gate cache","t",{}))()
    end},
  }
  local function file(path, mode)
    if mode=="r" then
      local data=readFile(path)
      if not data then return nil,"File not found" end
      return {
        read=function() return data end,
        lines=function()
          local offset=1
          return function()
            if offset>#data then return end
            local ending=data:find("\n",offset,true)
            local value=data:sub(offset,ending and ending-1 or -1)
            offset=ending and ending+1 or #data+1
            return value
          end
        end,
        close=function() return true end,
      }
    end
    if mode~="w" and mode~="a" then return nil,"Unsupported mode" end
    local existing=mode=="a" and (readFile(path) or "") or ""
    local items, first, last, size = {[1]=existing}, 1, 1, #existing
    local rollingLog = path == "/home/dc18_log.txt"
    local limit = rollingLog and 8192 or 262144
    local savedAt, dirty = uptime(), false
    local function save(force)
      if not dirty then return true end
      local now=uptime()
      if rollingLog and not force and now-savedAt < 60 then return true end
      local ok, result, reason = pcall(writeFile,path,table.concat(items,"",first,last))
      savedAt=now
      if not ok or result==false or reason then return nil, tostring(reason or result) end
      dirty=false
      return true
    end
    return {
      write=function(_,text)
        if #text>limit or (not rollingLog and size+#text>limit) then return nil,"File limit exceeded" end
        while size+#text>limit do
          size=size-#items[first]; items[first]=nil; first=first+1
        end
        last=last+1; items[last]=text; size=size+#text
        if first>256 then
          items=table.move(items,first,last,1,{})
          last=last-first+1; first=1
        end
        dirty=true
        return true
      end,
      flush=function() return save(false) end,
      setvbuf=function() return true end,
      close=function() return save(true) end,
    }
  end
  local env=setmetatable({
    require=function(name) return assert(modules[name],"Unsupported OC module: "..name) end,
    io={open=file,stderr={write=function(_,text) printLine(text) end}},
    os=setmetatable({sleep=function(seconds) pull(seconds,"") end},{__index=os}),
    print=printLine,
  },{__index=_G})
  env._G=env
  env.dofile=function(path)
    return assert(load(assert(readFile(path),"Missing "..path),"@"..path,"t",env))()
  end
  console(18,1)
  console(12,-1)
  console(14,fg,bg)
  term.clear()
  local path=programPath or "/home/dc18.lua"
  local program=assert(readFile(path),"Missing "..path)
  local ok,result=pcall(assert(load(program,"@"..path,"t",env)),table.unpack(args))
  if native then console(38,0) end
  if not ok then error(result,0) end
  return result
end

local sources = {
  ["/home/power-monitor.lua"] = [=[
-- OpenComputers 1.12.2 storage and RF flow monitor.
-- Run power-monitor --help for device labels, Debug Card reads and GPU selection.
local component = require("component")
local computer = require("computer")
local event = require("event")
local unicode = require("unicode")
local term = require("term")

local labels, groups, locations, overloaded, adapters = {}, {}, {}, {}, {}
local adapterLocations = {}
local gpuAddress, screenAddress
local joulesPerRF = 2.5
local function coordinates(value)
  local x,y,z,dim=value:match("^(-?%d+),(-?%d+),(-?%d+),(-?%d+)$")
  if not x then x,y,z=value:match("^(-?%d+),(-?%d+),(-?%d+)$") end
  assert(x,"Expected X,Y,Z[,DIM]")
  return {x=tonumber(x),y=tonumber(y),z=tonumber(z),dim=tonumber(dim)}
end
for _,arg in ipairs({...}) do
  local key,value=arg:match("^%-%-([%w%-]+)=(.+)$")
  if key=="gpu" then gpuAddress=value
  elseif key=="screen" then screenAddress=value
  elseif key=="joules-per-rf" then
    joulesPerRF=assert(tonumber(value),"Expected a numeric Joules/RF ratio")
    assert(joulesPerRF>0,"Joules/RF must be positive")
  elseif key=="overloaded" then overloaded[value]=true
  elseif key=="adapter" then adapters[#adapters+1]=coordinates(value)
  elseif key=="tile" then
    local addr,position=value:match("^([^,]+),(.+)$")
    assert(addr,"Use --tile=ADDRESS,X,Y,Z[,DIM]")
    locations[addr]=coordinates(position)
  elseif key=="name" or key=="group" then
    local addr,label=value:match("^([^,]+),(.+)$")
    assert(addr,"Use --"..key.."=ADDRESS,VALUE")
    local target=key=="name" and labels or groups
    target[addr]=label
  else
    print([[Power Monitor
  Run without arguments to discover attached devices and select a display.
  --gpu=ADDRESS              Draw on this GPU (defaults to the terminal GPU)
  --screen=ADDRESS           Bind the selected GPU to this screen
  --adapter=X,Y,Z[,DIM]      Identify devices on all six faces using a Debug Card
  --tile=ADDRESS,X,Y,Z[,DIM]  Identify a block and read Overloaded's raw NBT
  --overloaded=ADDRESS       Identify an Overloaded capacitor without NBT
  --name=ADDRESS,LABEL       Name a generic device
  --group=ADDRESS,KEY        Count shared storage only once in totals
  --joules-per-rf=2.5        Mekanism Joules per RF for native cube readings
  Addresses can be unique prefixes. Use the analyzer to find them.
  Click a device, then use the settings sidebar. Left/Right pages.
  Q or Ctrl+C exits.]])
    return
  end
end

local function lookup(options,address)
  if options[address]~=nil then return options[address] end
  local best,value=0,nil
  for prefix,v in pairs(options) do
    if #prefix>best and address:sub(1,#prefix)==prefix then best,value=#prefix,v end
  end
  return value
end

local labelPath="/home/power-monitor.names"
local savedLabels={}
local function loadLabels()
  local file=io.open(labelPath,"r")
  if not file then return end
  for line in file:lines() do
    local key,label=line:match("^([^\t]+)\t(.*)$")
    if key then savedLabels[key]=label~="" and label or nil end
  end
  file:close()
end

local function saveLabel(key,text)
  local label=text:match("^%s*(.-)%s*$")
  local file,err=io.open(labelPath,"a")
  if not file then return nil,err end
  file:setvbuf("no")
  local written,writeError=file:write(key.."\t"..label.."\n")
  local _,closeError=file:close()
  if not written or closeError then return nil,writeError or closeError end
  savedLabels[key]=label~="" and label or nil
  return true
end

local function wideDelta(current, previous)
  if #current < #previous or (#current==#previous and current<previous) then
    return -wideDelta(previous,current)
  end
  local digits,borrow={},0
  for i=0,#current-1 do
    local a=current:byte(#current-i)-48
    local b=(previous:byte(#previous-i>0 and #previous-i or #previous+1) or 48)-48
    local digit=a-b-borrow
    borrow=digit<0 and 1 or 0
    digits[#digits+1]=string.char(48+digit%10)
  end
  return tonumber(table.concat(digits):reverse())
end

local function invoke(proxy,method,...)
  local ok,value=pcall(function(...)
    local fn=proxy and proxy[method]
    if fn then return fn(...) end
  end,...)
  if ok then return value end
end

local function finite(value)
  return type(value)=="number" and value==value and math.abs(value)<math.huge
end

local function nbtValue(tag)
  if type(tag)=="table" and tag.type~=nil then return tag.value end
  return tag
end

local function tileNBT(loc)
  if not loc or not component.isAvailable("debug") then return end
  local debugCard=component.debug
  local world=loc.dim and invoke(debugCard,"getWorld",loc.dim) or
    (not loc.dim and invoke(debugCard,"getWorld"))
  local data=nbtValue(invoke(world,"getTileNBT",loc.x,loc.y,loc.z))
  if type(data)=="table" then return data end
end

local directions={{0,-1,0},{0,1,0},{0,0,-1},{0,0,1},{-1,0,0},{1,0,0}}
local function indexAdapter(data,loc,found)
  local faces=data and nbtValue(data["oc:adapter.blocks"])
  if type(faces)~="table" then return end
  for index,d in ipairs(directions) do
    local face=nbtValue(faces[index])
    local saved=type(face)=="table" and nbtValue(face.data)
    local node=type(saved)=="table" and nbtValue(saved.node)
    local addr=type(saved)=="table" and nbtValue(saved.address)
    if type(addr)~="string" and type(node)=="table" then addr=nbtValue(node.address) end
    if type(addr)=="string" and addr~="" then
      found[addr]={x=loc.x+d[1],y=loc.y+d[2],z=loc.z+d[3],dim=loc.dim}
    end
  end
end

local function refreshAdapters()
  for _,loc in ipairs(adapters) do
    indexAdapter(tileNBT(loc),loc,adapterLocations)
  end
end

local discovery
local function startDiscovery()
  discovery=nil
  adapterLocations={}
  if not component.isAvailable("debug") then return end
  local card=component.debug
  local x,y,z=invoke(card,"getX"),invoke(card,"getY"),invoke(card,"getZ")
  local world=invoke(card,"getWorld")
  if not world or not finite(x) or not finite(y) or not finite(z) then return end
  x,y,z=math.floor(x),math.floor(y),math.floor(z)
  discovery={world=world,queue={{x=x,y=y,z=z}},seen={[x..":"..y..":"..z]=true},head=1,tail=1}
end

local function discoverAdapters()
  local d=discovery
  if not d then return end
  -- Follow the physical OC cable tree in small batches. Match discovered faces
  -- by component address so adjacent but unrelated devices are never counted.
  for _=1,18 do
    if d.head>d.tail or d.head>2048 then discovery=nil; return end
    local loc=d.queue[d.head]
    d.queue[d.head]=nil
    local root=d.head==1
    d.head=d.head+1
    local data=nbtValue(invoke(d.world,"getTileNBT",loc.x,loc.y,loc.z))
    if type(data)~="table" then data={} end
    indexAdapter(data,loc,adapterLocations)
    local id=tostring(nbtValue(data.id) or ""):lower()
    if root or id:sub(1,3)=="oc:" or data["oc:adapter.blocks"] then
      for _,side in ipairs(directions) do
        local x,y,z=loc.x+side[1],loc.y+side[2],loc.z+side[3]
        local key=x..":"..y..":"..z
        if not d.seen[key] then
          d.seen[key]=true
          d.tail=d.tail+1
          d.queue[d.tail]={x=x,y=y,z=z}
        end
      end
    end
  end
end
local names={
  draconic_rf_storage="Draconic Energy Core",
  rftools_powercell="RFTools Power Cell",
  flux_storage="Flux Storage",
  flux_plug="Flux Plug",
  flux_point="Flux Point",
  flux_controller="Flux Controller",
  energy_cube="Mekanism Energy Cube",
  mekanism_energy_cube="Mekanism Energy Cube",
  capacitor_bank="Ender IO Capacitor Bank",
  enderio_capacitor_bank="Ender IO Capacitor Bank",
  energy_cell="Thermal Energy Cell",
}

local function tileName(id)
  if id:find("overloaded",1,true) and id:find("capacitor",1,true) then return "Overloaded Infinity Capacitor" end
  if id:find("enderio",1,true) and id:find("capacitor",1,true) then return "Ender IO Capacitor Bank" end
  if id:find("thermalexpansion",1,true) and id:find("cell",1,true) then return "Thermal Energy Cell" end
  if id:find("mekanism",1,true) and id:find("energycube",1,true) then return "Mekanism Energy Cube" end
  if id:find("rftools",1,true) and id:find("powercell",1,true) then return "RFTools Power Cell" end
  if id:find("fluxnetworks",1,true) and id:find("storage",1,true) then return "Flux Storage" end
end

local previous={}
local adapterRefreshAt=0
local intMax=2147483647
local longMax=math.maxinteger or 9223372036854775807
local function sample(address,kind,proxy,now)
  local loc=lookup(locations,address) or adapterLocations[address]
  local data=tileNBT(loc)
  local energyUptime=computer.uptime()
  local id=data and tostring(nbtValue(data.id) or ""):lower() or ""
  local name=tileName(id) or names[kind]
  if kind:lower():gsub("_","")=="energycube" then name="Mekanism Energy Cube" end
  local isOverloaded=lookup(overloaded,address) or name=="Overloaded Infinity Capacitor"
  local flux=not isOverloaded and invoke(proxy,"getFluxInfo")
  local stored,capacity,net,input,output,source
  local bank, exactStored
  if kind=="leviathan_capacitor" then bank=invoke(proxy,"getBankEnergy") end
  if type(bank)=="table" then
    exactStored=tostring(bank.stored)
    stored,capacity=tonumber(exactStored),tonumber(bank.capacity)
    name,source="Leviathan Capacitor Bank","LE wide RF"
  elseif isOverloaded then
    name="Overloaded Infinity Capacitor"
    local energy=data and nbtValue(data.Energy)
    local exact=type(energy)=="table" and nbtValue(energy.Count)
    if finite(exact) then
      stored,capacity,source=exact,longMax,"Hyper Energy"
    else
      local scaled=invoke(proxy,"getEnergyStored")
      local maxScaled=invoke(proxy,"getMaxEnergyStored")
      if finite(scaled) and maxScaled==intMax then
        stored,capacity,source=scaled*(longMax/intMax),longMax,"Scaled FE minimum"
      end
    end
  elseif type(flux)=="table" and finite(flux.energyStored) and finite(flux.maxStorage) then
    energyUptime=computer.uptime()
    stored,capacity,source=flux.energyStored,flux.maxStorage,"Flux API"
    name="Flux Storage"
    if type(flux.customName)=="string" and flux.customName~="" and flux.customName~="Basic Storage" then
      name=name.." / "..flux.customName
    end
  else
    stored=invoke(proxy,"getEnergyStored")
    energyUptime=computer.uptime()
    capacity=invoke(proxy,"getMaxEnergyStored")
    if not finite(stored) or not finite(capacity) then
      stored=invoke(proxy,"getEnergy")
      energyUptime=computer.uptime()
      capacity=invoke(proxy,"getMaxEnergy")
      if (kind:lower():find("cube",1,true) or name=="Mekanism Energy Cube") and finite(stored) and finite(capacity) then
        stored,capacity=stored/joulesPerRF,capacity/joulesPerRF
        name,source="Mekanism Energy Cube","Converted from J"
      elseif kind~="rftools_powercell" then
        -- Other getEnergy pairs can report EU or Joules without declaring units.
        stored,capacity=nil,nil
      end
    end
    if kind=="rftools_powercell" then
      input,output=invoke(proxy,"getTotalInserted"),invoke(proxy,"getTotalExtracted")
    end
    net=invoke(proxy,"getTransferPerTick")
  end
  if not finite(stored) or not finite(capacity) or capacity<=0 or stored<0 then return end
  if not name and (kind=="energy_device" or kind=="energy_storage") and capacity==intMax then
    source="Unidentified FE counter"
  end
  now=computer.uptime()
  local last=previous[address]
  local ticks=last and (now-last.time)*20 or 0
  local incoming,outgoing,followNet,flowWindow
  if ticks>0 and last.capacity==capacity and last.source==source then
    if finite(input) and finite(output) and finite(last.input) and finite(last.output)
        and input>=last.input and output>=last.output then
      incoming,outgoing=(input-last.input)/ticks,(output-last.output)/ticks
      net=incoming-outgoing
      followNet,flowWindow=net,ticks/20
    elseif source~="Scaled FE minimum" and source~="Unidentified FE counter" then
      local change=exactStored and last.exactStored and wideDelta(exactStored,last.exactStored)
        or stored-last.stored
      followNet,flowWindow=change/ticks,ticks/20
      if not finite(net) then net=followNet end
    end
  end
  return {
    address=address,kind=kind,labelKey=address,name=savedLabels[address] or lookup(labels,address) or name or
      ((kind=="energy_device" or kind=="energy_storage") and "Forge Energy storage" or kind:gsub("_"," ")),
    stored=stored,capacity=capacity,net=finite(net) and net or nil,
    incoming=incoming,outgoing=outgoing,input=input,output=output,time=now,source=source,exactStored=exactStored,
    followNet=followNet,flowWindow=flowWindow,energyTick=math.floor(energyUptime*20+0.5),
    group=lookup(groups,address) or (type(bank)=="table" and bank.bank) or (loc and table.concat({loc.dim or "local",loc.x,loc.y,loc.z},":")) or address,
  }
end

-- Match the server tick without discarding a sample due to float rounding.
local followSampleInterval=0.999/20

local function scan(now)
  if #adapters>0 and now>=adapterRefreshAt then
    refreshAdapters()
    adapterRefreshAt=now+5
  end
  local rows,networks,nextPrevious={},{},{}
  local totals={stored=0.0,capacity=0.0,net=0.0,count=0,rates=0}
  local seen={}
  local devices={}
  for address,kind in component.list() do
    if names[kind] or kind=="leviathan_capacitor" or kind=="energy_storage"
        or kind=="energy_device" or kind=="extended_rf_storage"
        or kind:lower():find("cube",1,true) or lookup(locations,address) or adapterLocations[address]
        or lookup(overloaded,address) or lookup(labels,address) then
      devices[#devices+1]={address=address,kind=kind}
    end
  end
  table.sort(devices,function(a,b) return a.address<b.address end)
  for _,device in ipairs(devices) do
    local address,kind=device.address,device.kind
    local ok,proxy=pcall(component.proxy,address)
    if ok and proxy then
      local row=previous[address]
      if address~=savedLabels["@source"] or not row or computer.uptime()-row.time>=followSampleInterval then
        row=sample(address,kind,proxy,now)
      end
      if row then
        rows[#rows+1]=row
        nextPrevious[address]=row
        if not seen[row.group] then
          seen[row.group]=true
          totals.stored,totals.capacity=totals.stored+row.stored,totals.capacity+row.capacity
          totals.count=totals.count+1
          if row.net then totals.net,totals.rates=totals.net+row.net,totals.rates+1 end
          if row.source=="Scaled FE minimum" then totals.approx=true end
        end
      end
      if kind:match("^flux_") then
        local network,flow=invoke(proxy,"getNetworkInfo"),invoke(proxy,"getEnergyInfo")
        if type(network)=="table" and network.id~=nil and type(flow)=="table"
            and finite(flow.energyInput) and finite(flow.energyOutput) then
          local key=tostring(network.id)
          local labelKey="flux:"..key
          networks[key]={name=savedLabels[labelKey] or ("Flux network / "..tostring(network.name or key)),
            address=address,labelKey=labelKey,incoming=flow.energyInput,outgoing=flow.energyOutput,
            net=flow.energyInput-flow.energyOutput,time=computer.uptime(),
            followNet=flow.energyInput-flow.energyOutput,
            flowWindow=finite(network.averageTick) and network.averageTick>0 and network.averageTick/20 or nil}
        end
      end
    end
  end
  previous=nextPrevious
  for _,row in pairs(networks) do rows[#rows+1]=row end
  table.sort(rows,function(a,b)
    if a.name==b.name then return a.address<b.address end
    return a.name<b.name
  end)
  return rows,totals
end

local function chooseGPU()
  if gpuAddress then return component.proxy(assert(component.get(gpuAddress,"gpu"))) end
  local primary=term.gpu() or component.gpu
  local primaryScreen=invoke(primary,"getScreen")
  local used={}
  if primaryScreen then used[primaryScreen]=true end
  local spare
  for address in component.list("gpu",true) do
    if not primary or address~=primary.address then
      local ok,card=pcall(component.proxy,address)
      if ok and card then
        local screen=invoke(card,"getScreen")
        if screen and screen~=primaryScreen and not screenAddress then return card end
        if screen then used[screen]=true else spare=spare or card end
      end
    end
  end
  if spare and not screenAddress then
    for screen in component.list("screen",true) do
      if not used[screen] then screenAddress=screen; return spare end
    end
  end
  return spare and screenAddress and spare or primary
end

local gpu=assert(chooseGPU(),"No GPU available")
local oldScreen=gpu.getScreen()
local oldW,oldH,oldFg,oldBg,oldFgPalette,oldBgPalette
if oldScreen then
  oldW,oldH=gpu.getResolution()
  oldFg,oldFgPalette=gpu.getForeground()
  oldBg,oldBgPalette=gpu.getBackground()
end

local palette={bg=0x0C111B,panel=0x141D2B,text=0xE0E9F5,muted=0x9AAFC6,
  accent=0x6DDCC3,negative=0xFF9C9C,track=0x253349}
local barColors={
  {name="Mint",value=0x6DDCC3},{name="Blue",value=0x72AEFF},
  {name="Violet",value=0xBEA0FF},{name="Amber",value=0xFFCC74},
  {name="Rose",value=0xFF9CB5},{name="White",value=0xE0E9F5},
}
local function customBarColor(text)
  local hex=text:match("^#?(%x%x%x%x%x%x)$")
  return hex and tostring(tonumber(hex,16))
end
local units={"","k","M","G","T","P","E","Z","Y","R","Q"}
local function amount(value,rate)
  if not finite(value) then return "-" end
  local v,i=value+0.0,1
  while math.abs(v)>=999.95 and i<#units do v,i=v/1000,i+1 end
  return string.format("%.1f %sRF%s",v,units[i],rate and "/t" or "")
end

local function barText(width,fraction)
  fraction=math.max(0,math.min(1,fraction))
  local percent=fraction*100
  local format="%.1f%%"
  if percent>0 and percent<0.1 then
    local decimals=math.ceil(-math.log(percent,10))+1
    format=decimals<=8 and ("%."..decimals.."f%%") or "%.1e%%"
  end
  local label=" "..string.format(format,percent).." "
  if #label>=width then return label end
  local left=math.floor((width-#label)/2)
  local right=width-left-#label
  local filled=math.floor(width*fraction+0.5)
  local leftFill=math.min(filled,left)
  local rightFill=math.min(right,math.max(0,filled-left-#label))
  return string.rep("█",leftFill)..string.rep("░",left-leftFill)..label
    ..string.rep("█",rightFill)..string.rep("░",right-rightFill)
end

local function fit(text,width)
  if width<=0 then return "" end
  if unicode.wlen(text)>width then text=unicode.wtrunc(text,width).."…" end
  return text..string.rep(" ",math.max(0,width-unicode.wlen(text)))
end

local followPort=24717
local monitorModem,ownsFollowPort,lastReply
local function openFollowPort()
  if monitorModem then return end
  local cards={}
  for address in component.list("modem",true) do
    local ok,modem=pcall(component.proxy,address)
    if ok and modem then
      if invoke(modem,"isWireless") then table.insert(cards,1,modem)
      else table.insert(cards,modem) end
    end
  end
  for _,modem in ipairs(cards) do
    local alreadyOpen=invoke(modem,"isOpen",followPort)
    if alreadyOpen or invoke(modem,"open",followPort) then
      monitorModem,ownsFollowPort=modem,not alreadyOpen
      return
    end
  end
end

local requestBaseline
local function replyToFollow(ev,rows,now,refreshSource)
  local version=ev[6]
  if not monitorModem or ev[2]~=monitorModem.address or ev[4]~=followPort
      or (version~="redux-power/request/1" and version~="redux-power/request/2" and version~="redux-power/request/4")
      or type(ev[7])~="string" or #ev[7]>128 then return end
  local key=savedLabels["@source"]
  if not key then return end
  for _,item in ipairs(rows) do
    if item.labelKey==key then
      if version=="redux-power/request/4" then
        if not refreshSource or not item.kind then return end
        local ok,proxy=pcall(component.proxy,item.address)
        if not ok or not proxy then return end
        local current=sample(item.address,item.kind,proxy,now)
        if not current or current.source=="Scaled FE minimum"
            or current.source=="Unidentified FE counter" then return end
        local before=requestBaseline
        if before and before.sender==ev[3] and before.row.address==item.address
            and before.row.capacity==current.capacity and before.row.source==current.source then
          local first,last=before.row.energyTick,current.energyTick
          if last==first then return end
          if last>first and last-first<=60 then
            local sent=invoke(monitorModem,"send",ev[3],followPort,"redux-power/sample/4",ev[7],
              key,current.name,first,last,before.row.stored,current.stored)
            if sent then lastReply=computer.uptime() end
          end
        end
        requestBaseline={sender=ev[3],row=current}
        return
      end
      local latest=item.kind and previous[item.address] or item
      if refreshSource and item.kind and now-latest.time>=followSampleInterval then
        local ok,proxy=pcall(component.proxy,item.address)
        if not ok or not proxy then return end
        latest=sample(item.address,item.kind,proxy,now)
        if not latest then return end
        previous[item.address]=latest
        now=computer.uptime()
      end
      item=latest
      local age=math.max(0,now-item.time)
      if age>2.5 then return end
      local sent
      if version=="redux-power/request/2" then
        if not finite(item.followNet) or not finite(item.flowWindow)
            or item.flowWindow<=0 or item.flowWindow>3 then return end
        sent=invoke(monitorModem,"send",ev[3],followPort,"redux-power/sample/2",ev[7],
          key,item.name,item.followNet,item.flowWindow,age)
      elseif finite(item.net) then
        sent=invoke(monitorModem,"send",ev[3],followPort,"redux-power/sample/1",ev[7],
          key,item.name,item.net,item.stored or 0,item.capacity or 0,age)
      end
      if sent then lastReply=now end
      return
    end
  end
end

local function main()
  if screenAddress then
    assert(gpu.bind(assert(component.get(screenAddress,"screen")),false),"Could not bind screen")
  end
  local screen=gpu.getScreen()
  assert(screen,"Bind the selected GPU to a screen or use --screen=ADDRESS")
  local w,h=gpu.getResolution()
  assert(w>=32 and h>=12,"Use a screen resolution of at least 32x12")
  gpu.setBackground(palette.bg)
  gpu.fill(1,1,w,h," ")
  loadLabels()
  startDiscovery()
  openFollowPort()
  local page,cache=1,{}
  local editing,message,selected,choosingColor
  local rowDevices={}
  local sidebarActions={}
  local rows,total
  local nextScan=0
  local discoveryDirty=false
  local function mainWidth()
    return w-math.min(28,math.max(15,math.floor(w*.23)))-1
  end
  local function paint(x,y,width,text,fg,bg)
    text=fit(text,width)
    local position=x..":"..y
    local key=text.."/"..fg.."/"..bg
    if cache[position]==key then return end
    gpu.setForeground(fg)
    gpu.setBackground(bg)
    if gpu.set(x,y,text) then cache[position]=key end
  end
  local function row(y,text,fg,bg)
    paint(1,y,mainWidth(),text,fg,bg)
  end
  local function setting(key,value)
    local ok,err=saveLabel(key,value)
    if not ok then message="  Could not save: "..tostring(err or "write failed") end
    return ok
  end
  local function drawSidebar(item)
    local main=mainWidth()
    local x,width=main+2,w-main-1
    sidebarActions={}
    local lines={[1]=" Settings",[3]=item and (" "..item.name) or " Select a device"}
    local function action(y,text,run,color)
      if y>=h then return end
      lines[y]=" "..text
      sidebarActions[y]={run=run,color=color or palette.text}
    end
    if item then
      if choosingColor and item.capacity then
        for i,color in ipairs(barColors) do
          action(3+i,color.name,function()
            if setting("@color:"..item.labelKey,tostring(color.value)) then choosingColor=false end
          end,color.value)
        end
        action(10,"Custom hex",function()
          editing={key="@color:"..item.labelKey,text="",color=true}
        end)
        action(11,"Back",function() choosingColor=false end)
      else
        action(5,"Rename",function() editing={key=item.labelKey,text=""} end)
        if item.capacity then action(6,"Bar color",function() choosingColor=true end) end
        local active=savedLabels["@source"]==item.labelKey
        action(7,active and "Clear source" or "Use as source",function()
          if setting("@source",active and "" or item.labelKey) then lastReply=nil end
        end,active and palette.accent or nil)
        if active then
          lines[9]=" Follow source"
          lines[10]=not monitorModem and " No modem"
            or (lastReply and computer.uptime()-lastReply<3 and " Sending to Redux" or " Waiting for Redux")
        end
      end
    end
    for y=1,h do
      local button=sidebarActions[y]
      paint(x,y,width,lines[y] or "",button and button.color or palette.muted,
        (button or y==1) and palette.panel or palette.bg)
      paint(main+1,y,1," ",palette.text,palette.bg)
    end
  end
  local function refresh()
    local perPage=math.max(1,math.floor((h-5)/4))
    local pages=math.max(1,math.ceil(#rows/perPage))
    page=math.min(page,pages)
    row(1,"  Power Monitor",palette.text,palette.panel)
    local overview=""
    if total.count>1 then
      overview="  Combined storage  "..(total.approx and ">= " or "")..amount(total.stored).." / "..amount(total.capacity)
      if total.rates>0 then overview=overview.."   Net  "..amount(total.net,true) end
    elseif total.count==0 and #rows==0 then overview="  No readable storage" end
    row(2,overview,palette.text,palette.bg)
    local status=discovery and "  Identifying wired storage…" or ""
    if not discovery and total.count>0 and not component.isAvailable("debug") then
      status="  Debug Card unavailable for block identification"
    end
    if editing then
      status=(editing.color and "  Hex color: " or "  New name: ")..editing.text.."_"
    end
    if message then status=message end
    row(3,status,editing and palette.accent or palette.muted,palette.bg)
    rowDevices={}
    local selectedItem
    for _,item in ipairs(rows) do
      if item.labelKey==selected then selectedItem=item; break end
    end
    if not selectedItem then choosingColor=false end
    for slot=1,perPage do
      local item=rows[(page-1)*perPage+slot]
      local y=4+(slot-1)*4
      if item then
        for dy=0,3 do rowDevices[y+dy]=item end
        local isSelected=item.labelKey==selected
        row(y,(isSelected and "› " or "  ")..item.name.."  ["..item.address:sub(1,8).."]",
          isSelected and palette.accent or palette.text,palette.panel)
        if item.capacity then
          local details="  Stored  "..(item.source=="Scaled FE minimum" and ">= " or "")
            ..amount(item.stored).." / "..amount(item.capacity)
          if item.source=="Unidentified FE counter" then details="  FE reading  "..tostring(item.stored) end
          row(y+1,details,palette.muted,palette.bg)
        else
          row(y+1,"  In  "..amount(item.incoming,true).."   Out  "..amount(item.outgoing,true),palette.muted,palette.bg)
        end
        local info=item.net and ("  Net  "..amount(item.net,true)) or "  Net  unavailable"
        if item.source=="Unidentified FE counter" or item.source=="Scaled FE minimum" then
          info=info.."   "..item.source
        elseif item.net and item.capacity and not item.incoming then
          info=info.."   (storage change)"
        end
        if item.capacity and item.incoming and item.outgoing and mainWidth()>=65 then
          info=info.."   In "..amount(item.incoming,true).." / Out "..amount(item.outgoing,true)
        end
        row(y+2,info,(item.net or 0)<0 and palette.negative or palette.accent,palette.bg)
        if item.capacity then
          local barColor=tonumber(savedLabels["@color:"..item.labelKey]) or palette.accent
          row(y+3,"  "..barText(mainWidth()-4,item.stored/item.capacity),barColor,palette.bg)
        else
          row(y+3,"",palette.text,palette.bg)
        end
      else
        for dy=0,3 do row(y+dy,"",palette.text,palette.bg) end
      end
    end
    for y=4+perPage*4,h-1 do row(y,"",palette.text,palette.bg) end
    local footer=editing and (editing.color and "  Enter Save   Esc Cancel   #RRGGBB"
      or "  Enter Save   Esc Cancel   Empty resets name")
      or string.format("  ‹   %d/%d   ›      Q Exit",page,pages)
    row(h,footer,palette.muted,palette.panel)
    drawSidebar(selectedItem)
    return pages
  end
  while true do
    local now=computer.uptime()
    if not editing and (not rows or now>=nextScan) then
      if discoveryDirty then
        startDiscovery()
        adapterRefreshAt=0
        discoveryDirty=false
      end
      discoverAdapters()
      rows,total=scan(computer.uptime())
      nextScan=computer.uptime()+(discovery and 0.15 or 1)
    end
    local pages=refresh()
    local timeout=not editing and math.max(0,nextScan-computer.uptime()) or nil
    local ev={event.pull(timeout)}
    if ev[1]=="interrupted" then return end
    if ev[1]=="modem_message" then
      replyToFollow(ev,rows,computer.uptime(),not editing)
    elseif ev[1]=="key_down" then
      local char,code=ev[3],ev[4]
      if editing then
        message=nil
        if code==1 then editing=nil
        elseif code==28 or code==156 then
          local value=editing.color and customBarColor(editing.text) or (not editing.color and editing.text)
          if value then
            local saved,err=saveLabel(editing.key,value)
            if saved then
              if editing.color then choosingColor=false end
              editing=nil
              nextScan=0
            else
              message="  Could not save: "..tostring(err or "write failed")
            end
          else
            message="  Enter six hex digits, e.g. #3FA9F5"
          end
        elseif code==14 then
          if editing.text~="" then editing.text=unicode.sub(editing.text,1,-2) end
        elseif type(char)=="number" and char>=32 and char~=127 and char<=0x10ffff then
          local nextText=editing.text..unicode.char(char)
          if unicode.wlen(nextText)<=48 then editing.text=nextText end
        end
      else
        if char==81 or char==113 then return end
        if code==203 then page=math.max(1,page-1) end
        if code==205 then page=math.min(pages,page+1) end
      end
    elseif ev[1]=="touch" and ev[2]==screen and not editing then
      message=nil
      if ev[3]>mainWidth()+1 then
        local action=sidebarActions[ev[4]]
        if action then action.run() end
      elseif ev[4]==h then
        page=ev[3]<=mainWidth()/2 and math.max(1,page-1) or math.min(pages,page+1)
      elseif ev[3]<=mainWidth() and rowDevices[ev[4]] then
        selected=rowDevices[ev[4]].labelKey
        choosingColor=false
      end
    elseif ev[1]=="screen_resized" and ev[2]==screen then
      w,h=gpu.getResolution()
      assert(w>=32 and h>=12,"Use a screen resolution of at least 32x12")
      cache={}
    elseif ev[1]=="component_added" or ev[1]=="component_removed" then
      nextScan=0
      discoveryDirty=true
      if ev[1]=="component_removed" and monitorModem and ev[2]==monitorModem.address then
        monitorModem,ownsFollowPort,lastReply=nil,nil,nil
      end
      if ev[3]=="modem" then openFollowPort() end
    end
  end
end

local ok,reason=xpcall(main,debug.traceback)
if ownsFollowPort then invoke(monitorModem,"close",followPort) end
if oldScreen then
  if gpu.getScreen()~=oldScreen then pcall(gpu.bind,oldScreen,false) end
  pcall(gpu.setResolution,oldW,oldH)
  pcall(gpu.setForeground,oldFg,oldFgPalette)
  pcall(gpu.setBackground,oldBg,oldBgPalette)
end
if not ok then io.stderr:write(tostring(reason).."\n") end
]=],
}

local function readFile(path)
  if sources[path] then return sources[path] end
  local ok, text=pcall(selene.read,path:gsub("^/home/",""))
  if ok then return text end
end
local function writeFile(path,text) return selene.write(path:gsub("^/home/",""),text) end
local ok, reason = pcall(dashboard,selene.components,readFile,writeFile,{...},"/home/power-monitor.lua")
selene.clear()
if not ok then error(reason,0) end
]==]
local ok, old = pcall(selene.read, "pm.lua")
if not ok or old ~= program then selene.write("pm.lua", program) end
print("Installed Power Monitor. Run: run pm.lua")
