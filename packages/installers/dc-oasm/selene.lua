-- Full DC18 installer for Selene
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
  function terminal.copy(x,y,w,h,dx,dy)
    flushDisplay()
    return console(7,rect(x,y,w,h),(dx&255)|((dy&255)<<8))==1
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
  ["/home/dc18.lua"] = [=[
--[[
  DC18 — Draconic Control Redux with Chaos Reactor Interface support
  Manages up to 10 Draconic Reactors with automatic flux gate allocation.

  Screen 1 (primary GPU): Responsive reactor cards with paging

  Usage:
    dcmaster
    dcmaster -d          (danger mode on all reactors)
    dcmaster --mult=10   (output multiplier for all reactors)
    dcmaster --mirror    (up to four interactive screens, one GPU each)
    dcmaster --mirror=2  (limit to two screens, including the primary)
    dcmaster --meter=ADDRESS  (select the RF buffer used by Follow)

  Requires dc18lib.lua in the same directory or on the OC path.
  The control loop yields without requesting a sleep after each sweep.
  UI refreshes run after gate writes. Field telemetry logging remains at 250 ms.
]]

local component = require("component")
local event     = require("event")
local term      = require("term")
local computer  = require("computer")
local unicode   = require("unicode")

-- OpenOS caches require() results across shell launches. Read the installer
-- copy afresh so stopping and relaunching Redux picks up library changes.
local libraryPath = "/home/dc18lib.lua"
if not require("filesystem").exists(libraryPath) then
  libraryPath = assert(package.searchpath("dc18lib", package.path))
end
local L = dofile(libraryPath)
local clamp, safeDiv = L.clamp, L.safeDiv

--------------------------------------------------------------------------------
-- ARGS
--------------------------------------------------------------------------------

local dangerMode = false
local globalMult = 1
local mirrorLimit = 1
local followMeterAddress
local dc18Stock, dc18Address

for _, arg in ipairs({...}) do
  if arg == "--stock" then
    dc18Stock = true
  elseif arg:sub(1,12) == "--interface=" then
    dc18Address = arg:sub(13)
  elseif arg == "-d" or arg == "--danger" then
    dangerMode = true
  elseif arg == "--mirror" then
    mirrorLimit = 4
  elseif arg:sub(1,9) == "--mirror=" then
    mirrorLimit = clamp(math.floor(tonumber(arg:sub(10)) or 1),1,4)
  elseif arg:sub(1,8) == "--meter=" then
    followMeterAddress = arg:sub(9)
  elseif arg:sub(1,7) == "--mult=" then
    globalMult = tonumber(arg:sub(8)) or 1
  end
end

--------------------------------------------------------------------------------
-- SCREEN / GPU BINDING
-- Bind to the first available GPU+screen pair, leaving all others untouched.
--------------------------------------------------------------------------------

local gpu, boundScreen

do
  -- IMPORTANT:
  -- Use the GPU already owned by the terminal that launched dcmaster.
  -- Do NOT scan through GPUs and bind the first one to the keyboard screen,
  -- because rebinding it can freeze the rear monitor.
  local function findKeyboardScreen()
    for saddr in pairs(component.list("screen")) do
      local ok, s = pcall(component.proxy, saddr)
      if ok and s and s.getKeyboards then
        local okKb, kbs = pcall(function() return s.getKeyboards() end)
        if okKb and kbs and #kbs > 0 then
          return saddr
        end
      end
    end
    return nil
  end

  -- Best case: OpenOS already knows which GPU the current shell is using.
  local okTermGpu, termGpu = pcall(function()
    if term.gpu then return term.gpu() end
    return nil
  end)

  if okTermGpu and termGpu then
    gpu = termGpu
    if gpu.getScreen then
      pcall(function() boundScreen = gpu.getScreen() end)
    end
  end

  -- Fallback: find a GPU already bound to the keyboard screen.
  -- This still avoids rebinding spare/second-monitor GPUs.
  if not gpu then
    local keyboardScreen = findKeyboardScreen()
    if keyboardScreen then
      for addr in pairs(component.list("gpu")) do
        local ok, g = pcall(component.proxy, addr)
        if ok and g and g.getScreen then
          local okScr, scr = pcall(function() return g.getScreen() end)
          if okScr and scr == keyboardScreen then
            gpu = g
            boundScreen = scr
            break
          end
        end
      end
    end
  end

  -- Last resort: use the primary GPU component.
  -- Only bind it if it has no screen yet.
  if not gpu and component.isAvailable("gpu") then
    gpu = component.gpu
    if gpu.getScreen then
      pcall(function() boundScreen = gpu.getScreen() end)
    end

    if not boundScreen then
      local keyboardScreen = findKeyboardScreen()
      if keyboardScreen then
        pcall(function() gpu.bind(keyboardScreen, true) end)
        boundScreen = keyboardScreen
      end
    end
  end
end

if not gpu then error("No GPU found.") end
pcall(function() term.bind(gpu, false) end)

local savedFg = gpu.getForeground()
local savedBg = gpu.getBackground()

local primaryGpu = gpu
local controlScreens = {}
local mirrors = {}
local mirrorWidth, mirrorHeight, savedWidth, savedHeight
if boundScreen then controlScreens[boundScreen] = primaryGpu end

local function orderedComponents(kind)
  local addresses = {}
  for address in pairs(component.list(kind)) do addresses[#addresses+1] = address end
  table.sort(addresses)
  return addresses
end

local function restoreMirrors()
  gpu = primaryGpu
  if savedWidth then pcall(primaryGpu.setResolution,savedWidth,savedHeight) end
  for _,entry in ipairs(mirrors) do
    local card = entry.card
    pcall(card.setResolution,entry.width,entry.height)
    pcall(card.setForeground,entry.fg)
    pcall(card.setBackground,entry.bg)
    pcall(card.fill,1,1,entry.width,entry.height," ")
    controlScreens[entry.screen] = nil
  end
  mirrors = {}
end

local function startMirrors()
  if mirrorLimit==1 or not boundScreen then return 1 end
  local width,height = primaryGpu.getResolution()
  local claimed, freeCards = {[boundScreen]=true}, {}
  local function add(card,screen)
    if #mirrors >= mirrorLimit-1 or claimed[screen] then return end
    claimed[screen] = true
    local ok,w,h = pcall(card.maxResolution)
    if not ok or not w or not h or w<80 or h<25 then return end
    local oldW,oldH = card.getResolution()
    mirrors[#mirrors+1] = {card=card,screen=screen,width=oldW,height=oldH,
      fg=card.getForeground(),bg=card.getBackground()}
    width,height = math.min(width,w),math.min(height,h)
    controlScreens[screen] = card
  end

  -- Keep pre-bound pairs intact and use unbound GPUs for spare screens.
  for _,address in ipairs(orderedComponents("gpu")) do
    if address~=primaryGpu.address then
      local card = component.proxy(address)
      local ok,screen = pcall(card.getScreen)
      if ok and screen then add(card,screen)
      else freeCards[#freeCards+1] = card end
    end
  end
  local free = 1
  for _,screen in ipairs(orderedComponents("screen")) do
    if #mirrors>=mirrorLimit-1 or not freeCards[free] then break end
    if not claimed[screen] then
      local card = freeCards[free]
      local ok,bound = pcall(card.bind,screen,false)
      if ok and bound then
        add(card,screen)
        if controlScreens[screen] then free=free+1 end
      end
    end
  end
  if #mirrors==0 then
    return 1,"no additional GPU/screen pair supports 80x25"
  end
  savedWidth,savedHeight = primaryGpu.getResolution()
  mirrorWidth,mirrorHeight = width,height
  primaryGpu.setResolution(width,height)
  for _,entry in ipairs(mirrors) do entry.card.setResolution(width,height) end

  -- Draw the same operations on every card while keeping one layout and cache.
  local foreground,background = primaryGpu.getForeground(),primaryGpu.getBackground()
  gpu = setmetatable({
    setForeground=function(color)
      foreground=color
      return primaryGpu.setForeground(color)
    end,
    setBackground=function(color)
      background=color
      return primaryGpu.setBackground(color)
    end,
  },{__index=primaryGpu})

  local function mirrorDraw(method,...)
    local result = primaryGpu[method](...)
    for _,entry in ipairs(mirrors) do
      if controlScreens[entry.screen] then
        local ok = pcall(function(...)
          local card = entry.card
          if entry.drawFg~=foreground then card.setForeground(foreground); entry.drawFg=foreground end
          if entry.drawBg~=background then card.setBackground(background); entry.drawBg=background end
          if not card[method](...) then error("mirror write failed") end
        end,...)
        if not ok then controlScreens[entry.screen]=nil end
      end
    end
    return result
  end
  gpu.set=function(...) return mirrorDraw("set",...) end
  gpu.fill=function(...) return mirrorDraw("fill",...) end
  return #mirrors+1
end

local mirrorDisplay = {start=startMirrors}

function mirrorDisplay.accepts(screen)
  return not boundScreen or controlScreens[screen]
end

function mirrorDisplay.resize(screen)
  if not mirrorWidth then return true end
  local card = controlScreens[screen]
  local ok,width,height = pcall(card.getResolution)
  if ok and width==mirrorWidth and height==mirrorHeight then return false end
  local restored,changed = pcall(card.setResolution,mirrorWidth,mirrorHeight)
  if restored and changed then return true end
  if screen==boundScreen then
    restoreMirrors()
    mirrorWidth,mirrorHeight=nil,nil
    return true
  end
  controlScreens[screen]=nil
  return false
end

local MAX_REACTORS   = 10

--------------------------------------------------------------------------------
-- LOGGING
--------------------------------------------------------------------------------

local LOG_FILE  = "/home/dc18_log.txt"
local logHandle = nil
local tickCount = 0

local function openLog()
  logHandle = io.open(LOG_FILE, "w")
  if logHandle then
    logHandle:write(string.format(
      "=== Draconic Control Redux  uptime=%.1fs ===\nControl library: %s\n\n",
      computer.uptime(), libraryPath
    ))
    logHandle:flush()
  end
end

local function logSetup(message)
  if not logHandle then return end
  logHandle:write("Setup: "..message.."\n")
  logHandle:flush()
end

local function logVerbose(r)
  if not logHandle then return end
  local info = r.info
  local c    = r.calc
  if not info then return end
  local satPct   = safeDiv(info.energySaturation,   info.maxEnergySaturation,  0) * 100
  local fieldPct = safeDiv(info.fieldSampleStrength or info.fieldStrength,
    info.fieldSampleCapacity or info.maxFieldStrength, 0) * 100
  local fuelPct  = (1 - safeDiv(info.fuelConversion, info.maxFuelConversion, 0)) * 100
  logHandle:write(string.format(
    "tick=%-6d  R%d  reactor_tick=%s\n"
 .. "  status          = %s\n"
 .. "  temperature     = %.1f C  (target: %.9g C)\n"
 .. "  field           = %.3f %%  (target: %.2f %%)\n"
 .. "  saturation      = %.2f %%  (target: %.2f %%)\n"
 .. "  sat_error       = %.0f RF\n"
 .. "  fuel_remaining  = %.3f %%\n"
 .. "  generation_rate = %.0f RF/t\n"
 .. "  fuel_conv_rate  = %.3f nb/t\n"
 .. "  field_drain     = %.0f RF/t\n"
 .. "  output_needed   = %.0f RF/t\n"
 .. "  input_command   = %.0f RF/t\n"
 .. "  req_input       = %.0f RF/t\n"
 .. "  target_core_sat = %.4f\n"
 .. "  temp_drain_fac  = %.4f\n"
 .. "  conv_lvl        = %.4f\n"
 .. "  min_field       = %.4f\n"
 .. "  out_gate_set    = %.0f RF/t\n"
 .. "  in_gate_set     = %.0f RF/t\n"
 .. "  out_gate_read   = %.0f RF/t\n"
 .. "  in_gate_read    = %.0f RF/t\n\n",
    tickCount, r.idx, tostring(info.fieldSampleTick or "-"),
    info.status,
    info.temperature, r.targetTemp,
    fieldPct, r.targetShield * 100,
    satPct, (c.targetCoreSat or 0) * 100,
    c.satError or 0,
    fuelPct,
    info.generationRate or 0,
    info.fuelConversionRate or 0,
    info.fieldDrainRate or 0,
    c.outputNeeded or 0,
    c.inputCommand or 0,
    c.requiredInput or 0,
    c.targetCoreSat or 0,
    c.tempDrainFactor or 0,
    c.convLVL or 0,
    c.minField or 0,
    r.lastOutGate or 0,
    r.lastInGate  or 0,
    L.rawGetGate(r.output_flux),
    L.rawGetGate(r.input_flux)
  ))
  if c.fieldReserve and info.status=="running" then
    logHandle:write(string.format("  field reserve: %.3f RF, requested %.3f RF, effective %.3f RF\n",
      c.fieldReserve,c.requestedFieldTarget,c.effectiveFieldTarget))
  end
  if info.thermalPhase then
    logHandle:write(string.format("  thermal phase: %.3f of current generation\n",info.thermalPhase))
  end
  if r.shutdownFuel and r.shutdownCooldown then
    logHandle:write(string.format("  shutdown budget: %.3f fuel, cooldown bound %.0f s to passive cooling\n",
      r.shutdownFuel,r.shutdownCooldown))
  end
  if info.fieldTickStart and info.fieldSampleStrength then
    local ending = info.fieldSampleStrength
    local other = ending - (info.fieldTickStart + info.fieldTickCredit - info.fieldTickDrain)
    logHandle:write(string.format(
      "  field tick %.0f: start %.4f, input %.0f in %.0f deliveries, credit %.4f, drain %.4f/%.0f, end %.4f, remainder %.4f RF\n",
      info.fieldSampleTick, info.fieldTickStart, info.fieldTickInputRF, info.fieldTickPackets,
      info.fieldTickCredit, info.fieldTickDrain, info.fieldTickRequestedDrain, ending, other))
    if c.thermalEfficiency then
      logHandle:write(string.format(
        "  control correction: thermal efficiency %.9f, saturation advance %.2f RF\n",
        c.thermalEfficiency, c.saturationAdvance))
      if c.commandDrain then
        logHandle:write(string.format(
          "  field command drain: %.3f RF, change %.3f RF/t\n",
          c.commandDrain, c.commandDrain-info.fieldTickRequestedDrain))
      end
    end
  end
end

--------------------------------------------------------------------------------
-- PALETTE
--------------------------------------------------------------------------------

local C = {
  bg      = 0x0A0E1A,
  panel   = 0x0F1629,
  panel2  = 0x141E35,
  border  = 0x2A3A5C,
  text    = 0xD0D8F0,
  muted   = 0x93A3BE,
  white   = 0xFFFFFF,
  black   = 0x000000,
  blue    = 0x4FC3F7,
  purple  = 0xB39DDB,
  green   = 0x66BB6A,
  yellow  = 0xFFD54F,
  orange  = 0xFF8A65,
  red     = 0xEF5350,
  bar_bg  = 0x1A2540,
}

local BOX = { tl="┌", tr="┐", bl="└", br="┘", h="─", v="│", lt="├", rt="┤" }

--------------------------------------------------------------------------------
-- GPU HELPERS
--------------------------------------------------------------------------------

local function setColor(fg, bg)
  if fg then gpu.setForeground(fg) end
  if bg then gpu.setBackground(bg) end
end

local function writeAt(x, y, s, fg, bg)
  setColor(fg or C.text, bg or C.bg)
  gpu.set(x, y, tostring(s))
end

local function fillAt(x, y, w, h, fg, bg, ch)
  if w <= 0 or h <= 0 then return end
  setColor(fg or C.text, bg or C.bg)
  gpu.fill(x, y, w, h, ch or " ")
end

local function fit(s, w)
  s = tostring(s or "")
  if w <= 0 then return "" end
  local width=unicode.wlen(s)
  if width>w then
    s=unicode.wtrunc(s,w).."…"
    width=unicode.wlen(s)
  end
  return s..string.rep(" ",math.max(0,w-width))
end

local function drawBox(x, y, w, h, title, fg, bg)
  fg = fg or C.border; bg = bg or C.panel
  if w < 3 or h < 2 then return end
  fillAt(x, y, w, h, C.text, bg)
  gpu.setForeground(fg); gpu.setBackground(bg)
  gpu.set(x, y, BOX.tl .. string.rep(BOX.h, w-2) .. BOX.tr)
  if h>2 then
    gpu.fill(x,y+1,1,h-2,BOX.v)
    gpu.fill(x+w-1,y+1,1,h-2,BOX.v)
  end
  gpu.set(x, y+h-1, BOX.bl .. string.rep(BOX.h, w-2) .. BOX.br)
  if title and title ~= "" then writeAt(x+2, y, " "..fit(title,w-6).." ", C.text, bg) end
end

local barGlyphs={"","▏","▎","▍","▌","▋","▊","▉"}
local function drawBar(cache,key,x,y,w,fraction,color)
  if w<1 then return end
  local units=math.floor(clamp(fraction,0,1)*w*8+0.5)
  if fraction>0 then units=math.max(1,units) end
  local signature=tostring(units)..":"..tostring(color)
  if cache[key]==signature then return end
  cache[key]=signature
  local full,partial=math.floor(units/8),units%8
  if units>0 then
    writeAt(x,y,string.rep("█",full)..barGlyphs[partial+1],color,C.bar_bg)
  end
  local occupied=full+(partial>0 and 1 or 0)
  fillAt(x+occupied,y,w-occupied,1,C.bar_bg,C.bar_bg)
end

local function fieldPercent(fraction)
  local percent=fraction*100
  if percent==0 then return "0%" end
  if percent<0.01 then return (string.format("%.8f",percent):gsub("0+$","")).."%" end
  return string.format("%.3f%%",percent)
end

local function tempColor(t)
  t = clamp(tonumber(t) or 0, 0, 25000)
  if t < 6000  then return C.blue   end
  if t < 8500  then return C.yellow end
  if t < 12000 then return C.orange end
  return C.red
end

local function statusColor(s)
  if s == "running"                        then return C.green  end
  if s == "warming_up" or s == "charged"   then return C.yellow end
  if s == "stopping"                       then return C.orange end
  return C.muted
end

--------------------------------------------------------------------------------
-- REACTOR STATE
--------------------------------------------------------------------------------

local function newReactor(idx, reactorProxy, inputProxy, outputProxy, inputAddr, outputAddr)
  return {
    idx=idx, reactor=reactorProxy, input_flux=inputProxy, output_flux=outputProxy,
    input_addr=inputAddr, output_addr=outputAddr,
    targetTemp=8000, targetShield=0.15, outputOffset=0,
    multiplier=globalMult, dangerMode=dangerMode,
    info=nil, calc={}, lastSentOut=0, lastOutGate=0, lastInGate=0,
    etaStopSec=nil, etaEmptySec=nil, error=nil, statusMsg="",
  }
end

--------------------------------------------------------------------------------
-- FLUX GATE HELPERS
--------------------------------------------------------------------------------

local function shortAddr(a)
  a = tostring(a or "none")
  if #a <= 13 then return a end
  return a:sub(1,8).."…"..a:sub(-4)
end

local function collectGates()
  local t = {}
  for addr in pairs(component.list("flux_gate")) do
    local ok, p = pcall(component.proxy, addr)
    if ok and p then t[#t+1]={address=addr,proxy=p} end
  end
  return t
end

local function collectReactors()
  local t = {}
  for addr in pairs(component.list("draconic_reactor")) do
    local ok, p = pcall(component.proxy, addr)
    if ok and p then t[#t+1]={address=addr,proxy=p} end
  end
  return t
end

local W, H

local function ptIn(x, y, bx, by, bw, bh)
  return x >= bx and x < bx+bw and y >= by and y < by+bh
end

--------------------------------------------------------------------------------
-- MANUAL GATE ASSIGNMENT UI
--------------------------------------------------------------------------------

local function adapterGroups(gates,rcomps)
  local groups = {}
  local function groupFor(device)
    local ok,id = pcall(function() return device.proxy.getAdapterId() end)
    if not ok or type(id)~="string" or id=="" then return end
    groups[id] = groups[id] or {reactors={}, gates={}}
    return groups[id]
  end
  for i,device in ipairs(rcomps) do
    local group = groupFor(device)
    if group then table.insert(group.reactors,i) end
  end
  for i,device in ipairs(gates) do
    local group = groupFor(device)
    if group then table.insert(group.gates,i) end
  end
  return groups
end

local function autoAssign(gates,rcomps)
  local pulseFlow, pulseTime = L.WARMUP_INPUT_RF_T, 0.25
  local assignments, inputGates = {}, {}
  local touched, priorOverride, needsZero = {}, {}, {}
  local activeReactor, activeFeed

  local function read(reactor)
    return assert(L.readInfo(reactor.proxy),"reactor telemetry unavailable")
  end

  local function zeroGate(index)
    if not needsZero[index] then return true end
    local gate = gates[index].proxy
    local detail
    for attempt=1,3 do
      local ok,flow = pcall(gate.getFlow)
      if not ok or flow~=0 then
        local called,written,reason = pcall(L.rawSetGate,gate,0)
        detail = not called and written or not written and reason or nil
        ok,flow = pcall(gate.getFlow)
      end
      if ok and flow==0 then
        needsZero[index]=nil
        return true
      end
      detail = detail or (ok and ("flow still reads "..tostring(flow)) or flow)
      if attempt<3 then os.sleep(0.05) end
    end
    return false,detail
  end

  local function setGate(index,flow)
    if flow==0 then
      local zeroed,detail = zeroGate(index)
      assert(zeroed,string.format("gate %d could not be set to zero: %s",index,tostring(detail)))
      return
    end
    touched[index],needsZero[index] = true,true
    local gate = gates[index].proxy
    local written,reason = L.rawSetGate(gate,flow)
    assert(written,string.format("could not write gate %d: %s",index,tostring(reason)))
    local ok,actual = pcall(gate.getFlow)
    assert(ok and actual==flow,string.format("gate %d did not read back %d RF/t: %s",index,flow,tostring(actual)))
  end

  local function pulse(index,observe,duration)
    setGate(index,pulseFlow)
    os.sleep(duration or pulseTime)
    setGate(index,0)
    return observe()
  end

  local function stopProbe()
    if not activeReactor then return end
    pcall(activeReactor.proxy.stopReactor)
    local deadline = computer.uptime()+30
    repeat
      local info = read(activeReactor)
      if info.status=="cold" or info.status=="cooling" then
        activeReactor,activeFeed = nil,nil
        return
      end
      if info.status=="running" or info.status=="warming_up" then
        pcall(activeReactor.proxy.stopReactor)
      end
      os.sleep(0.10)
    until computer.uptime()>=deadline
    error("probe reactor did not finish stopping")
  end

  local ok,result = pcall(function()
    for i,g in ipairs(gates) do
      local readOK,flow = pcall(g.proxy.getFlow)
      assert(readOK and flow==0,string.format(
        "gate #%d [%s] must be at zero before probing (read %s)",i,g.address,tostring(flow)))
      local overrideOK,enabled = pcall(g.proxy.getOverrideEnabled)
      if overrideOK and type(enabled)=="boolean" then priorOverride[i]=enabled end
    end
    for i,r in ipairs(rcomps) do
      local info = read(r)
      assert(info.status=="cold" or info.status=="warming_up","shut down all reactors before probing")
      assignments[i] = {}
    end
    for _,r in ipairs(rcomps) do
      if read(r).status=="cold" then assert(r.proxy.chargeReactor(),"reactor refused to charge") end
    end
    os.sleep(0.15)

    local function probeInput(i,duration)
      local before = {}
      for j,r in ipairs(rcomps) do before[j]=read(r) end
      local found = pulse(i,function()
        local match
        for j,r in ipairs(rcomps) do
          local after = read(r)
          if after.fieldStrength>before[j].fieldStrength
              or after.energySaturation>before[j].energySaturation
              or after.temperature>before[j].temperature then
            assert(not match,"one pulse charged more than one reactor")
            match = j
          end
        end
        return match
      end,duration)
      if found then
        if assignments[found].input then
          assignments[found].input=nil
          error("more than one input gate matched reactor "..found)
        end
        assignments[found].input, inputGates[i] = i,true
        logSetup(string.format("Reactor %d input is gate #%d [%s]",found,i,gates[i].address))
      end
    end

    for i=1,#gates do probeInput(i,pulseTime) end
    for _,entry in ipairs(assignments) do
      if not entry.input then
        logSetup("Retrying unmatched gates with a one-second input pulse")
        for i=1,#gates do
          if not inputGates[i] then probeInput(i,1) end
        end
        break
      end
    end

    for i,r in ipairs(rcomps) do
      local info = read(r)
      assert(assignments[i].input,string.format(
        "No input response from R%d [%s], %s, field %.0f RF",i,r.address,info.status,info.fieldStrength))
    end

    local outputGates = {}
    for _,group in pairs(adapterGroups(gates,rcomps)) do
      if #group.reactors==1 and #group.gates==2 then
        local i = group.reactors[1]
        local first,second = group.gates[1],group.gates[2]
        local input = assignments[i].input
        local output = input==first and second or input==second and first
        if output and not inputGates[output] then
          assignments[i].output = output
          outputGates[output] = true
          logSetup(string.format("Reactor %d output is gate #%d [%s] on the input adapter",
            i,output,gates[output].address))
        end
      end
    end

    local function probeOutput(i,r)
      print("Charging reactor "..i.." to test its output gate...")
      activeFeed = assignments[i].input
      setGate(activeFeed,pulseFlow)
      local deadline = computer.uptime()+60
      repeat
        local info = read(r)
        if info.temperature>=2000 then
          -- Track the reactor before calling activate in case the callback fails.
          activeReactor = r
          local activated = r.proxy.activateReactor()
          if activated then break end
          activeReactor = nil
        end
        assert(computer.uptime()<deadline,"reactor "..i.." did not charge in time")
        os.sleep(0.10)
      until false

      local baselineStart = read(r)
      local baselineTime = computer.uptime()
      os.sleep(pulseTime)
      local baselineEnd = read(r)
      local baselineTicks = baselineStart.fieldSampleTick and baselineEnd.fieldSampleTick
        and baselineEnd.fieldSampleTick-baselineStart.fieldSampleTick
        or (computer.uptime()-baselineTime)*L.MC_TICKS_PER_S
      local naturalGain = safeDiv(baselineEnd.energySaturation-baselineStart.energySaturation,baselineTicks,0)

      for g=1,#gates do
        if not inputGates[g] then
          local before = read(r)
          assert(before.status=="running","probe reactor is no longer running")
          local beforeTime = computer.uptime()
          local after = pulse(g,function() return read(r) end)
          local ticks = before.fieldSampleTick and after.fieldSampleTick
            and after.fieldSampleTick-before.fieldSampleTick
            or (computer.uptime()-beforeTime)*L.MC_TICKS_PER_S
          local gain = after.energySaturation-before.energySaturation
          local measuredDraw = naturalGain*ticks-gain
          local noise = math.max(before.generationRate or 0,after.generationRate or 0,1)
          if gain < 0 or (naturalGain>0 and ticks>0 and measuredDraw>noise) then
            assert(not outputGates[g],"one output gate matched more than one reactor")
            assert(not assignments[i].output,"more than one output gate matched a reactor")
            assignments[i].output = g
            logSetup(string.format("Reactor %d output candidate gate #%d [%s], measured draw %.0f RF",
              i,g,gates[g].address,measuredDraw))
          end
        end
      end
      stopProbe()
      setGate(assignments[i].input,0)
      assert(assignments[i].output,"no output pulse drew RF from reactor "..i)
      outputGates[assignments[i].output] = true
    end
    for i,r in ipairs(rcomps) do
      if not assignments[i].output then probeOutput(i,r) end
    end
    return assignments
  end)

  local cleanupErrors = {}
  local function resetGate(i)
    local zeroed,detail = zeroGate(i)
    if not zeroed then
      cleanupErrors[#cleanupErrors+1] = string.format("#%d [%s]: %s",i,gates[i].address,tostring(detail))
    end
  end
  for i=1,#gates do
    if i~=activeFeed and needsZero[i] then resetGate(i) end
  end
  if activeReactor then
    local stopped,reason = pcall(stopProbe)
    if not stopped then
      error(string.format("Probe shutdown failed: %s. Field feed left enabled on gate %s.",
        tostring(reason),tostring(activeFeed)))
    end
  end
  for i=1,#gates do
    if needsZero[i] then resetGate(i) end
    if touched[i] and not needsZero[i] and priorOverride[i]==false then
      pcall(gates[i].proxy.setOverrideEnabled,false)
    end
  end
  if next(needsZero) then
    error("Could not confirm zero flow after probing: "..table.concat(cleanupErrors,"; "))
  end
  if ok then return result end
  return nil,tostring(result),assignments
end

local function manualAssign(gates, rcomps, setupMessage, detected)
  setColor(C.text, C.bg); gpu.fill(1,1,W,H," ")
  setColor(C.bg, C.blue); gpu.fill(1,1,W,1," ")
  writeAt(2,1," ◈ GATE ASSIGNMENT  —  tap a reactor row then a gate row to assign",C.bg,C.blue)

  local assignment = {}
  for ri=1,#rcomps do
    local verified = detected and detected[ri]
    assignment[ri]={input=verified and verified.input,output=nil}
  end

  local offset = 0
  local lastRow = H-3
  local maxOffset = math.max(0, 3+#rcomps*3+(#gates-1)*2-lastRow)
  local function reactorY(ri) return 2+(ri-1)*3-offset end
  local function gateY(gi) return 3+#rcomps*3+(gi-1)*2-offset end
  local function visible(y) return y >= 2 and y <= lastRow end
  local assigning
  local message = setupMessage or "CHARGE a cold reactor, then PULSE a gate. Scroll for more rows."

  local function pulseGate(gi)
    local before, charging = {}, false
    for ri,rc in ipairs(rcomps) do
      local info = L.readInfo(rc.proxy)
      if not info then return "Pulse blocked: reactor telemetry unavailable." end
      local status = info.status
      if status ~= "cold" and status ~= "warming_up" and status ~= "charged" then
        return string.format("Pulse blocked: R%d is %s.", ri, status)
      end
      if status == "warming_up" or status == "charged" then charging = true end
      before[ri] = info
    end
    if not charging then return "CHARGE a reactor before pulsing an input gate." end

    local gate = gates[gi].proxy
    local gotFlow, previous = pcall(gate.getFlow)
    if not gotFlow or type(previous) ~= "number" then
      return "Pulse blocked: could not read the existing gate setting."
    end
    local flow = math.max(previous, L.WARMUP_INPUT_RF_T)
    if flow == previous then return "Gate is already at or above the pulse setting." end

    fillAt(1,H-2,W,1,C.yellow,C.bg)
    writeAt(2,H-2,fit(string.format("Pulsing gate #%d at %s for 1 second",gi,L.formatRF(flow)),W-2),C.yellow,C.bg)
    local pulsed = pcall(function()
      if not L.rawSetGate(gate,flow) then error("gate write failed") end
      os.sleep(1)
    end)
    if not L.rawSetGate(gate,previous) then
      return string.format("Gate #%d restore failed. Check its setting before continuing.",gi)
    end
    if not pulsed then return string.format("Gate #%d pulse failed or was interrupted.",gi) end

    local changed = {}
    for ri,rc in ipairs(rcomps) do
      local info = L.readInfo(rc.proxy)
      if not info then return string.format("Gate #%d pulsed, but R%d telemetry failed.",gi,ri) end
      local field = info.fieldStrength-before[ri].fieldStrength
      local sat = info.energySaturation-before[ri].energySaturation
      local temp = info.temperature-before[ri].temperature
      if field > 0 or sat > 0 or temp > 0 then
        changed[#changed+1] = string.format("R%d +%.0f field / +%.0f sat / +%.1fC",
          ri,math.max(0,field),math.max(0,sat),math.max(0,temp))
      end
    end
    if #changed == 0 then
      return string.format("Gate #%d: no rise. Check RF, direction and charge state.",gi)
    end
    return string.format("Gate #%d: %s",gi,table.concat(changed," | "))
  end

  local function drawAll()
    fillAt(1,2,W,H-2,C.text,C.bg)
    for ri,rc in ipairs(rcomps) do
      local y=reactorY(ri)
      if visible(y) and visible(y+1) then
        local ok,info=pcall(function() return rc.proxy.getReactorInfo() end)
        local status=ok and info and tostring(info.status) or "?"
        local temp  =ok and info and string.format("%.0fC",   tonumber(info.temperature)   or 0) or "?"
        local field =ok and info and string.format("%.2f%%", (tonumber(info.fieldStrength)  or 0)
                                                            /math.max(1,tonumber(info.maxFieldStrength) or 1)*100) or "?"
        local sat   =ok and info and string.format("%.1f%%", (tonumber(info.energySaturation) or 0)
                                                            /math.max(1,tonumber(info.maxEnergySaturation) or 1)*100) or "?"
        local a=assignment[ri]
        local inStr =a.input  and string.format("Gate #%d",a.input)  or "-- unset --"
        local outStr=a.output and string.format("Gate #%d",a.output) or "-- unset --"
        local rowBg =(assigning and assigning.ri==ri) and C.panel2 or C.panel
        fillAt(1,y,W,2,C.text,rowBg)
        writeAt(2,y,string.format("Reactor %d [%s]  %s  T:%-8s F:%-8s S:%s",
          ri,shortAddr(rc.address),status,temp,field,sat),C.text,rowBg)
        local inBg =(assigning and assigning.ri==ri and assigning.role=="input")  and C.blue or C.border
        local outBg=(assigning and assigning.ri==ri and assigning.role=="output") and C.blue or C.border
        writeAt(4, y+1,fit(" IN: " ..inStr .." ",18),C.text,inBg)
        writeAt(24,y+1,fit(" OUT: "..outStr.." ",19),C.text,outBg)
        if status=="cold" then writeAt(45,y+1,"[ CHARGE ]",C.bg,C.blue) end
      end
    end
    if visible(gateY(1)-1) then writeAt(2,gateY(1)-1,"Gates:",C.muted,C.bg) end
    for gi,g in ipairs(gates) do
      local y=gateY(gi)
      if visible(y) then
        local assignedTo=""
        for ri=1,#rcomps do
          if assignment[ri].input ==gi then assignedTo=string.format(" → R%d IN", ri) end
          if assignment[ri].output==gi then assignedTo=string.format(" → R%d OUT",ri) end
        end
        local flow=L.rawGetGate(g.proxy)
        local gcolor=assignedTo~="" and C.green or C.muted
        writeAt(2,y,fit(string.format("  [Gate #%d]  %s  %-14s %s",
          gi,shortAddr(g.address),L.formatRF(flow),assignedTo),W-14),gcolor,C.bg)
        writeAt(W-12,y,"[ PULSE ]",C.bg,C.purple)
      end
    end
    local allDone=true
    for ri=1,#rcomps do if not assignment[ri].input or not assignment[ri].output then allDone=false end end
    writeAt(2,H-2,fit(message,W-2),C.yellow,C.bg)
    local ins=assigning
      and string.format("Tap a gate row to assign as R%d %s  |  tap elsewhere to cancel",
            assigning.ri,assigning.role:upper())
      or  "A: auto-detect  |  Tap IN or OUT, then a gate  |  CONFIRM when done"
    writeAt(2,H-1,fit(ins,W-24),assigning and C.yellow or C.muted,C.bg)
    writeAt(W-22,H-1,"[ AUTO ]",C.bg,C.blue)
    writeAt(W-12,H-1,"[ CONFIRM ]",allDone and C.bg or C.muted,allDone and C.green or C.border)
  end

  drawAll()
  local done=false
  while not done do
    local ev={event.pull(0.5)}; local name=ev[1]
    if name=="interrupted" then error("Interrupted during gate assignment.") end
    if name=="key_down" and (ev[3]==65 or ev[3]==97) then return nil end
    if name=="scroll" and mirrorDisplay.accepts(ev[2]) then
      offset=clamp(offset-(ev[5] or 0)*3,0,maxOffset)
    elseif name=="touch" and mirrorDisplay.accepts(ev[2]) then
      local x,y=ev[3],ev[4]
      if ptIn(x,y,W-22,H-1,8,1) then return nil end
      if visible(y) then
        for gi=1,#gates do
          if ptIn(x,y,W-12,gateY(gi),9,1) then
            message=pulseGate(gi); goto continue
          end
        end
        for ri,rc in ipairs(rcomps) do
          local ry=reactorY(ri)
          if visible(ry) and ptIn(x,y,45,ry+1,10,1) then
            local info=L.readInfo(rc.proxy)
            if info and info.status=="cold" then
              local ok,charged=pcall(rc.proxy.chargeReactor)
              message=string.format("R%d: %s",ri,ok and charged and "charging. Pulse a gate now." or "charge request refused.")
              goto continue
            end
          end
        end
      end
      local allDone=true
      for ri=1,#rcomps do if not assignment[ri].input or not assignment[ri].output then allDone=false end end
      if allDone and ptIn(x,y,W-12,H-1,11,1) then done=true; break end
      if assigning then
        local tappedGate=nil
        for gi=1,#gates do if visible(y) and ptIn(x,y,1,gateY(gi),W-13,1) then tappedGate=gi end end
        if tappedGate then
          local ri=assigning.ri
          for rj=1,#rcomps do
            if assignment[rj].input ==tappedGate then assignment[rj].input =nil end
            if assignment[rj].output==tappedGate then assignment[rj].output=nil end
          end
          assignment[ri][assigning.role]=tappedGate; assigning=nil
        else assigning=nil end
      else
        for ri=1,#rcomps do
          local ry=reactorY(ri)
          if visible(ry) and visible(y) and ptIn(x,y,4, ry+1,18,1) then assigning={ri=ri,role="input"}  end
          if visible(ry) and visible(y) and ptIn(x,y,24,ry+1,19,1) then assigning={ri=ri,role="output"} end
        end
      end
    end
    ::continue::
    if (name=="touch" or name=="scroll" or name=="screen_resized") and mirrorDisplay.accepts(ev[2]) then
      if name~="screen_resized" or mirrorDisplay.resize(ev[2]) then drawAll() end
    end
  end
  local result={}
  for ri=1,#rcomps do result[ri]={input=assignment[ri].input,output=assignment[ri].output} end
  setColor(C.text,C.bg); gpu.fill(1,1,W,H," ")
  return result
end

--------------------------------------------------------------------------------
-- CONTROL TICK
--------------------------------------------------------------------------------

local FUEL_CUTOFF  = L.FUEL_CUTOFF
local WARMUP_RF_T  = L.WARMUP_INPUT_RF_T
local ETA_ALPHA_S  = 0.04
local ETA_ALPHA_M  = 0.18

local syncMode     = false
local syncTemperature = {}
local follow = {enabled=false,status="Off"}
local efficiency = false
local followPort=24717
local followLink={serial=0}
local MASTER_TEMP_MIN = 2500
local MASTER_TEMP_NORMAL_MAX = 8000
local MASTER_TEMP_ADVANCED_MAX = 20000
local MASTER_TEMP_STEP = 25
local masterTemp   = MASTER_TEMP_NORMAL_MAX
local masterTempCap = dangerMode and MASTER_TEMP_ADVANCED_MAX or MASTER_TEMP_NORMAL_MAX
local masterTracksMax = false
local masterShield = 0.15
local masterFuelTarget
local masterFieldMin = dangerMode and 0.0000001 or 0.01
local masterFieldStep = dangerMode and 0.001 or 0.0025
local setpointEdit
local allReactors  = nil
local safeExitRequested = false

local function masterTemperatureCap(reactors)
  if not dangerMode then return MASTER_TEMP_NORMAL_MAX end

  local lowestConversion
  for _,r in ipairs(reactors) do
    local info = r.info
    if info and info.maxFuelConversion > 0 then
      local converted = clamp(info.fuelConversion / info.maxFuelConversion, 0, 1)
      lowestConversion = math.min(lowestConversion or converted, converted)
    end
  end
  if not lowestConversion then return MASTER_TEMP_NORMAL_MAX end

  -- DE produces its most heat at zero saturation. Find where that heat
  -- balances temperature resistance at the lowest measured fuel conversion.
  local conversion = 1.3 * lowestConversion - 0.3
  local maxHeating = 99^3 + 444.7 + 1000 * conversion
  local minTemp, maxTemp = MASTER_TEMP_MIN, 19800 -- DE clamps the scaled temperature at 99.
  while maxTemp - minTemp > 0.001 do
    local temp = (minTemp + maxTemp) / 2
    local scaledTemp = temp / 200
    local resistance = (1 - conversion) * scaledTemp^4 / (100 - scaledTemp)
    if resistance <= maxHeating then minTemp = temp else maxTemp = temp end
  end
  local cap = math.floor(maxTemp / MASTER_TEMP_STEP) * MASTER_TEMP_STEP
  local scaledCap = cap / 200
  if (1 - conversion) * scaledCap^4 / (100 - scaledCap) > maxHeating then
    cap = cap - MASTER_TEMP_STEP
  end
  return cap
end

local function updateMasterTemperatureCap(reactors)
  if masterTracksMax then
    masterTemp=masterTemperatureCap(reactors)
  else
    masterTemp=math.min(masterTemp,masterTempCap)
  end
  if not syncMode then
    for _,r in ipairs(reactors) do
      if r.tracksMaxTemp then r.targetTemp=masterTemperatureCap({r}) end
    end
  end
end

local function shutdownFuelBudget(info,targetTemp)
  local total=info.maxFuelConversion
  local capacity=info.maxEnergySaturation
  local burn=info.fuelConversionRate/1000000
  local generation=info.generationRate
  if total<=0 or capacity<=0 or burn<=0 or generation<=0 then return nil end

  local saturation=clamp(info.energySaturation/capacity,0,1)
  local conversion=clamp(info.fuelConversion/total,0,1)*1.3-0.3
  local scaledTemp=math.min(info.temperature/200,99)
  local negativeSat=(1-saturation)*99
  local heating=negativeSat^3/(100-negativeSat)+444.7
  local resistance=scaledTemp^4/(100-scaledTemp)
  local rise=(heating-resistance*(1-conversion)+conversion*1000)/1000
  local hot=math.max(2001,info.temperature,targetTemp or info.temperature)+math.max(0,rise)*2+1
  local hotFactor=1+0.0000025*math.max(0,hot-8000)^2
  local factor=1+0.0000025*math.max(0,info.temperature-8000)^2
  local fuelPerRF=burn/(generation*factor)

  -- While generation is at least 2 RF/t, integer saturation keeps at least half of it.
  -- Once below that, the remaining fuel burn is bounded by two RF/t of generation.
  local fillFuel=2*fuelPerRF*hotFactor*math.max(0,capacity-info.energySaturation)
  local drainIntegral=hot-2001+0.0000025*math.max(0,hot-8000)^3/3
  local tailFuelSquared=2*total/1.3*(2*fuelPerRF)*drainIntegral
  local reserve=math.max(1,4*burn)
  local afterFill=math.sqrt(reserve^2+tailFuelSquared)
  local budget=math.min(total,fillFuel+afterFill+4*burn)
  local cooldownTicks=math.max(0,hot-2001)*total/(1.3*reserve)
  return budget,cooldownTicks/L.MC_TICKS_PER_S
end

local function etaSeconds(info, targetConv)
  if not info then return nil end
  local toConsume=math.max(0,targetConv*(info.maxFuelConversion or 0)-(info.fuelConversion or 0))
  local rate=(tonumber(info.fuelConversionRate) or 0)/1e6
  if rate<1e-12 then return nil end
  return toConsume/(rate*L.MC_TICKS_PER_S)
end

-- Enabling override is a separate component call. Keep it out of steady-state
-- writes and re-enable it on the next pass if a write fails.
local overrideReady = {}

local function writeControlGate(gate, value)
  if not overrideReady[gate] then
    if not pcall(gate.setOverrideEnabled, true) then return false end
    overrideReady[gate] = true
  end
  local flow = math.floor(clamp(value, 0, gate.maxFlow or L.MAX_GATE_FLOW) + 0.5) + 0.0
  if pcall(gate.setFlowOverride, flow) then return true end
  overrideReady[gate] = nil
  return false
end

local function nextTemperatureLimit(current,info)
  local charge = info.fieldStrength
  if info.fieldSampleAfterDrain and info.fieldSampleStrength then
    charge = info.fieldSampleStrength
  end
  if charge <= 0 or info.fieldDrainRate <= 0 then return current end

  -- Reserve less of the stored field when it covers less of a tick's drain.
  local drain = info.fieldDrainRate
  local reserveFraction = charge/(charge+drain)
  local extraDrain = charge*reserveFraction
  local aboveBaseline = current-8000
  local drainMultiplier = 1+0.0000025*aboveBaseline^2
  local drainLimitedTemp = 8000+math.sqrt((drainMultiplier*(1+extraDrain/drain)-1)/0.0000025)

  -- The heat equation at zero saturation bounds the core's rise per tick.
  local conversion = 1.3*clamp(safeDiv(info.fuelConversion,info.maxFuelConversion,0),0,1)-0.3
  local scaledTemp = math.min(current/200,99)
  local resistance = scaledTemp^4/(100-scaledTemp)
  local maxRise = (99^3+444.7+1000*conversion-(1-conversion)*resistance)/10000
  return math.max(current,math.min(drainLimitedTemp,current+maxRise))
end

local function temperatureCommand(r,info,sharedLimit,sharedTick,requestedTarget)
  local requested = requestedTarget or r.targetTemp
  if info.status~="running" then
    r.temperatureCommand = nil
    r.temperatureStepTick = nil
    return requested
  end

  local current = math.max(8000,r.temperatureCommand or 8000)
  if requested <= current then
    r.temperatureCommand = requested
    return requested
  end

  local tick = sharedTick or math.floor(computer.uptime()*L.MC_TICKS_PER_S+0.5)
  if tick~=r.temperatureStepTick then
    current = math.min(requested,sharedLimit or nextTemperatureLimit(current,info))
    r.temperatureStepTick = tick
  end
  r.temperatureCommand = current
  return current
end

local function syncedTemperatureCommand(reactors)
  local target=follow.temperature and math.min(follow.temperature,masterTemp) or masterTemp
  syncTemperature.targetTemp = target
  local current = math.max(8000,syncTemperature.temperatureCommand or 8000)
  local limit, runningInfo = target, nil
  local tick = math.floor(computer.uptime()*L.MC_TICKS_PER_S+0.5)
  for _,r in ipairs(reactors) do
    if r.info and r.info.status=="running" and not r.error then
      runningInfo = r.info
      if target>current and tick~=syncTemperature.temperatureStepTick then
        limit = math.min(limit,nextTemperatureLimit(current,r.info))
      end
    end
  end
  if runningInfo then return temperatureCommand(syncTemperature,runningInfo,limit,tick) end
  syncTemperature.temperatureCommand = nil
  syncTemperature.temperatureStepTick = nil
  return math.min(target,8000)
end

local function resetFollowLink()
  if followLink.ownsPort and followLink.modem then
    pcall(followLink.modem.close,followPort)
  end
  followLink.modem,followLink.ownsPort,followLink.token,followLink.sample,followLink.clock=nil,nil,nil,nil,nil
end

local function requestFollowSample(now)
  if not followLink.modem then
    local cards={}
    for _,address in ipairs(orderedComponents("modem")) do
      local ok,modem=pcall(component.proxy,address)
      if ok and modem then
        local checked,wireless=pcall(modem.isWireless)
        if checked and wireless then table.insert(cards,1,modem)
        else table.insert(cards,modem) end
      end
    end
    for _,modem in ipairs(cards) do
      local checked,alreadyOpen=pcall(modem.isOpen,followPort)
      local opened=false
      if checked and not alreadyOpen then
        local called,result=pcall(modem.open,followPort)
        opened=called and result
      end
      if checked and (alreadyOpen or opened) then
        followLink.modem,followLink.ownsPort=modem,not alreadyOpen
        break
      end
    end
  end
  if not followLink.modem then return end
  if followLink.token and now-followLink.requestTime<0.75 then return end
  followLink.serial=followLink.serial+1
  followLink.token=string.format("%s:%.3f:%d",followLink.modem.address,now,followLink.serial)
  followLink.requestTime=now
  local ok,sent=pcall(followLink.modem.broadcast,followPort,"redux-power/request/4",followLink.token)
  if not ok or not sent then resetFollowLink() end
end

local function validRF(value)
  return type(value)=="number" and value==value and math.abs(value)<math.huge
end

local function receiveFollowSample(ev,now)
  if not follow.enabled or not syncMode or followMeterAddress or not followLink.modem
      or ev[2]~=followLink.modem.address or ev[4]~=followPort
      or ev[6]~="redux-power/sample/4" or not followLink.token or ev[7]~=followLink.token
      or now-followLink.requestTime>2.5 then return end
  local sender,key,label,first,last,before,after=ev[3],ev[8],ev[9],ev[10],ev[11],ev[12],ev[13]
  if type(sender)~="string" or type(key)~="string" or #key>128 or type(label)~="string"
      or not validRF(first) or not validRF(last) or first%1~=0 or last%1~=0
      or last<=first or last-first>60
      or not validRF(before) or not validRF(after) or before<0 or after<0 then return end
  local previous=followLink.sample
  if previous and now-previous.time<=3.5
      and (previous.sender~=sender or (previous.key==key and first<previous.remoteLast)) then return end
  local ticks=last-first
  local sentTick=math.floor(followLink.requestTime*L.MC_TICKS_PER_S+0.5)
  local receivedTick=math.floor(now*L.MC_TICKS_PER_S+0.5)
  local clock=followLink.clock
  -- The remote reading happened between our send and receive. Intersect
  -- successive bounds to avoid moving the window with wireless jitter.
  local low,high=sentTick-last,receivedTick-last
  if clock and clock.sender==sender and previous and now-previous.time<=3.5 then
    local intersectionLow,intersectionHigh=math.max(low,clock.low),math.min(high,clock.high)
    if intersectionLow<=intersectionHigh then low,high=intersectionLow,intersectionHigh end
  end
  local offset=math.floor((low+high)/2)
  if clock and clock.sender==sender and clock.offset>=low and clock.offset<=high then
    offset=clock.offset
  end
  followLink.clock={sender=sender,low=low,high=high,offset=offset}
  followLink.sample={sender=sender,key=key,label=label,net=(after-before)/ticks,
    window=ticks/L.MC_TICKS_PER_S,time=now,first=first+offset,last=last+offset,remoteLast=last,stored=after}
  followLink.token=nil
end

local function localFollowSample(now)
  if not follow.meter then
    local candidates=followMeterAddress and {followMeterAddress} or orderedComponents("draconic_rf_storage")
    if not followMeterAddress then
      for _,addr in ipairs(orderedComponents("extended_rf_storage")) do table.insert(candidates,addr) end
    end
    for _,addr in ipairs(candidates) do
      local ok,p=pcall(component.proxy,addr)
      if ok and p and p.getEnergyStored and p.getMaxEnergyStored then
        local valid,capacity=pcall(p.getMaxEnergyStored)
        if valid and validRF(capacity) and capacity>0 then follow.meter,follow.localAddress=p,addr; break end
      end
    end
  end
  local ok,stored,capacity=pcall(function()
    local p=follow.meter
    return p.getEnergyStored(),p.getMaxEnergyStored()
  end)
  if not ok or not validRF(stored) or not validRF(capacity) or capacity<=0 then
    follow.meter,follow.localAddress,follow.stored,follow.sampleTime=nil,nil,nil,nil
    return nil
  end
  now=computer.uptime()
  local window=follow.sampleTime and now-follow.sampleTime
  local net
  if follow.stored and window and window>0 and window<=3 then
    net=(stored-follow.stored)/(window*L.MC_TICKS_PER_S)
  end
  follow.stored,follow.sampleTime=stored,now
  return {key=follow.localAddress,net=net,window=window,time=now}
end

local function clearFollowDispatch()
  follow.temperature,follow.demand,follow.exportCaps,follow.export=nil,nil,nil,nil
  follow.deficitSince,follow.idleSince,follow.lastAligned,follow.measuredDemand=nil,nil,nil,nil
  follow.thermalDemand,follow.lastThermalUpdate,follow.demandSampleTime=nil,nil,nil
  follow.pairedWindows,follow.recovery,follow.lowSince,follow.lastUnclipped=nil,nil,nil,nil
end

local exportHistorySize=160
local function sampleReactorExport(r,info)
  local chaos = info.phase=="chaos"
  local tick = chaos and info.serverTick or info.fieldSampleTick
  if not validRF(tick)
      or not chaos and (not info.phaseSaturation or not validRF(info.energySaturation)) then
    r.exportMeter=nil
    return
  end
  local meter=r.exportMeter
  if not meter or meter.chaos~=chaos or meter.capacity~=info.maxEnergySaturation or tick<meter.tick then
    r.exportMeter={tick=tick,chaos=chaos,saturation=info.energySaturation,
      capacity=info.maxEnergySaturation,status=info.status,generation=info.generationRate,history={},index=0}
    return
  end
  if tick<=meter.tick then return end
  local clock=math.floor(computer.uptime()*L.MC_TICKS_PER_S+0.5)
  local offset=clock-tick
  if not meter.offset or offset<meter.offset then
    meter.offset,meter.worldHistory=offset,{}
  end
  local span=tick-meter.tick
  if span<=8 and info.status==meter.status then
    local exported
    if chaos then
      exported=tonumber(info.actualExport)
    elseif info.status~="running" then
      -- The Master keeps the output gate closed throughout these states.
      exported=0
    elseif validRF(info.generationRate) and validRF(meter.generation) then
      -- Saturation change includes all exports over the gap. Generation is
      -- measured for a single tick and interpolated only for missed reads.
      local generation=info.generationRate+(span-1)*(meter.generation+info.generationRate)/2
      exported=math.max(0,meter.saturation+generation-info.energySaturation)/span
    end
    if exported then
      local ending=tick+meter.offset
      for worldEnd=ending-span+1,ending do
        meter.index=meter.index%exportHistorySize+1
        local entry=meter.history[meter.index] or {}
        entry.ending,entry.exported=worldEnd/L.MC_TICKS_PER_S,exported
        meter.history[meter.index]=entry
        local slot=worldEnd%exportHistorySize
        local worldEntry=meter.worldHistory[slot] or {}
        worldEntry.tick,worldEntry.exported,worldEntry.estimated=worldEnd,exported,
          span>1 and (chaos or info.status=="running")
        meter.worldHistory[slot]=worldEntry
      end
    end
  end
  meter.tick,meter.saturation,meter.status,meter.generation=tick,info.energySaturation,info.status,info.generationRate
end

local function measuredExport(reactors,ending,window)
  local total=0
  local starting=ending-window
  local tickDuration=1/L.MC_TICKS_PER_S
  for _,r in ipairs(reactors) do
    local meter=r.exportMeter
    if not meter or not r.info then return nil end
    local energy,covered=0,0
    for _,entry in pairs(meter.history) do
      local overlap=math.min(ending,entry.ending)-math.max(starting,entry.ending-tickDuration)
      if overlap>0 then
        energy=energy+entry.exported*overlap
        covered=covered+overlap
      end
    end
    if covered<window*0.5 then return nil end
    total=total+energy/covered
  end
  return total
end

local function alignedExport(reactors,first,last)
  local total,estimated=0,0
  for _,r in ipairs(reactors) do
    local history=r.exportMeter and r.exportMeter.worldHistory
    if not history then return nil end
    for tick=first+1,last do
      local entry=history[tick%exportHistorySize]
      if not entry or entry.tick~=tick then return nil end
      total=total+entry.exported
      if entry.estimated then estimated=estimated+1 end
    end
  end
  return total/(last-first),estimated
end

local function updateFollow(reactors,startGroup,stopGroup)
  if not follow.enabled or not syncMode then
    clearFollowDispatch()
    follow.net,follow.source,follow.sourceTime=nil,nil,nil
    follow.status=follow.enabled and "Enable Sync to follow" or "Off"
    return
  end
  local now=computer.uptime()
  -- OC uptime advances with server ticks. Leave room for float rounding.
  if now-(follow.lastPoll or -math.huge)<0.999/L.MC_TICKS_PER_S then return end
  follow.lastPoll=now

  if not followMeterAddress and (not followLink.sample
      or followLink.sample.time==follow.sourceTime or now-followLink.sample.time>=0.15) then
    requestFollowSample(now)
  end
  local remote=followLink.sample
  local sample
  if not followMeterAddress and remote and now-remote.time<=3.5 then
    sample=remote
  else
    sample=localFollowSample(now)
  end
  local sourceID=sample and ((sample.sender or "local")..":"..sample.key)
  if sourceID~=follow.sourceID then
    clearFollowDispatch()
    follow.sourceID=sourceID
    follow.sourceTime=nil
  end
  follow.source=sample and (sample.label or shortAddr(sample.key))
  if not sample or not validRF(sample.net) or not validRF(sample.window) or sample.window<=0 then
    clearFollowDispatch()
    follow.net=nil
    follow.status=sample and "Measuring RF" or "No meter / manual control"
    return
  end
  if follow.sourceTime and sample.time<=follow.sourceTime then return end
  local exported,estimated
  if sample.sender then
    exported,estimated=alignedExport(reactors,sample.first,sample.last)
  else
    exported=measuredExport(reactors,sample.time,sample.window)
  end
  if not exported then
    if not follow.lastAligned or now-follow.lastAligned>3.5 then clearFollowDispatch() end
    follow.idleSince,follow.deficitSince=nil,nil
    follow.status="Waiting for matching samples"
    return
  end

  follow.sourceTime=sample.time
  follow.lastAligned=now
  if sample.sender then
    -- Intermediate endpoints cancel across adjacent windows. Keep updating
    -- on each reply while reducing sensitivity to the phase of a single read.
    local windows=follow.pairedWindows or {}
    if windows[#windows] and windows[#windows].last~=sample.first then windows={} end
    windows[#windows+1]={first=sample.first,last=sample.last,net=sample.net,export=exported,estimated=estimated}
    while #windows>1 and sample.last-windows[1].first>24 do table.remove(windows,1) end
    follow.pairedWindows=windows
    local netEnergy,exportEnergy=0,0
    estimated=0
    for _,window in ipairs(windows) do
      local ticks=window.last-window.first
      netEnergy=netEnergy+window.net*ticks
      exportEnergy=exportEnergy+window.export*ticks
      estimated=estimated+window.estimated
    end
    local ticks=sample.last-windows[1].first
    sample={sender=sample.sender,time=sample.time,first=windows[1].first,last=sample.last,
      net=netEnergy/ticks,window=ticks/L.MC_TICKS_PER_S,stored=sample.stored}
    exported=exportEnergy/ticks
  end
  follow.net=sample.net
  follow.export=exported
  local online,active,runningCount={},false,0
  for _,r in ipairs(reactors) do
    local info=r.info
    local status=info and info.status
    if status=="running" then runningCount=runningCount+1 end
    if status=="running" or status=="warming_up" or status=="charged" then active=true end
    if status=="running" and not r.error and info.generationRate>0 and info.maxEnergySaturation>0 then
      local unsaturated=1-info.energySaturation/info.maxEnergySaturation
      if unsaturated>0 then
        local maximum=info.generationRate/unsaturated
        online[#online+1]={reactor=r,info=info,maximum=maximum}
      end
    end
  end

  -- A balanced buffer can still have a load: subtract its net gain from
  -- measured reactor export to isolate demand beyond the other RF sources.
  local measuredDemand=exported-sample.net
  local elapsed=follow.demandSampleTime and sample.time-follow.demandSampleTime or sample.window
  follow.demandSampleTime=sample.time
  local estimate=follow.measuredDemand or math.max(0,measuredDemand)
  estimate=math.max(0,estimate+(measuredDemand-estimate)*(1-math.exp(-elapsed/1.25)))
  follow.measuredDemand=estimate

  -- An empty buffer reports only the RF the load managed to take. Preserve
  -- the last observable load and probe upwards until some RF stays stored.
  local reserve=math.max(1,estimate,follow.recovery or 0,follow.lastUnclipped or 0)*L.MC_TICKS_PER_S
  local thermalBase=estimate
  if sample.stored and active and exported>1 and sample.stored<reserve then
    follow.lowSince=follow.lowSince or sample.time
    if sample.time-follow.lowSince>=0.5 and #online>0 and sample.net<=math.max(1,estimate*0.02) then
      local perReactor=math.huge
      for _,entry in ipairs(online) do
        local calc=L.computeControl(entry.info,masterTemp,masterShield,entry.reactor.multiplier)
        perReactor=math.min(perReactor,entry.maximum*(1-calc.targetCoreSat),L.MAX_GATE_FLOW)
      end
      local previous=math.max(estimate,follow.recovery or 0,follow.lastUnclipped or 0)
      follow.recovery=math.min(perReactor*#online,previous*(1+0.12*elapsed))
    end
    thermalBase=math.max(estimate,follow.recovery or 0)
  else
    follow.lowSince,follow.recovery=nil,nil
    if sample.stored and sample.stored>=reserve then follow.lastUnclipped=estimate end
  end

  -- The nominal gate budget is the measured demand. Recovery may
  -- temporarily raise it while a depleted buffer hides unmet demand.
  local demand=thermalBase
  local idleReading=sample.net>=-1 and measuredDemand<=math.max(1,exported*0.01)
  follow.idleSince=idleReading and (follow.idleSince or sample.time) or nil
  local idleFor=follow.idleSince and sample.time-follow.idleSince or 0
  if idleFor>=0.4 or (idleReading and estimate<=1) then demand=0 end
  follow.demand=demand
  local logSample=logHandle and now-(follow.lastLogged or -math.huge)>=0.25
  if logSample then
    follow.lastLogged=now
    logHandle:write(string.format(
      "Follow [%s] window %.2f s | net %.1f RF/t | matched export %.1f RF/t | measured demand %.1f RF/t | smoothed demand %.1f RF/t | dispatch %.1f RF/t\n",
      follow.source,sample.window,sample.net,exported,measuredDemand,estimate,demand))
    if sample.stored then
      logHandle:write(string.format("Follow buffer stored %.0f RF | reserve %.0f RF | recovery %.1f RF/t\n",
        sample.stored,reserve,follow.recovery or 0))
    end
    if sample.first then
      logHandle:write(string.format("Follow paired ticks (%d, %d] | %d interpolated reactor-ticks\n",sample.first,sample.last,estimated))
    end
  end
  if demand<=1 then
    follow.deficitSince=nil
    follow.exportCaps={}
    follow.status=active and "Confirming no load" or "Waiting for load"
    if idleFor>=1.5 then
      follow.measuredDemand,follow.thermalDemand,follow.lastThermalUpdate=0,nil,nil
      if active then
        if logHandle then logHandle:write("Follow: stopping reactor group after load cleared\n") end
        stopGroup(reactors)
      end
    end
    return
  end

  if not active then
    follow.exportCaps={}
    if sample.net>=-1 then
      follow.deficitSince=nil
      follow.status="Waiting for buffer drawdown"
      return
    end
    follow.deficitSince=follow.deficitSince or sample.time
    if sample.time-follow.deficitSince>=0.4 then
      follow.temperature=MASTER_TEMP_MIN
      follow.deficitSince=nil
      follow.startingGroup=startGroup(reactors,true)
      follow.status="Starting reactor group"
    else
      follow.status="Confirming buffer drawdown"
    end
    return
  end
  follow.deficitSince=nil
  if #online==0 then
    follow.exportCaps={}
    follow.status="Waiting for reactor group"
    return
  end

  -- Thermal targets follow the sustained demand on a separate clock.
  local thermalAlpha=1-math.exp(-elapsed/0.75)
  local thermalDemand=follow.thermalDemand or thermalBase
  follow.thermalDemand=thermalDemand+(thermalBase-thermalDemand)*thermalAlpha
  if not follow.lastThermalUpdate or now-follow.lastThermalUpdate>=0.5 then
    follow.lastThermalUpdate=now
    local lo,hi=MASTER_TEMP_MIN,masterTemp
    while hi-lo>0.001 do
      local target=(lo+hi)/2
      local output=math.huge
      for _,entry in ipairs(online) do
        local calc=L.computeControl(entry.info,target,masterShield,entry.reactor.multiplier)
        output=math.min(output,entry.maximum*(1-calc.targetCoreSat))
      end
      if output*#online<follow.thermalDemand*1.02 then lo=target else hi=target end
    end
    follow.temperature=hi
  end
  local target=math.min(follow.temperature,masterTemp)
  follow.exportCaps={}
  local share=math.floor(demand/runningCount+0.5)
  for _,entry in ipairs(online) do follow.exportCaps[entry.reactor]=share end
  if logSample then
    logHandle:write(string.format("Follow thermal target %.4f C | equal budget %.1f RF/t each\n",target,share))
  end
  follow.status=sample.sender and "Following power monitor" or "Following local meter"
  if sample.sender and #online>1 then
    local low,high=math.huge,0
    for _,entry in ipairs(online) do
      local rate=alignedExport({entry.reactor},sample.first,sample.last)
      if rate then
        low,high=math.min(low,rate),math.max(high,rate)
        if logSample then
          logHandle:write(string.format("Follow R%d delivered %.1f RF/t | budget %d RF/t\n",
            entry.reactor.idx,rate,share))
        end
      end
    end
    if low<math.huge and high-low>math.max(1000,share*0.05) then
      follow.status="Unequal delivery: check outputs"
    end
  end
end

local function startupShieldTarget(r,info)
  if info.status~="running" or r.targetTemp<=8000 then
    r.highTempStart = nil
    r.shieldRampLabel = nil
    return r.targetShield
  end
  if r.highTempStart==false then return r.targetShield end

  local now = computer.uptime()
  local ramp = r.highTempStart
  local targetChanged=ramp and math.abs(ramp.temperature-r.targetTemp)>(follow.temperature and 50 or 0)
  if not ramp or targetChanged then
    ramp = {temperature=r.targetTemp,stableFor=0,lastSample=now}
    r.highTempStart = ramp
  end
  local elapsed = clamp(now-(ramp.lastSample or now),0,0.25)
  ramp.lastSample = now

  local holdingTarget = math.max(0.50,r.targetShield)
  local field = safeDiv(info.fieldStrength,info.maxFieldStrength,0)
  if info.fieldSampleAfterDrain then
    field = safeDiv(info.fieldSampleStrength,info.fieldSampleCapacity,field)
  end
  if math.abs(info.temperature-r.targetTemp)<=50
      and field>=holdingTarget-0.01 then
    ramp.stableFor = ramp.stableFor+elapsed
    if ramp.stableFor>=5 then
      r.highTempStart = false
      r.shieldRampLabel = nil
      return r.targetShield
    end
  else
    ramp.stableFor = 0
  end

  r.shieldRampLabel = string.format("Heat-up %.2f%%",holdingTarget*100)
  return holdingTarget
end

local function nextFieldDrain(r,info)
  local tick,drain = info.fieldSampleTick,info.fieldTickRequestedDrain
  if info.status~="running" or not tick or not drain then
    r.drainTrend=nil
    return nil
  end
  local trend=r.drainTrend
  if not trend or tick<trend.tick or tick-trend.tick>10 then
    trend={tick=tick,drain=drain,rate=0}
    r.drainTrend=trend
  elseif tick>trend.tick then
    local elapsed=tick-trend.tick
    local measuredRate=(drain-trend.drain)/elapsed
    -- Smooth integer drain quantization and weight correctly when a sample was skipped.
    trend.rate=measuredRate+(trend.rate-measuredRate)*0.75^elapsed
    trend.tick,trend.drain=tick,drain
  end
  return math.max(0,drain+trend.rate)
end

local function fieldReserve(r,info)
  local tick,drain=info.fieldSampleTick,info.fieldTickRequestedDrain
  if info.status~="running" or not tick or not drain then
    if r.fieldReserve then r.fieldReserve.command=nil end
    return 0
  end
  local state=r.fieldReserve
  if not state or (state.tick and tick<state.tick) then
    state={steadyPeak=0,transientPeak=0}
    r.fieldReserve=state
  end
  if tick==state.tick then return 2*math.max(state.steadyPeak,state.transientPeak) end
  local elapsed=state.tick and tick-state.tick or 1
  local command=state.command
  local thermalStable=state.temperature and math.abs(info.temperature-(r.efficiencyTemp or r.targetTemp))<=1
    and math.abs(info.temperature-state.temperature)<=0.1
  local shortfall=state.drain and math.max(0,drain-state.drain)/elapsed or 0
  local paired=command and tick==command.tick+1 and info.fieldTickStart and info.fieldTickCredit
    and info.fieldSampleCapacity and info.fieldSampleCapacity>0
  if paired then
    local headroom=math.max(0,info.fieldSampleCapacity-info.fieldTickStart)
    local expected=math.min(command.gate*headroom/info.fieldSampleCapacity,headroom)*command.efficiency
    shortfall=math.max(0,expected-info.fieldTickCredit+drain-command.drain)
  end
  if thermalStable then
    state.steadyPeak=math.max(shortfall,state.steadyPeak*0.5^(math.min(elapsed,20)/(60*L.MC_TICKS_PER_S)))
    -- Release heating headroom only after a steady, consecutive command/sample pair.
    if paired then state.transientPeak=state.transientPeak*0.5^(1/4) end
  else
    state.transientPeak=math.max(shortfall,state.transientPeak)
  end
  state.tick,state.drain,state.temperature=tick,drain,info.temperature
  return 2*math.max(state.steadyPeak,state.transientPeak)
end

local function limitedShieldTarget(info,target,commandDrain)
  if info.status~="running" then return target end
  local field,capacity=info.fieldStrength,info.maxFieldStrength
  if info.fieldSampleAfterDrain and info.fieldSampleStrength
      and info.fieldSampleCapacity and info.fieldSampleCapacity>0 then
    field,capacity=info.fieldSampleStrength,info.fieldSampleCapacity
  end
  if capacity<=0 then return target end
  local requested=target*capacity
  if requested>=field then return target end

  local measured=info.fieldTickRequestedDrain or info.fieldDrainRate
  local planned=commandDrain or measured
  local change=planned-measured
  local nextDrain=math.max(info.fieldDrainRate,measured,planned)
  local repeatDrain=nextDrain+math.abs(change)
  -- Two uses of the gate command must leave at least half the requested charge.
  -- As the field drops, the injector credits at least as much at the same efficiency.
  -- One RF covers the combined rounding down of two whole-RF deliveries.
  local reserve=requested/2
  local floor=(field+reserve+(nextDrain-planned)+(repeatDrain-planned)+1)/2
  return math.max(requested,math.min(field,floor))/capacity
end

local function tickReactor(r, sharedTemp, batch)
  local info = L.readInfo(r.reactor)
  if not info then
    r.exportMeter = nil
    r.thermalPhase = nil
    r.drainTrend = nil
    if r.highTempStart then
      r.highTempStart.lastSample = nil
      r.highTempStart.stableFor = 0
    end
    r.error="getReactorInfo() failed"
    if batch then batch.limit=0 end
    return
  end
  r.error = nil
  if r.interface and info.phase=="chaos" then
    r.info=info
    sampleReactorExport(r,info)
    if r.interface.fuelTarget~=masterFuelTarget then
      r.interface.setFuelTarget(masterFuelTarget)
    end
    local ok, reason=pcall(r.interface.tick,info,efficiency,computer.uptime())
    if not ok then r.error=tostring(reason) end
    return
  end
  if info.status=="running" and info.fieldSampleAfterDrain and info.fieldSampleTick then
    if r.lastControlSampleTick == info.fieldSampleTick then return end
    r.lastControlSampleTick = info.fieldSampleTick
  else r.lastControlSampleTick = nil end
  r.thermalPhase = L.observeThermalPhase(r.thermalPhase,info)
  info.thermalPhase = r.thermalPhase and r.thermalPhase.fraction
  r.info = info
  sampleReactorExport(r,info)
  local status = info.status

  if syncMode then
    r.targetTemp=follow.temperature and math.min(follow.temperature,masterTemp) or masterTemp
    r.targetShield=masterShield
  end
  local economicStop
  r.efficiencyTemp=nil
  if efficiency then r.efficiencyTemp,economicStop=L.efficiencyTarget(info) end
  local requestedShield = efficiency and L.EFFICIENCY_FIELD or startupShieldTarget(r,info)
  local tempTarget
  if not efficiency and syncMode and sharedTemp and status=="running" then
    tempTarget = sharedTemp
    r.temperatureCommand = sharedTemp
  else
    tempTarget = temperatureCommand(r,info,nil,nil,r.efficiencyTemp)
  end
  local conversion = safeDiv(info.fuelConversion, info.maxFuelConversion, 0)
  if status=="running" then
    r.fuelSamplingSince=r.fuelSamplingSince or computer.uptime()
    local budget,cooldown=shutdownFuelBudget(info,r.efficiencyTemp or tempTarget)
    if budget then
      r.shutdownFuel,r.shutdownCooldown=budget,cooldown
    end
  else
    r.fuelSamplingSince=nil
  end
  local hasFuel=info.maxFuelConversion>0
  local fuelLimit=r.shutdownFuel and hasFuel and 1-r.shutdownFuel/info.maxFuelConversion or 1
  local waitingForModel=status=="running" and not r.shutdownFuel
  if waitingForModel and computer.uptime()-r.fuelSamplingSince>=0.5 then fuelLimit=FUEL_CUTOFF end
  local fuelCutoff = not r.interface and hasFuel and conversion>=fuelLimit
    and (status=="running" or status=="warming_up" or status=="charged")
  local active=status=="running" or status=="warming_up" or status=="charged"
  -- Wait for the commanded temperature and field to settle before using
  -- measured net RF. Warmup can consume RF while the curve is profitable.
  local shieldRatio=safeDiv(info.fieldSampleStrength or info.fieldStrength,
    info.fieldSampleCapacity or info.maxFieldStrength,0)
  local settled=efficiency and status=="running" and math.abs(info.temperature-r.efficiencyTemp)<=1
    and math.abs(shieldRatio-L.EFFICIENCY_FIELD)<=0.001
  local requiredRF=settled and safeDiv(info.fieldDrainRate, (1-shieldRatio)
    * clamp(1-math.max(0,info.temperature-15000)/10000,0,1), math.huge)
  local net=requiredRF and info.generationRate-requiredRF
  r.efficiencyLowSince=net and net<=0 and (r.efficiencyLowSince or computer.uptime()) or nil
  local netStop=not r.interface and efficiency and active and (economicStop
    or (r.efficiencyLowSince and computer.uptime()-r.efficiencyLowSince>=2))
  if netStop or (efficiency and fuelCutoff) then r.efficiencyFinished=true end
  local efficiencyStop=not r.interface and efficiency and active and r.efficiencyFinished
  local stopping=fuelCutoff or efficiencyStop or (safeExitRequested and active)
  if fuelCutoff or efficiencyStop then r.fuelShutdown=true
  elseif status=="cold" then r.fuelShutdown=nil end
  if r.fuelShutdown then requestedShield=math.max(requestedShield,0.15) end
  local commandDrain = nextFieldDrain(r,info)
  local reserve=fieldReserve(r,info)
  local fieldCapacity=info.fieldSampleCapacity or info.maxFieldStrength
  local protectedShield=math.max(requestedShield,clamp(safeDiv(reserve,fieldCapacity,0),0,1))
  local shieldTarget = limitedShieldTarget(info,protectedShield,commandDrain)
  local fieldActive = status=="running" or status=="stopping"
  info.fieldTopUp = fieldActive and r.fieldTopUpActive==true
  local calc = L.computeControl(info,tempTarget,shieldTarget,r.multiplier,commandDrain)
  if r.interface and info.supportsDraconicFieldTopUp then
    -- Keep the selected path through the run and cooldown. Top-up deliveries
    -- cannot be used to estimate the legacy injector's packet loss.
    local wanted = fieldActive and (info.fieldTopUp or shieldTarget>=0.5 or calc.legacyInputLimited)
    local ok, accepted = pcall(r.interface.setFieldTopUp,wanted)
    if ok and accepted then r.fieldTopUpActive = wanted end
    if fieldActive and r.fieldTopUpActive~=nil and r.fieldTopUpActive~=info.fieldTopUp then
      info.fieldTopUp = r.fieldTopUpActive
      calc = L.computeControl(info,tempTarget,shieldTarget,r.multiplier,commandDrain)
    end
  end
  calc.commandDrain = commandDrain
  calc.fieldReserve = reserve
  calc.effectiveFieldTarget = shieldTarget*fieldCapacity
  calc.requestedFieldTarget = requestedShield*fieldCapacity
  r.calc = calc

  local outGate, inGate = 0, 0
  if stopping then
    inGate = math.max(0, calc.requiredInput or 0, r.fuelShutdown and (calc.inputCommand or 0) or 0)
    if inGate <= 0 then inGate = math.max(0, r.lastInGate or 0) end
  elseif status=="running" then
    outGate = math.max(0, calc.outputNeeded or 0)
    if follow.exportCaps then
      -- Export freshly generated RF even when a cooler target asks for more
      -- saturation. Spend stored RF only from above the thermal target.
      local storedSurplus=math.max(0,calc.satError-(calc.saturationAdvance or 0))
      local available=info.generationRate+math.min(storedSurplus,info.maxEnergySaturation/40)
      if info.temperature>=masterTemp then available=outGate end
      outGate=math.min(available,follow.exportCaps[r] or 0)
    end
    if follow.startingGroup then outGate=0 end
    local offset=r.outputOffset
    if protectedShield>requestedShield then offset=math.max(0,offset) end
    inGate = math.max(0, (calc.inputCommand or 0)+offset)
  elseif status=="warming_up" then
    inGate = WARMUP_RF_T
  elseif status=="stopping" or status=="cooling" then
    inGate = math.max(0, calc.requiredInput or 0, r.fuelShutdown and status=="stopping" and (calc.inputCommand or 0) or 0)
  end

  local function apply(outGate)
    if status=="running" and not stopping then r.lastSentOut=outGate end
    local inputOK, outputOK
    if outGate > 0 then
      inputOK = writeControlGate(r.input_flux, inGate)
      outputOK = writeControlGate(r.output_flux, inputOK and outGate or 0)
      if not inputOK then outGate = 0 end
    else
      outputOK = writeControlGate(r.output_flux, 0)
      -- Keep the current field feed at cutoff when no replacement is available.
      inputOK = (stopping and inGate <= 0) or writeControlGate(r.input_flux, inGate)
    end
    local reserveState=r.fieldReserve
    if reserveState then
      if inputOK and status=="running" and not stopping and info.fieldSampleTick then
        reserveState.command={tick=info.fieldSampleTick,
          gate=math.floor(clamp(inGate,0,r.input_flux.maxFlow or L.MAX_GATE_FLOW)+0.5),
          drain=commandDrain or info.fieldDrainRate,efficiency=calc.thermalEfficiency}
      else
        reserveState.command=nil
      end
    end
    if inputOK then r.lastInGate = inGate end
    if outputOK then r.lastOutGate = outGate end
    if not inputOK or not outputOK then r.error = "Flux gate write failed" end

    if fuelCutoff or efficiencyStop then
      pcall(r.reactor.stopReactor)
      if fuelCutoff then
        r.statusMsg = "Fuel cutoff — stopped, maintaining field."
      else
        r.statusMsg = "Efficiency: net RF exhausted"
      end
    elseif not follow.startingGroup and not stopping and inputOK and outputOK
        and (status=="charged" or status=="warming_up") then
      pcall(r.reactor.activateReactor)
    end

    local isSteady=status=="running"
      and math.abs(info.temperature-(r.efficiencyTemp or r.targetTemp))<=200
      and math.abs(safeDiv(info.fieldStrength,info.maxFieldStrength,0)-shieldTarget)<=0.02
    local alpha=isSteady and ETA_ALPHA_S or ETA_ALPHA_M
    local rawStop =etaSeconds(info,fuelLimit)
    local rawEmpty=etaSeconds(info,1.0)
    if rawStop  then r.etaStopSec =r.etaStopSec  and (r.etaStopSec +(rawStop -r.etaStopSec )*alpha) or rawStop  end
    if rawEmpty then r.etaEmptySec=r.etaEmptySec and (r.etaEmptySec+(rawEmpty-r.etaEmptySec)*alpha) or rawEmpty end
  end

  if batch and status=="running" then
    batch[#batch+1]=apply
    batch.limit=math.min(batch.limit,outGate)
  else
    apply(outGate)
  end
end

--------------------------------------------------------------------------------
-- LAYOUT
--------------------------------------------------------------------------------

local layout      = {}
local currentPage = 1

local DETAIL_OPEN     = false
local selectedReactor = nil

local function totalPages(reactors)
  return math.max(1, math.ceil(#reactors / layout.perPage))
end

local function reactorsOnPage(reactors, page)
  local first=(page-1)*layout.perPage+1
  local last =math.min(first+layout.perPage-1,#reactors)
  local t={}; for i=first,last do t[#t+1]=reactors[i] end; return t
end

local function buildLayout()
  W,H=gpu.getResolution(); W,H=tonumber(W) or 80,tonumber(H) or 25
  local masterW=math.max(30,math.floor(W*0.31))
  local tileW=W-masterW-1
  local columns=(tileW>=76 and H>=30) and 2 or 1
  local roomy=H>=34
  local rows=math.max(1,math.min(math.floor(4/columns),math.floor((H-2)/(roomy and 11 or 9))))
  layout.perPage=columns*rows
  layout.masterX,layout.masterW=tileW+2,masterW
  layout.tileW=tileW
  layout.W,layout.H=W,H
  layout.tiles={}
  local columnGap=columns==2 and 3 or 0
  local usableWidth=tileW-columnGap*(columns-1)
  for slot=1,layout.perPage do
    local col,row=(slot-1)%columns,math.floor((slot-1)/columns)
    local left=math.floor(col*usableWidth/columns)
    local right=math.floor((col+1)*usableWidth/columns)
    local top=math.floor(row*(H-2)/rows)
    local bottom=math.floor((row+1)*(H-2)/rows)
    layout.tiles[slot]={x=1+left+col*columnGap,y=(roomy and 3 or 2)+top,
      w=right-left,h=bottom-top-(roomy and 2 or 0)}
  end
  layout.pagerY=H
  layout.pagerPrev={x=2,       y=H,w=10,h=1}
  layout.pagerNext={x=tileW-11,y=H,w=11,h=1}
end

--------------------------------------------------------------------------------
-- DETAIL VIEW LAYOUT
--------------------------------------------------------------------------------

local function detailBtnGeom()
  return 3,H-2,math.floor(W/3),2
end

local detailSliders={};  local detailDragging=nil
local detailDragAnchorX=0; local detailDragAnchorVal=0

local function buildDetailLayout(r)
  local sw=math.floor((W-6)/2)
  detailSliders={
    temp  ={x=3,y=16,w=sw,min=MASTER_TEMP_MIN,max=masterTempCap,step=MASTER_TEMP_STEP},
    field ={x=3+sw+2,y=16,w=W-5-sw,min=masterFieldMin,max=1.0,step=masterFieldStep},
    offset={x=3,     y=21,w=W-4,   min=-1000000,max=1000000,step=1000,isOffset=true},
  }
end

--------------------------------------------------------------------------------
-- TILE DRAWING
--------------------------------------------------------------------------------

local dynCache={}
local function putDyn(id,x,y,w,text,fg,bg)
  local s=fit(text,w)
  local signature=s.."\0"..tostring(fg).."\0"..tostring(bg)
  if dynCache[id]==signature then return end
  dynCache[id]=signature
  writeAt(x,y,s,fg,bg)
end

local tileFrameDrawn={}

local function drawTileFrame(r,tile)
  fillAt(tile.x,tile.y,tile.w,tile.h,C.text,C.panel)
  fillAt(tile.x,tile.y,tile.w,1,C.text,C.panel2)
  writeAt(tile.x+2,tile.y,"Reactor "..r.idx,r.error and C.red or C.text,C.panel2)
  tileFrameDrawn[r.idx]=true
end

-- Patched DE publishes a raw, tick-stamped GUI sample alongside live control data.
local function displayField(info)
  if info.fieldSampleTick and info.fieldSampleTick >= 0
      and info.fieldSampleStrength and info.fieldSampleCapacity then
    return info.fieldSampleStrength, info.fieldSampleCapacity, info.fieldSampleTick
  end
  return info.fieldStrength, info.maxFieldStrength
end

local function reactorPower(r, info)
  if info.phase=="chaos" then return tonumber(info.actualExport),tonumber(info.net) end
  local meter=r.exportMeter
  local latest=meter and meter.history[meter.index]
  local measured=latest and computer.uptime()-latest.ending<=0.5
  local exported=measured and latest.exported or (info.status=="running" and r.lastOutGate or 0)
  local input=info.fieldTickInputRF or r.lastInGate or 0
  return exported,exported-input,not measured and info.status=="running" or info.fieldTickInputRF==nil and input>0
end

local function materialText(amount)
  if amount>=1e15 then return string.format("%.3f MB",amount/1e15) end
  if amount>=1e12 then return string.format("%.3f kB",amount/1e12) end
  if amount>=1e9 then return string.format("%.2f B",amount/1e9) end
  if amount>=1e6 then return string.format("%.2f mB",amount/1e6) end
  if amount>=1e3 then return string.format("%.2f µB",amount/1e3) end
  return string.format("%.0f nB",amount)
end

local function materialRateText(burn)
  return burn and materialText(burn).."/t" or "--"
end

local function fuelUseText(info)
  local burn=info.phase=="chaos" and info.burnNB and (info.burnNB+(info.shedRateNB or 0))
          or info.phase~="chaos" and info.fuelConversionRate
  return materialRateText(burn)
end

local function drawTile(r,tile)
  local x,y,w,h=tile.x,tile.y,tile.w,tile.h; local id="r"..r.idx.."_"
  local frameKey=id.."frame"
  local fault=r.error and "fault" or r.info and r.info.phase or "ready"
  if not tileFrameDrawn[r.idx] or dynCache[frameKey]~=fault then
    for key in pairs(dynCache) do
      if key:sub(1,#id)==id then dynCache[key]=nil end
    end
    drawTileFrame(r,tile)
    dynCache[frameKey]=fault
  end
  if r.error then putDyn(id.."err",x+2,y+2,w-4,r.error,C.red,C.panel); return end
  local info=r.info
  if not info then putDyn(id.."wait",x+2,y+2,w-4,"Waiting...",C.muted,C.panel); return end
  local status  =info.status
  local field, capacity = displayField(info)
  local fieldPct=safeDiv(field,capacity,0)
  local fuelLeft=clamp(1-safeDiv(info.fuelConversion,info.maxFuelConversion,0),0,1)
  local temp    =info.temperature
  local spacious=h>=17
  local inset=spacious and 3 or 2
  local step=spacious and 2 or 1
  local LW=9
  local VW=math.min(15,w-LW-2*inset-1)
  local BW=math.max(0,w-2*inset-LW-VW-1)
  local row=y+(spacious and 3 or 1)
  local function trow(rid,lbl,val,vc,frac,fc)
    putDyn(id..rid.."l",x+inset,row,LW,lbl,C.muted,C.panel)
    putDyn(id..rid.."v",x+inset+LW,row,VW,val,vc,C.panel)
    if frac and BW>2 then drawBar(dynCache,id..rid.."bar",x+inset+LW+VW+1,row,BW,frac,fc) end
    row=row+step
  end
  local exported,net,estimated=reactorPower(r,info)
  local prefix=estimated and "~" or ""
  if info.phase=="chaos" then
    trow("st","Chaos",info.operatingMode,C.orange,nil,nil)
    trow("tp","Radius",string.format("%.2f blocks",info.radius),C.text,nil,nil)
    trow("fi","Rejected",string.format("%.1f%%",info.fluxRejectionRatio*100),C.orange,info.fluxRejectionRatio,C.orange)
    trow("gn","Export",L.formatRF(exported),C.green,nil,nil)
    trow("nt","Net",L.formatRF(net),(net or 0)<0 and C.red or C.green,nil,nil)
    trow("fu","Fuel",materialText(info.massNB),C.text,nil,nil)
    trow("burn","Fuel use",fuelUseText(info),C.muted,nil,nil)
    if row<y+h-1 then trow("et","Fuel ETA",L.formatChaosETA(info),C.muted,nil,nil) end
    return
  end
  trow("st","Status",fit(status:gsub("_"," "),VW),                       statusColor(status),nil,nil)
  trow("tp","Temp",  string.format("%.1f C",temp),          tempColor(temp),    clamp(temp/20000,0,1),tempColor(temp))
  local fieldColor=status~="running" and C.muted or (fieldPct<r.targetShield*0.97 and C.red or C.green)
  trow("fi","Field", fieldPercent(fieldPct),fieldColor,fieldPct,C.blue)
  trow("gn","Export",prefix..L.formatRF(exported),C.green,nil,nil)
  trow("nt","Net",prefix..L.formatRF(net),(net or 0)<0 and C.red or C.green,nil,nil)
  trow("fu","Fuel",  string.format("%.1f%%",fuelLeft*100), fuelLeft<0.15 and C.red or C.text,fuelLeft,fuelLeft<0.15 and C.red or C.green)
  trow("burn","Fuel use",fuelUseText(info),C.muted,nil,nil)
  if row<y+h-1 then trow("et","To stop",L.formatETA(r.etaStopSec),C.muted,nil,nil) end
  if row<=y+h-2 then
    local reserve=r.calc and r.calc.fieldReserve
    local detail=reserve and reserve>capacity*r.targetShield
      and string.format("Reserve  %.0f RF",reserve) or ""
    putDyn(id.."hint",x+inset,y+h-2,w-2*inset,detail,C.muted,C.panel)
  end
end

local function drawPager(reactors,page)
  local pages=totalPages(reactors); local tw=layout.tileW; local y=layout.pagerY
  local title=string.format("%d / %d",page,pages)
  putDyn("pager_prev",1,y,12,page>1 and "‹ Previous" or "",C.blue,C.bg)
  putDyn("pager_page",13,y,tw-24,
    string.rep(" ",math.max(0,math.floor((tw-24-unicode.wlen(title))/2)))..title,C.muted,C.bg)
  putDyn("pager_next",tw-11,y,12,page<pages and "Next ›" or "",C.blue,C.bg)
end

--------------------------------------------------------------------------------
-- MASTER PANEL
--------------------------------------------------------------------------------

local masterPanelFrameDrawn=false
local putDetail

local function drawSetpoint(box,kind,value,color,tracksMax)
  local active=setpointEdit and setpointEdit.kind==kind
  local display=active and setpointEdit.text or (tracksMax and "MAX " or "")..(type(value)=="string" and value or string.format("%.9g",value))
  local text="[ "..display..(active and "_" or "").." ]"
  -- Temperature and confinement paint the same cells, as do field and moderator.
  local slot=kind=="confinement" and "temp" or kind=="moderator" and "field" or kind
  if DETAIL_OPEN then
    putDetail("setpoint_"..slot,box.x,box.y,box.w,text,color,active and C.border or C.bar_bg)
  else
    putDyn("setpoint_"..slot,box.x,box.y,box.w,text,color,active and C.border or C.bar_bg)
  end
end

local function masterSetpoint(kind)
  local roomy=H>=34
  return {
    x=layout.masterX+2,y=kind=="fuel" and (roomy and 26 or 17)
      or kind=="temp" and (roomy and 17 or 12) or (roomy and 23 or 15),
    w=layout.masterW-4,
  }
end

local function masterButton(index)
  local width=layout.masterW-4
  local left=math.floor((width-1)/2)
  local right=index%2==0
  local roomy=H>=34
  return {x=layout.masterX+2+(right and left+1 or 0),
    y=(roomy and 8 or 6)+math.floor((index-1)/2)*(roomy and 3 or 1),
    w=index==5 and width or (right and width-left-1 or left),h=roomy and 2 or 1}
end

local function allChaos(reactors)
  for _,r in ipairs(reactors) do
    if not r.info or r.info.phase~="chaos" then return false end
  end
  return #reactors>0
end

local function drawMasterPanel(reactors)
  local mx,mw=layout.masterX,layout.masterW
  local bx,bw=mx+2,mw-4
  if not masterPanelFrameDrawn then
    masterPanelFrameDrawn=true
    local top=H>=34 and 3 or 2
    fillAt(mx,top,mw,H-top,C.text,C.panel)
    fillAt(mx,top,mw,1,C.text,C.panel2)
    writeAt(bx,top,"Group controls",C.text,C.panel2)
  end
  local total,online=0,0
  for _,r in ipairs(reactors) do
    if r.info and not r.error then
      if r.info.phase=="chaos" and r.info.active then
        total=total+(tonumber(r.info.actualExport) or 0)
        online=online+1
      elseif r.info.status=="running" then
        total=total+r.info.generationRate
        online=online+1
      end
    end
  end
  local summary=H>=34 and 5 or 3
  putDyn("total",bx,summary,bw,L.formatRF(total),C.green,C.panel)
  putDyn("online",bx,summary+1,bw,string.format("%d / %d online",online,#reactors),C.muted,C.panel)
  local labels={" Start"," SCRAM",syncMode and " Sync on" or " Sync off",follow.enabled and " Follow on" or " Follow off",
    efficiency and " Efficiency on" or " Efficiency off"}
  for i,label in ipairs(labels) do
    local box=masterButton(i)
    local color=i==2 and C.red or (i==1 or (i==3 and syncMode) or (i==4 and follow.enabled) or (i==5 and efficiency)) and C.blue or C.muted
    putDyn("button"..i,box.x,box.y,box.w,label,color,C.panel2)
    if box.h>1 then putDyn("button_base"..i,box.x,box.y+1,box.w,"",color,C.panel2) end
  end
  local temp,field=masterSetpoint("temp"),masterSetpoint("field")
  if allChaos(reactors) then
    local target=reactors[1].interface.confinementTarget or "AUTO"
    local drip=reactors[1].info.moderatorDripNB
    for _,r in ipairs(reactors) do
      if target~=(r.interface.confinementTarget or "AUTO") then target="MIXED" end
      if drip~=r.info.moderatorDripNB then drip="MIXED" end
    end
    putDyn("master_temp_label",temp.x,temp.y-1,temp.w,"Confinement target (%)",C.muted,C.panel)
    putDyn("master_field_label",field.x,field.y-1,field.w,"Moderator drip (nB/t)",C.muted,C.panel)
    drawSetpoint(temp,"confinement",target,C.orange)
    drawSetpoint(field,"moderator",drip,C.blue)
    putDyn("master_cap",bx,temp.y+1,bw,"100% implosion limit",C.muted,C.panel)
  else
    putDyn("master_temp_label",temp.x,temp.y-1,temp.w,
      efficiency and "Manual temperature C" or follow.enabled and "Temperature limit C" or "Temperature C",C.muted,C.panel)
    putDyn("master_field_label",field.x,field.y-1,field.w,"Field %",C.muted,C.panel)
    drawSetpoint(temp,"temp",masterTemp,C.orange,masterTracksMax)
    drawSetpoint(field,"field",masterShield*100,C.blue)
    putDyn("master_cap",bx,temp.y+1,bw,string.format("Cap  %d C",masterTempCap),C.muted,C.panel)
  end
  for _,r in ipairs(reactors) do
    if r.interface then
      local fuel=masterSetpoint("fuel")
      putDyn("master_fuel_label",fuel.x,fuel.y-1,fuel.w,"Chaos fuel target (mB)",C.muted,C.panel)
      drawSetpoint(fuel,"fuel",masterFuelTarget or "OFF",C.green)
      break
    end
  end
  local followY=H>=34 and 27 or 18
  putDyn("follow_status",bx,followY,bw,efficiency and "Efficiency curve / 5% field" or follow.enabled and follow.status or "",C.muted,C.panel)
  putDyn("follow_meter",bx,followY+1,bw,follow.source or "",C.muted,C.panel)
  putDyn("follow_net",bx,followY+2,bw,follow.net and ("Net  "..L.formatRF(follow.net)) or "",C.text,C.panel)
  putDyn("follow_demand",bx,followY+3,bw,follow.demand and ("Demand  "..L.formatRF(follow.demand)) or "",C.green,C.panel)
  putDyn("follow_target",bx,followY+4,bw,follow.temperature and string.format("Target  %.1f C",follow.temperature) or "",C.orange,C.panel)
  putDyn("follow_export",bx,followY+5,bw,follow.export and ("Export  "..L.formatRF(follow.export)) or "",C.blue,C.panel)
end

--------------------------------------------------------------------------------
-- DETAIL VIEW
--------------------------------------------------------------------------------

local function drawDetailOffsetSlider(sl,val)
  local ry=sl.y; local mid=sl.x+math.floor(sl.w/2)
  local t=(val-sl.min)/(sl.max-sl.min); local hx=sl.x+math.floor(t*(sl.w-1)+0.5)
  setColor(C.muted,C.panel); gpu.fill(sl.x,ry,sl.w,1,"─")
  local fc=val>=0 and C.green or C.red
  if hx>=mid then setColor(fc,C.panel); gpu.fill(mid,ry,hx-mid+1,1,"▬")
  else            setColor(fc,C.panel); gpu.fill(hx, ry,mid-hx+1,1,"▬") end
  setColor(C.muted,C.panel); gpu.set(mid,ry,"┼")
  setColor(C.bg,fc); gpu.set(hx,ry,"◆")
  local lbl=val==0 and "0 RF/t" or (val>0 and ("+"..L.formatRF(val)) or ("-"..L.formatRF(math.abs(val))))
  local lx=clamp(hx-math.floor(#lbl/2),sl.x,sl.x+sl.w-#lbl)
  writeAt(lx,ry-1,lbl,fc,C.panel)
  if lx>sl.x then fillAt(sl.x,ry-1,lx-sl.x,1,C.panel,C.panel) end
  local rEnd=lx+#lbl; if rEnd<sl.x+sl.w then fillAt(rEnd,ry-1,sl.x+sl.w-rEnd,1,C.panel,C.panel) end
end

local detailCache={}
putDetail=function(id,x,y,w,text,fg,bg)
  local s=fit(text,w)
  local signature=s.."\0"..tostring(fg).."\0"..tostring(bg)
  if detailCache[id]==signature then return end
  detailCache[id]=signature
  writeAt(x,y,s,fg,bg)
end

local function drawDetailView(r)
  setColor(C.text,C.bg); gpu.fill(1,1,W,H," ")
  fillAt(1,1,W,1,C.text,C.panel2)
  local title=string.format(" Reactor %d   %s",r.idx,shortAddr(r.reactor.address))
  writeAt(2,1,title,C.text,C.panel2)
  writeAt(W-12,1,fit("Output ×"..r.multiplier,13),C.muted,C.panel2)
  local lw=math.floor(W*0.55); local rw=W-lw
  drawBox(1,   2,lw,11,"Reactor Status",C.border,C.panel)
  drawBox(lw+1,2,rw,11,"Control Math",  C.border,C.panel)
  drawBox(1,  13,W, 10,"Setpoints",     C.border,C.panel)
  local sl=detailSliders
  writeAt(sl.temp.x,  14,"Temperature Target", C.muted,C.panel)
  writeAt(sl.field.x, 14,"Shield Field Target",C.muted,C.panel)
  writeAt(sl.offset.x,19,"RF Input Offset",    C.muted,C.panel)
  writeAt(sl.temp.x, sl.temp.y+1, "2500C",C.muted,C.panel)
  local tmaxStr=tostring(sl.temp.max).."C"
  writeAt(sl.temp.x+sl.temp.w-#tmaxStr,sl.temp.y+1,tmaxStr,C.muted,C.panel)
  writeAt(sl.field.x,sl.field.y+1,string.format("%g%%",sl.field.min*100),C.muted,C.panel)
  local fmaxStr=string.format("%.0f%%",sl.field.max*100)
  writeAt(sl.field.x+sl.field.w-#fmaxStr,sl.field.y+1,fmaxStr,C.muted,C.panel)
  writeAt(sl.offset.x,sl.offset.y+1,"-1,000,000 RF/t",C.muted,C.panel)
  local omaxStr="+1,000,000 RF/t"
  writeAt(sl.offset.x+sl.offset.w-#omaxStr,sl.offset.y+1,omaxStr,C.muted,C.panel)
  local btnX,btnY,btnW,btnH=detailBtnGeom()
  fillAt(1,btnY,W,btnH,C.text,C.bg)
  writeAt(W-12,btnY+1,"[ BACK ]",C.blue,C.bg)
  detailCache={}
end

local function updateDetailDynamic(r)
  if r.info and r.info.phase~=r.detailPhase then
    r.detailPhase=r.info.phase
    drawDetailView(r)
    if r.detailPhase=="chaos" then
      drawBox(1,13,W,10,"Setpoints",C.border,C.panel)
      writeAt(detailSliders.temp.x,14,"Confinement target (%)",C.orange,C.panel)
      writeAt(detailSliders.field.x,14,"Moderator drip (nB/t)",C.blue,C.panel)
      writeAt(detailSliders.field.x,18,"0 stops the moderator drip",C.muted,C.panel)
    end
  end
  if r.info and r.info.phase=="chaos" then
    local info=r.info
    local lw=math.floor(W*0.55)
    local left={"Chaos / "..info.operatingMode,"Export "..L.formatRF(info.actualExport),"Net "..L.formatRF(info.net),
      "Fuel "..materialText(info.massNB),"Fuel use "..fuelUseText(info),
      string.format("Radius %.2f blocks",info.radius),"Compression "..L.formatRF(info.compression),
      "Mod. feed "..materialRateText(info.moderatorFeedNB).." / "..materialRateText(tonumber(info.moderatorDripNB))}
    drawSetpoint(detailSliders.temp,"confinement",r.interface.confinementTarget or "AUTO",C.orange)
    putDetail("collapse_size",detailSliders.temp.x,18,detailSliders.temp.w,
      string.format("100%% = %.4f blocks wide",info.collapseDiameter),C.muted,C.panel)
    drawSetpoint(detailSliders.field,"moderator",info.moderatorDripNB,C.blue)
    left[#left+1]=string.format("Confinement %.2f%%",info.confinementPercent)
    local right={"Requested "..L.formatRF(info.requestedExport),"Rejected "..L.formatRF(info.rejectedFlux),
      string.format("Confinement cost x%.3f",info.confinementCostMultiplier),
      not info.active and info.ignitionStatus and ("Ignition: "..info.ignitionStatus) or "",
      "Time left "..L.formatChaosETA(info),
      "Mod. burn "..materialRateText(info.conversionNB),
      "Mod. stored "..(info.moderatorStoredNB and string.format("%.3f mB",info.moderatorStoredNB/1000000) or "--"),
      "Mod. in core "..(info.moderatorNB and string.format("%.3f mB",info.moderatorNB/1000000) or "--")}
    for i,text in ipairs(left) do putDetail("chaosL"..i,3,i+2,lw-4,text,C.text,C.panel) end
    for i,text in ipairs(right) do putDetail("chaosR"..i,lw+3,i+2,W-lw-4,text,C.text,C.panel) end
    local x,y,w,h=detailBtnGeom()
    local label=info.operatingMode=="IDLING" and "RESUME" or info.active and "IDLE" or "IGNITE"
    if detailCache.action~=label then
      detailCache.action=label
      fillAt(x,y,w,h,C.bg,C.orange)
      writeAt(x+2,y+1,label,C.bg,C.orange)
    end
    putDetail("chaosCommand",lw+3,11,W-lw-4,r.statusMsg,C.orange,C.panel)
    return
  end
  local temp=r.efficiencyTemp or (syncMode and masterTemp or r.targetTemp)
  drawSetpoint(detailSliders.temp,"temp",temp,C.orange,not efficiency and (syncMode and masterTracksMax or not syncMode and r.tracksMaxTemp))
  drawSetpoint(detailSliders.field,"field",(efficiency and L.EFFICIENCY_FIELD or r.targetShield)*100,C.blue)
  if not r.info then return end
  local info=r.info; local c=r.calc; local status=info.status
  local lw=math.floor(W*0.55); local rw=W-lw
  local field, capacity, sampleTick = displayField(info)
  local fieldPct=safeDiv(field,capacity,0)
  local satPct  =safeDiv(info.energySaturation,info.maxEnergySaturation,0)
  local fuelLeft=clamp(1-safeDiv(info.fuelConversion,info.maxFuelConversion,0),0,1)
  local temp    =info.temperature
  local LX=3
  local valueWidth=13
  local labelWidth=11
  local barWidth=math.max(0,lw-5-labelWidth-valueWidth)
  local function statRow(id,row,lbl,val,vc,frac,fc)
    putDetail(id.."l",LX,row,labelWidth,lbl,C.muted,C.panel)
    putDetail(id.."v",LX+labelWidth,row,valueWidth,val,vc,C.panel)
    if frac then drawBar(detailCache,id.."bar",LX+labelWidth+valueWidth,row,barWidth,frac,fc) end
  end
  local row=3
  local statusText = r.shieldRampLabel and (status.." | "..r.shieldRampLabel) or status
  if r.temperatureCommand and r.temperatureCommand<r.targetTemp then
    statusText = string.format("%.1fC ramp | %s",r.temperatureCommand,r.shieldRampLabel or status)
  end
  putDetail("dstat",LX,row,lw-4,fit(statusText,lw-4),statusColor(status),C.panel)
  statRow("dtemp", row+1,"Temp",      string.format("%.1fC",temp),        tempColor(temp),clamp(temp/20000,0,1),tempColor(temp))
  statRow("dfield",row+2,"Field",     fieldPercent(fieldPct),fieldPct<r.targetShield*0.97 and C.red or C.green,fieldPct,C.blue)
  statRow("dsat",  row+3,"Saturation",string.format("%.1f%%",satPct*100), C.blue,satPct,C.blue)
  local exported,net,estimated=reactorPower(r,info)
  local prefix=estimated and "~" or ""
  statRow("dexport",row+4,"Export",prefix..L.formatRF(exported),C.green,nil,nil)
  statRow("dnet",row+5,"Net",prefix..L.formatRF(net),(net or 0)<0 and C.red or C.green,nil,nil)
  statRow("dfuel",row+6,"Fuel Left",string.format("%.1f%%",fuelLeft*100),fuelLeft<0.15 and C.red or C.text,fuelLeft,fuelLeft<0.15 and C.red or C.green)
  statRow("dburn",row+7,"Fuel use",fuelUseText(info),C.muted,nil,nil)
  local sampleLabel=sampleTick and string.format("End of tick %.0f",sampleTick) or "Live OC reading"
  putDetail("dfieldtick",LX,11,lw-4,sampleLabel,C.muted,C.panel)
  local cx=lw+3; local cw=rw-4; local crow=3
  local function cc(id,lbl,val,vc)
    putDetail(id,cx,crow,cw,fit(lbl..": "..tostring(val),cw),vc or C.text,C.panel); crow=crow+1
  end
  cc("cc1","ETA cutoff",L.formatETA(r.etaStopSec),C.yellow)
  cc("cc2","Field drain",L.formatRF(info.fieldDrainRate),C.orange)
  cc("cc3","Input command",L.formatRF(r.lastInGate or 0),C.blue)
  cc("cc4","Output command",L.formatRF(r.lastOutGate or 0),C.purple)
  cc("cc5","Field reserve",string.format("%.1f RF",c.fieldReserve or 0),C.blue)
  cc("cc6","Effective field",fieldPercent(safeDiv(c.effectiveFieldTarget or 0,capacity,0)),C.text)
  cc("cc7","Saturation error",string.format("%.0f RF",c.satError or 0),C.text)
  cc("cc8","Input gate",shortAddr(r.input_addr),C.muted)
  cc("cc9","Output gate",shortAddr(r.output_addr),C.muted)
  local btnX2,btnY2,btnW2,btnH2=detailBtnGeom()
  local isRunning2=status=="running" or status=="warming_up" or status=="charged"
  local btnLabel2=isRunning2 and "■  STOP REACTOR" or "▶  START REACTOR"
  local btnFg2,btnBg2=C.bg,isRunning2 and C.red or C.green
  if detailCache.action~=btnLabel2 then
    detailCache.action=btnLabel2
    fillAt(btnX2,btnY2,btnW2,btnH2,btnFg2,btnBg2)
    writeAt(btnX2+math.max(0,math.floor((btnW2-unicode.wlen(btnLabel2))/2)),btnY2+1,btnLabel2,btnFg2,btnBg2)
  end
  if detailCache.offset~=r.outputOffset then
    detailCache.offset=r.outputOffset
    drawDetailOffsetSlider(detailSliders.offset,r.outputOffset)
  end
end

--------------------------------------------------------------------------------
-- INPUT HANDLING
--------------------------------------------------------------------------------

local running=true

local function reactorAtFuelCutoff(r)
  if not r or r.interface then return false end
  local info = r and r.info
  if not info or not info.maxFuelConversion or info.maxFuelConversion <= 0 then return false end
  local fuelLimit=r.shutdownFuel and 1-r.shutdownFuel/info.maxFuelConversion or 1
  return safeDiv(info.fuelConversion, info.maxFuelConversion, 0)>=fuelLimit
end

local function stopOne(r)
  if not r then return end
  if r.info and r.info.phase=="chaos" then
    if r.info.active then pcall(r.reactor.setIdleMode,true) end
    return
  end
  pcall(function() r.reactor.stopReactor() end)
  pcall(function() L.rawSetGate(r.output_flux, 0) end)
  r.lastOutGate = 0

  -- Do NOT blindly zero the input gate while hot.
  -- During stopping/cooling the field still needs RF, and killing input here can collapse containment.
  local info = r.info
  local hot = info and (
    info.status == "running" or
    info.status == "warming_up" or
    info.status == "charged" or
    info.status == "stopping" or
    info.status == "cooling" or
    (tonumber(info.temperature) or 0) > 2000
  )

  if hot then
    local keepInput = math.max(0, r.calc and (r.calc.requiredInput or 0) or 0)
    if keepInput <= 0 then keepInput = math.max(0, r.lastInGate or 0) end
    if keepInput > 0 then
      pcall(function() L.rawSetGate(r.input_flux, keepInput) end)
      r.lastInGate = keepInput
    end
  else
    pcall(function() L.rawSetGate(r.input_flux, 0) end)
    r.lastInGate = 0
  end
end

local function startOne(r,deferActivation)
  if not r then return false end
  if r.info and r.info.phase=="chaos" then
    if r.info.active then
      local ok, accepted=pcall(r.reactor.setIdleMode,false)
      return ok and accepted
    end
    local ok, accepted=pcall(r.reactor.armIgnition)
    r.statusMsg=ok and accepted and "Supply ignition RF now" or "Ignition declined"
    return ok and accepted
  end
  if not r.interface and efficiency and r.info then
    local _,breakEven=L.efficiencyTarget(r.info)
    if breakEven or (r.efficiencyFinished and r.info.status~="cold") then return false end
    r.efficiencyFinished=nil
  end
  if reactorAtFuelCutoff(r) then
    stopOne(r)
    r.statusMsg = "Fuel cutoff — start blocked."
    return false
  end
  local s = r.info and r.info.status or "cold"
  local temp = r.info and r.info.temperature or 0
  if s == "running" then
    return true
  elseif s == "charged" or s == "warming_up" then
    if not deferActivation then pcall(r.reactor.activateReactor) end
  elseif s == "stopping" or s == "cooling" then
    if deferActivation then
      if s=="cooling" then pcall(r.reactor.chargeReactor) end
    elseif temp > 2000 then pcall(r.reactor.activateReactor)
    else                    pcall(r.reactor.chargeReactor) end
  else
    pcall(function() r.reactor.chargeReactor() end)
  end
  return true
end

local function scramReactors(reactors)
  follow.startingGroup=nil
  for _,r in ipairs(reactors or {}) do stopOne(r) end
end

local function ssuReactors(reactors,deferActivation)
  local group=deferActivation and {} or nil
  for _,r in ipairs(reactors or {}) do
    if startOne(r,deferActivation) and group then group[#group+1]=r end
  end
  return group and #group>0 and group or nil
end

local function activateFollowGroup()
  local group=follow.startingGroup
  if not group then return end
  local ready={}
  for _,r in ipairs(group) do
    local info=r.info
    if not info or r.error or reactorAtFuelCutoff(r) then return end
    if info.status~="running" then
      local charged=(info.status=="warming_up" or info.status=="charged")
        and info.energySaturation>=info.maxEnergySaturation/2
        and info.fieldStrength>=info.maxFieldStrength/2
      if not (charged or info.status=="stopping") or info.temperature<2000 then return end
      ready[#ready+1]=r
    end
  end
  for _,r in ipairs(ready) do
    local ok,activated=pcall(r.reactor.activateReactor)
    if not ok or not activated then return end
  end
  follow.startingGroup=nil
end

local function reactorNeedsControl(r)
  local info = r and r.info
  if not info then return false end

  local s = info.status
  if s == "running" or s == "warming_up" or s == "charged" or s == "stopping" or s == "cooling" then
    return true
  end

  if (tonumber(info.temperature) or 0) > 2000 then
    return true
  end

  local fieldPct = safeDiv(info.fieldStrength, info.maxFieldStrength, 0)
  if fieldPct > 0.001 then
    return true
  end

  return false
end

local function anyReactorNeedsControl(reactors)
  for _,r in ipairs(reactors or {}) do
    if reactorNeedsControl(r) then return true end
  end
  return false
end

local function requestSafeExit(reactors)
  follow.enabled=false
  clearFollowDispatch()
  if anyReactorNeedsControl(reactors) then
    safeExitRequested = true
    scramReactors(reactors)
    dynCache = {}
    return false
  end

  running = false
  return true
end

local function ptInSlider(x,y,sl)
  return y>=sl.y-2 and y<=sl.y+1 and x>=sl.x and x<sl.x+sl.w
end

local function commitSetpoint(edit,value,reactors)
  local r,kind=edit.reactor,edit.kind
  if kind=="fuel" then
    masterFuelTarget=tonumber(value)>0 and value or nil
    return
  end
  if kind=="confinement" or kind=="moderator" then
    for _,reactor in ipairs(r and {r} or reactors) do
      if reactor.info and reactor.info.phase=="chaos" then
        if kind=="confinement" then
          reactor.interface.confinementTarget=value
        else
          local ok, accepted=pcall(reactor.interface.setModeratorDrip,value)
          reactor.statusMsg=ok and accepted and "" or "Moderator rate must be an integer from 0 to 9223372036854775807"
        end
      end
    end
    return
  end
  if kind=="field" then value=value/100 end
  if r and not syncMode then
    local box=detailSliders[kind]
    value=clamp(value,box.min,box.max)
    if kind=="temp" then
      r.tracksMaxTemp=false
      r.targetTemp=value
    else
      r.targetShield=value
    end
  elseif kind=="temp" then
    masterTracksMax=false
    updateMasterTemperatureCap(reactors)
    masterTemp=clamp(value,MASTER_TEMP_MIN,masterTempCap)
    if syncMode then for _,reactor in ipairs(reactors) do reactor.targetTemp=masterTemp end end
  else
    masterShield=clamp(value,masterFieldMin,1.0)
    if syncMode then for _,reactor in ipairs(reactors) do reactor.targetShield=masterShield end end
  end
end

local function handleMasterTouch(x,y,reactors)
  local button
  for i=1,5 do
    local box=masterButton(i)
    if ptIn(x,y,box.x,box.y,box.w,box.h) then button=i; break end
  end
  if button==1 then
    ssuReactors(reactors)
    return
  elseif button==2 then
    follow.enabled=false
    clearFollowDispatch()
    scramReactors(reactors)
    return
  elseif button==3 then
    syncMode=not syncMode
    if syncMode then
      local lowestCommand
      for _,r in ipairs(reactors) do
        if r.info and r.info.status=="running" then
          local command = r.temperatureCommand or r.targetTemp
          lowestCommand = math.min(lowestCommand or command,command)
        end
      end
      syncTemperature = {temperatureCommand=lowestCommand}
      local r1=reactors[1]
      if r1 then
        masterTracksMax=r1.tracksMaxTemp or false
        updateMasterTemperatureCap(reactors)
        if not masterTracksMax then masterTemp=math.min(r1.targetTemp,masterTempCap) end
        masterShield=r1.targetShield
        for _,r in ipairs(reactors) do r.targetTemp=masterTemp; r.targetShield=masterShield end
      end
    else
      if follow.enabled then
        for _,r in ipairs(reactors) do r.targetTemp=masterTemp end
      end
      clearFollowDispatch()
      follow.lastPoll,follow.sourceTime=nil,nil
      for _,r in ipairs(reactors) do r.tracksMaxTemp=masterTracksMax end
      updateMasterTemperatureCap(reactors)
    end
    return
  elseif button==4 then
    efficiency=false
    local enabled=not follow.enabled
    if not enabled then resetFollowLink() end
    follow={enabled=enabled,status=enabled and "Looking for RF meter" or "Off"}
    return
  elseif button==5 then
    efficiency=not efficiency
    if efficiency then
      resetFollowLink()
      clearFollowDispatch()
      follow={enabled=false,status="Off"}
      for _,reactor in ipairs(reactors) do
        reactor.efficiencyFinished,reactor.efficiencyLowSince=nil,nil
      end
    end
    return
  end
  for _,r in ipairs(reactors) do
    if r.interface then
      local box=masterSetpoint("fuel")
      if ptIn(x,y,box.x,box.y-1,box.w,2) then
        setpointEdit={kind="fuel",text=""}
        return
      end
      break
    end
  end
  for _,kind in ipairs({"temp","field"}) do
    local box=masterSetpoint(kind)
    if ptIn(x,y,box.x,box.y,box.w,1) then
      local editKind=allChaos(reactors) and (kind=="temp" and "confinement" or "moderator") or kind
      setpointEdit={kind=editKind,text=""}
      return
    end
  end
  -- Pager
  if ptIn(x,y,layout.pagerPrev.x,layout.pagerY,layout.pagerPrev.w,1) and currentPage>1 then
    currentPage=currentPage-1; tileFrameDrawn={}; dynCache={}
    fillAt(1,2,layout.tileW,H-2,C.text,C.bg); return
  end
  if ptIn(x,y,layout.pagerNext.x,layout.pagerY,layout.pagerNext.w,1) then
    local pages=totalPages(reactors)
    if currentPage<pages then
      currentPage=currentPage+1; tileFrameDrawn={}; dynCache={}
      fillAt(1,2,layout.tileW,H-2,C.text,C.bg)
    end
    return
  end
  -- Tile click → detail
  local pageReactors=reactorsOnPage(reactors,currentPage)
  for slot,r in ipairs(pageReactors) do
    local tile=layout.tiles[slot]
    if tile and ptIn(x,y,tile.x,tile.y,tile.w,tile.h) then
      DETAIL_OPEN=true; selectedReactor=r
      buildDetailLayout(r); detailCache={}; r.detailPhase=nil; drawDetailView(r); return
    end
  end
end

local function handleDetailTouch(x,y,r)
  local sl=detailSliders
  local btnX,btnY,btnW,btnH=detailBtnGeom()
  if ptIn(x,y,btnX,btnY,btnW,btnH) then
    if r.info and r.info.phase=="chaos" then
      if r.info.active and r.info.operatingMode~="IDLING" then stopOne(r) else startOne(r) end
      detailCache={}; return
    end
    local s=r.info and r.info.status or "cold"
    if s=="running" or s=="warming_up" or s=="charged" then
      follow.enabled=false
      clearFollowDispatch()
      stopOne(r)
    else startOne(r) end
    detailCache={}; return
  end
  if ptIn(x,y,W-12,btnY+1,10,1) then
    DETAIL_OPEN=false; selectedReactor=nil
    dynCache={}; tileFrameDrawn={}; masterPanelFrameDrawn=false
    setColor(C.text,C.bg); gpu.fill(1,1,W,H," ")
    fillAt(1,1,W,1,C.text,C.panel2)
    writeAt(2,1," Draconic Control"..(dangerMode and "  /  Advanced" or ""),C.text,C.panel2)
    return
  end
  if r.info and r.info.phase=="chaos" then
    for field,kind in pairs({temp="confinement",field="moderator"}) do
      local box=sl[field]
      if ptIn(x,y,box.x,box.y,box.w,1) then
        setpointEdit={kind=kind,text="",reactor=r}
        return
      end
    end
    return
  end
  for _,kind in ipairs({"temp","field"}) do
    local box=sl[kind]
    if ptIn(x,y,box.x,box.y,box.w,1) then
      setpointEdit={kind=kind,text="",reactor=r}
      return
    end
  end
  if ptInSlider(x,y,sl.offset) then
    detailDragging="offset"
    local v=sl.offset.min+(x-sl.offset.x)/(sl.offset.w-1)*(sl.offset.max-sl.offset.min)
    r.outputOffset=clamp(math.floor(v/sl.offset.step+0.5)*sl.offset.step,sl.offset.min,sl.offset.max)
    detailDragAnchorX=x; detailDragAnchorVal=r.outputOffset; return
  end
end

local function handleDetailDrag(x,y,r)
  if not detailDragging then return end
  local sl=detailSliders.offset
  r.outputOffset=clamp(detailDragAnchorVal+(x-detailDragAnchorX)*sl.step,sl.min,sl.max)
end

local function handleKey(char, code, reactors)
  char = tonumber(char) or 0
  code = tonumber(code) or 0
  local c = (char >= 32 and char < 127) and string.lower(string.char(char)) or ""
  local completesMax=setpointEdit and setpointEdit.kind=="temp" and setpointEdit.text=="ma" and c=="x"
  if setpointEdit and (c~="x" or completesMax) and c~="q" then
    local text=setpointEdit.text
    if code==1 then
      setpointEdit=nil
    elseif code==28 or code==156 then
      local value=tonumber(text)
      if setpointEdit.kind=="fuel" then
        if value and value>=0 and value<=9223372036854 and text:match("^%d+%.?%d*$")
            and #(text:match("%.(%d*)$") or "")<=6 then
          commitSetpoint(setpointEdit,text,reactors)
          setpointEdit=nil
        end
      elseif setpointEdit.kind=="moderator" then
        if text:match("^%d+$") then commitSetpoint(setpointEdit,text,reactors); setpointEdit=nil end
      elseif setpointEdit.kind=="confinement" and text=="auto" then
        commitSetpoint(setpointEdit,nil,reactors)
        setpointEdit=nil
      elseif setpointEdit.kind=="confinement" then
        if value and value>=0 and value<=100 then
          commitSetpoint(setpointEdit,value,reactors)
          setpointEdit=nil
        end
      elseif value then
        commitSetpoint(setpointEdit,value,reactors)
        setpointEdit=nil
      elseif setpointEdit.kind=="temp" and text=="max" then
        if setpointEdit.reactor and not syncMode then
          setpointEdit.reactor.tracksMaxTemp=true
        else
          masterTracksMax=true
        end
        updateMasterTemperatureCap(reactors)
        setpointEdit=nil
      end
    elseif code==14 then
      setpointEdit.text=text:sub(1,-2)
    elseif setpointEdit.kind=="temp" and c~="" and ("max"):sub(1,#text+1)==text..c then
      setpointEdit.text=text..c
    elseif setpointEdit.kind=="confinement" and c~="" and ("auto"):sub(1,#text+1)==text..c then
      setpointEdit.text=text..c
    elseif setpointEdit.kind=="fuel" then
      if #text<20 and (c:match("^%d$") or c=="." and not text:find(".",1,true)) then
        setpointEdit.text=text..c
      end
    elseif setpointEdit.kind=="moderator" then
      if #text<19 and c:match("^%d$") then setpointEdit.text=text..c end
    elseif not text:find("%a") and #text<12 and (c:match("^%d$") or (c=="." and not text:find(".",1,true))
        or (c=="-" and text=="")) then
      setpointEdit.text=text..c
    end
    return
  end
  setpointEdit=nil
  if c=="q" then requestSafeExit(reactors); return end

  if not DETAIL_OPEN then
    if c=="s" then ssuReactors(reactors); dynCache={}; return end
    if c=="x" then
      follow.enabled=false
      clearFollowDispatch()
      scramReactors(reactors); dynCache={}; return
    end
    -- Left/right arrow keys for paging. OC sends these as key codes, not printable chars.
    if code==203 and currentPage>1 then
      currentPage=currentPage-1; tileFrameDrawn={}; dynCache={}
      fillAt(1,2,layout.tileW,H-2,C.text,C.bg)
    elseif code==205 or code==15 or c=="\t" then
      local pages=totalPages(reactors)
      if currentPage<pages or (pages>1 and (code==15 or c=="\t")) then
        currentPage=currentPage%pages+1; tileFrameDrawn={}; dynCache={}
        fillAt(1,2,layout.tileW,H-2,C.text,C.bg)
      end
    end
    return
  end

  if DETAIL_OPEN and selectedReactor then
    local r=selectedReactor; local sl=detailSliders
    if c=="s" then
      if r.info then
        local s=r.info.status
        if s=="running" or s=="warming_up" or s=="charged" then
          follow.enabled=false
          clearFollowDispatch()
          stopOne(r)
        else startOne(r) end
      end
    elseif c=="x" then
      follow.enabled=false
      clearFollowDispatch()
      stopOne(r)
    elseif c=="," or c=="." then
      local delta=c=="." and sl.temp.step or -sl.temp.step
      commitSetpoint({kind="temp",reactor=r},r.targetTemp+delta,reactors)
    elseif c=="[" then r.targetShield=clamp(r.targetShield-sl.field.step, sl.field.min, sl.field.max)
    elseif c=="]" then r.targetShield=clamp(r.targetShield+sl.field.step, sl.field.min, sl.field.max)
    elseif c=="-" then r.outputOffset=clamp(r.outputOffset-sl.offset.step,sl.offset.min,sl.offset.max)
    elseif c=="=" then r.outputOffset=clamp(r.outputOffset+sl.offset.step,sl.offset.min,sl.offset.max)
    elseif c=="0" then r.outputOffset=0
    end
  end
end

--------------------------------------------------------------------------------
-- RESTORE
--------------------------------------------------------------------------------

local function restoreScreen(reactors)
  if logHandle then pcall(function() logHandle:close() end) end
  if reactors then
    for _,r in ipairs(reactors) do
      if r.info and r.info.phase=="chaos" then
        pcall(r.interface.stopEfficiency)
        if r.info.active then pcall(r.reactor.setIdleMode,true) end
      else
      pcall(function() L.rawSetGate(r.output_flux,0) end)

      -- Last-resort safety: only zero input when the reactor no longer needs field control.
      -- If this is ever reached while hot, leave/restore input instead of starving containment.
      if reactorNeedsControl and reactorNeedsControl(r) then
        local keepInput = math.max(0, r.calc and (r.calc.requiredInput or 0) or 0)
        if keepInput <= 0 then keepInput = math.max(0, r.lastInGate or 0) end
        if keepInput > 0 then
          pcall(function() L.rawSetGate(r.input_flux, keepInput) end)
        end
      else
        pcall(function() L.rawSetGate(r.input_flux, 0) end)
      end
      end
    end
  end
  restoreMirrors()
  gpu.setForeground(savedFg or 0xFFFFFF)
  gpu.setBackground(savedBg or 0x000000)
  term.clear()
end

--------------------------------------------------------------------------------
-- MAIN
--------------------------------------------------------------------------------

local tailGpu       = nil
local tailLastSize  = 0
local tailLines     = {}
local tailFs        = nil
local tailMaxLines  = 1200

local function tailFit(text, width)
  text = tostring(text or "")
  if width <= 0 then return "" end
  if #text > width then return text:sub(1, math.max(1, width - 1)) .. "…" end
  return text .. string.rep(" ", width - #text)
end

local function tailDraw()
  if not tailGpu then return end
  local ok = pcall(function()
    local rw, rh = tailGpu.getResolution()
    rw, rh = tonumber(rw) or 80, tonumber(rh) or 25
    tailGpu.setBackground(0x000000)
    tailGpu.setForeground(0xFFFFFF)
    tailGpu.fill(1, 1, rw, rh, " ")
    tailGpu.setForeground(0x4FC3F7)
    tailGpu.set(2, 1, tailFit("dcmaster live log — /home/dc18_log.txt", math.max(1, rw - 2)))
    tailGpu.setForeground(0x5A6A8A)
    tailGpu.set(2, 2, tailFit("Redux renders this display directly.", math.max(1, rw - 2)))
    tailGpu.setForeground(0xFFFFFF)
    local usable = math.max(0, rh - 3)
    local first = math.max(1, #tailLines - usable + 1)
    local y = 4
    for i = first, #tailLines do
      if y > rh then break end
      tailGpu.set(1, y, tailFit(tailLines[i], rw))
      y = y + 1
    end
  end)
  if not ok then tailGpu = nil end
end

local function tailAppend(chunk)
  chunk = tostring(chunk or "")
  chunk = chunk:gsub("\r\n", "\n"):gsub("\r", "\n")
  if chunk == "" then return end
  for line in (chunk .. "\n"):gmatch("(.-)\n") do
    tailLines[#tailLines + 1] = line
  end
  while #tailLines > tailMaxLines do table.remove(tailLines, 1) end
end

local function launchTailOnSecondScreen()
  -- Disabled: automatic second-screen tailing was causing paste/string corruption on OpenComputers.
  return
end

local function updateTailScreen()
  return
end

local function drawMasterHeader(reactors)
  fillAt(1,1,W,H,C.text,C.bg)
  fillAt(1,1,W,1,C.text,C.panel2)
  writeAt(2,1," Draconic Control"..(dangerMode and "  /  Advanced" or ""),C.text,C.panel2)
  writeAt(W-12,1,fit(string.format("%d reactor%s",#reactors,#reactors==1 and "" or "s"),13),C.muted,C.panel2)
end

local function redrawAfterResize(reactors)
  buildLayout()
  currentPage=math.min(currentPage,totalPages(reactors))
  dynCache,detailCache,tileFrameDrawn={},{},{}
  masterPanelFrameDrawn=false
  if DETAIL_OPEN and selectedReactor then
    buildDetailLayout(selectedReactor)
    selectedReactor.detailPhase=nil
    drawDetailView(selectedReactor)
  else
    drawMasterHeader(reactors)
  end
end

local function main()
  local interfaces, bridge = {}
  if not dc18Stock and component.list("chaos_reactor_interface",true)() then
    local path = "/home/dc18_interface.lua"
    if not require("filesystem").exists(path) then
      path = assert(package.searchpath("dc18_interface", package.path))
    end
    bridge = dofile(path)
    interfaces = bridge.collect(component,dc18Address)
    if dc18Address then assert(#interfaces > 0,"No eligible linked Chaos Interface matches that address.") end
  end
  running=true
  openLog()
  launchTailOnSecondScreen()

  local gates  = collectGates()
  local rcomps = collectReactors()

  if #rcomps+#interfaces==0 then error("No controllable reactors found.") end
  if #rcomps>MAX_REACTORS then
    print(string.format("Found %d reactors, capping at %d.",#rcomps,MAX_REACTORS))
    while #rcomps>MAX_REACTORS do table.remove(rcomps) end
  end
  if #gates < #rcomps*2 then
    error(string.format("Need %d flux gates for %d reactors, only found %d.",#rcomps*2,#rcomps,#gates))
  end

  local CACHE_FILE="/home/dc18_gates.cfg"
  local fs    =require("filesystem")
  local serial=require("serialization")

  local function loadCache()
    if not fs.exists(CACHE_FILE) then return nil end
    local f=io.open(CACHE_FILE,"r"); if not f then return nil end
    local ok,data=pcall(serial.unserialize,f:read("*a")); f:close()
    if not ok or type(data)~="table" then return nil end; return data
  end
  local function saveCache(assignment,gates,rcomps)
    local data = { reactors = {}, gates = {}, assignment = {} }

    for i, rc in ipairs(rcomps) do
      data.reactors[i] = rc.address
    end

    for i, g in ipairs(gates) do
      data.gates[i] = g.address
    end

    for i, a in ipairs(assignment) do
      data.assignment[i] = {
        input = a.input,
        output = a.output
      }
    end

    local f = io.open(CACHE_FILE, "w")
    if f then
      f:write(serial.serialize(data))
      f:close()
    end
  end

  local function resolveCache(cache,gates,rcomps)
    if not cache or type(cache.reactors)~="table" or type(cache.gates)~="table"
        or type(cache.assignment)~="table" or #cache.reactors~=#rcomps then
      return nil
    end

    local reactorsByAddress, gateIndices = {}, {}
    for _,rc in ipairs(rcomps) do reactorsByAddress[rc.address] = rc end
    for i,g in ipairs(gates) do gateIndices[g.address] = i end

    local resolved, orderedReactors, usedGates = {}, {}, {}
    for i,address in ipairs(cache.reactors) do
      local rc = reactorsByAddress[address]
      local saved = cache.assignment[i]
      if not rc or type(saved)~="table" then return nil end

      local input = gateIndices[cache.gates[saved.input]]
      local output = gateIndices[cache.gates[saved.output]]
      if not input or not output or input==output or usedGates[input] or usedGates[output] then
        return nil
      end

      resolved[i] = {input=input,output=output}
      orderedReactors[i] = rc
      reactorsByAddress[address] = nil
      usedGates[input], usedGates[output] = true, true
    end
    if #resolved~=#rcomps then return nil end
    return resolved, orderedReactors
  end

  local displayCount, mirrorIssue = mirrorDisplay.start()
  logSetup(string.format("Mirrors: %d/%d screens%s",displayCount,mirrorLimit,
    mirrorIssue and (" ("..mirrorIssue..")") or ""))
  buildLayout(); gpu.setResolution(W,H)

  local assignment, savedReactorOrder=resolveCache(loadCache(),gates,rcomps)
  if #rcomps==0 then assignment={} end
  local forceManual = true
  local previousAssignment
  if assignment and savedReactorOrder then
    rcomps=savedReactorOrder
    term.clear(); term.setCursor(1,1)
    print("dcmaster: loaded saved gate assignment.")
    for i,a in ipairs(assignment) do
      print(string.format("  Reactor %d: input=gate#%d  output=gate#%d",i,a.input,a.output))
    end
    print()
    print("Press A to auto-detect, R for manual setup, or wait 3s to continue...")
    local ev={event.pull(3,"key_down")}
    if ev[1]=="key_down" then
      local ch=(ev[3] and ev[3]>=32 and ev[3]<127) and string.lower(string.char(ev[3])) or ""
      if ch=="a" then
        forceManual=false
        previousAssignment=assignment
        assignment=nil
      elseif ch=="r" then
        assignment=nil
        forceManual=true
      end
    end
  end

  local reason, detected
  while not assignment do
    if not forceManual then
      print("Detecting reactor gates...")
      logSetup(string.format("Probing %d reactors and %d gates",#rcomps,#gates))
      fillAt(1,1,W,H,C.text,C.bg)
      writeAt(2,1,"Detecting reactor gates...",C.text,C.bg)
      assignment,reason,detected=autoAssign(gates,rcomps)
      if assignment then print("Detected all input and output gates.")
      else
        print("Automatic setup: "..tostring(reason))
        logSetup(tostring(reason))
        if previousAssignment then
          print("Keeping the saved gate assignment.")
          assignment=previousAssignment
        end
      end
    end
    assignment=assignment or manualAssign(gates,rcomps,reason,detected)
    if assignment then saveCache(assignment,gates,rcomps) end
    forceManual=false
  end

  local reactors={}
  for i,rc in ipairs(rcomps) do
    local a=assignment[i]; local ig=gates[a.input]; local og=gates[a.output]
    reactors[i]=newReactor(i,rc.proxy,ig.proxy,og.proxy,ig.address,og.address)
  end

  for _,endpoint in ipairs(interfaces) do
    if #reactors >= MAX_REACTORS then break end
    local proxy,input,output=bridge.attach(endpoint)
    local r=newReactor(#reactors+1,proxy,input,output,endpoint.address,endpoint.address)
    r.interface=endpoint
    reactors[#reactors+1]=r
  end

  allReactors=reactors
  buildLayout(); gpu.setResolution(W,H)
  drawMasterHeader(reactors)

  local DRAW_INTERVAL,LOG_INTERVAL=0.125,0.25
  local lastDraw,lastLog=0,0

  local function doDraw()
    if DETAIL_OPEN and selectedReactor then
      updateDetailDynamic(selectedReactor)
    else
      local pageReactors=reactorsOnPage(reactors,currentPage)
      for slot,r in ipairs(pageReactors) do
        if layout.tiles[slot] then drawTile(r,layout.tiles[slot]) end
      end
      drawMasterPanel(reactors)
      drawPager(reactors,currentPage)
    end
  end

  local YIELD_CHECK_INTERVAL = 0.05
  local lastYield = computer.uptime()
  local dragScreen,dragPlayer

  local function pullAndHandle()
    -- OpenOS computer.pullSignal dispatches listeners and Ctrl+C, and unlike
    -- event.pull(0) it always enters the kernel pull at least once.
    local ev={computer.pullSignal(0)}; local name=ev[1]
    lastYield = computer.uptime()
    local screen = ev[2]
    local controlScreen = mirrorDisplay.accepts(screen)
    if name=="key_down" or (controlScreen and (name=="touch" or name=="drag")) then lastDraw=-math.huge end
    if name=="touch" and controlScreen then
      dragScreen,dragPlayer=screen,ev[6]
      detailDragging,setpointEdit=nil,nil
      local x,y=ev[3],ev[4]
      if DETAIL_OPEN and selectedReactor then handleDetailTouch(x,y,selectedReactor)
      else handleMasterTouch(x,y,reactors) end
    elseif name=="drag" and controlScreen and screen==dragScreen and ev[6]==dragPlayer then
      if DETAIL_OPEN and selectedReactor then
        handleDetailDrag(ev[3],ev[4],selectedReactor)
      end
    elseif name=="drop" and screen==dragScreen and ev[6]==dragPlayer then
      detailDragging,dragScreen,dragPlayer=nil,nil,nil
    elseif name=="modem_message" then receiveFollowSample(ev,lastYield)
    elseif name=="component_removed" and followLink.modem and ev[2]==followLink.modem.address then
      resetFollowLink()
      follow.lastPoll=nil
    elseif name=="key_down" then handleKey(ev[3],ev[4],reactors)
    elseif name=="screen_resized" and controlScreen then
      if not mirrorDisplay.resize(screen) then return end
      redrawAfterResize(reactors)
    elseif name=="interrupted" then requestSafeExit(reactors)
    end
  end

  local function yieldIfDue()
    if computer.uptime()-lastYield >= YIELD_CHECK_INTERVAL then pullAndHandle() end
  end

  while running do
    local controlStart=computer.uptime()
    local sharedTemp = not efficiency and syncMode and syncedTemperatureCommand(reactors) or nil
    local batch=follow.exportCaps and {limit=L.MAX_GATE_FLOW} or nil
    for i,r in ipairs(reactors) do
      tickReactor(r,sharedTemp,batch)
      if i < #reactors then yieldIfDue() end
      if not running then break end
    end
    if batch then
      local limit=running and follow.exportCaps and batch.limit or 0
      for _,apply in ipairs(batch) do apply(limit) end
    end
    tickCount=tickCount+1
    if not follow.enabled or not syncMode or safeExitRequested then follow.startingGroup=nil end
    if running then activateFollowGroup() end

    if running and safeExitRequested then
      for _,r in ipairs(reactors) do
        stopOne(r)
        yieldIfDue()
        if not running then break end
      end
      if not anyReactorNeedsControl(reactors) then running = false end
    end

    if running then
      pullAndHandle()
      if running and follow.enabled and not safeExitRequested then
        updateFollow(reactors,ssuReactors,scramReactors)
      end
    end

    local now=computer.uptime()
    if running and now-lastDraw>=DRAW_INTERVAL then
      lastDraw=now
      doDraw()
      computer.flushDisplay()
      yieldIfDue()
    end
    if running and now-lastLog>=LOG_INTERVAL then
      lastLog=now
      updateMasterTemperatureCap(reactors)
      updateTailScreen()
      if logHandle then
        for _,r in ipairs(reactors) do
          if r.info and not r.error then logVerbose(r) end
          yieldIfDue()
          if not running then break end
        end
        logHandle:flush()
      end
    end
    if running and computer.uptime()==controlStart then computer.controlBarrier() end
  end

  restoreScreen(reactors)
end

local ok,err=xpcall(main,debug.traceback)
resetFollowLink()
if not ok then
  restoreMirrors()
  pcall(function() gpu.setForeground(0xFFFFFF); gpu.setBackground(0x000000); term.clear() end)
  print("DC18 crashed:"); print(tostring(err))
else
  print("DC18 closed.")
end
if not component.list("chaos_reactor_interface",true)() or dc18Stock then
print("Log: "..LOG_FILE)
print("Keys: S=start  X=SCRAM  Q/Ctrl+C=safe quit/defer  ◀▶=page  ,./[]=nudge  -/=/0=offset")
end
]=],
  ["/home/dc18lib.lua"] = [=[
--[[
  dclib.lua — shared control math library for dc1 and dcmaster
  Require this from both scripts: local dclib = require("dclib")
]]

local M = {}

M.MAX_GATE_FLOW      = 2147000000
M.WARMUP_INPUT_RF_T  = 5000000
M.PROBE_INPUT_RF_T   = 1
M.PROBE_TICK_S       = 0.05
M.MC_TICKS_PER_S     = 20
M.FUEL_CUTOFF        = 0.875
-- EMA_ALPHA removed: output gate is set directly each tick, no smoothing.

function M.safeDiv(a, b, fb)
  a, b = tonumber(a) or 0, tonumber(b) or 0
  if b == 0 then return fb or 0 end
  return a / b
end

function M.clamp(v, lo, hi)
  v = tonumber(v) or lo
  if v ~= v then return lo end
  return math.max(lo, math.min(hi, v))
end

local function equilibriumSaturation(targetTempExpo)
  local term1      = 1334.1 - (3 * targetTempExpo)
  local term2      = (1200690 - (2700 * targetTempExpo))^2
  local inner      = (-4*term1^3 + term2)
  local sqrtInner  = inner >= 0 and inner^0.5 or 0
  local term3      = ((-1350*targetTempExpo) + sqrtInner/2 + 600345)^(1/3)
  local targetNegCSat = -(term1/(3*term3)) - (term3/3)
  return M.clamp(1 - targetNegCSat / 99, 0, 1)
end

-- Compare measured heat rise with both possible saturation phases. The
-- temperature reported by DE is quantized, so average the inferred fraction.
function M.observeThermalPhase(previous, info)
  if info.status ~= "running" or not info.phaseSaturation or not info.fieldSampleTick
      or info.maxEnergySaturation <= 0 or info.maxFuelConversion <= 0 then return nil end
  local tick = info.fieldSampleTick
  if previous and tick == previous.tick then return previous end
  local fraction = previous and previous.fraction or 0
  if previous and tick == previous.tick + 1 and info.generationRate >= 1000 then
    local conversion = M.clamp((info.fuelConversion - math.max(0, info.fuelConversionRate or 0) / 1e6)
      / info.maxFuelConversion, 0, 1) * 1.3 - 0.3
    local scaled = math.min(previous.temperature / 200, 99)
    local resistance = scaled^4 / (100 - scaled)
    local capacity = info.maxEnergySaturation
    local function expo(saturation)
      local n = 99 * (1 - M.clamp(saturation / capacity, 0, 1))
      return n^3 / (100 - n) + 444.7
    end
    local after = expo(previous.saturation)
    local before = expo(info.energySaturation - info.generationRate)
    local separation = before - after
    if separation >= 20 then
      local observed = (info.temperature - previous.temperature) * 1000
        + resistance * (1 - conversion) - conversion * 1000
      local measurement = (observed - after) / separation
      if measurement >= -0.25 and measurement <= 1.25 then
        fraction = fraction + 0.08 * (M.clamp(measurement, 0, 1) - fraction)
      end
    end
  end
  return {tick=tick, temperature=info.temperature, saturation=info.energySaturation, fraction=fraction}
end

M.EFFICIENCY_FIELD = 0.05

function M.efficiencyTarget(info)
  if info.maxFuelConversion <= 0 then return 8000, false end
  local conversion = M.clamp(info.fuelConversion / info.maxFuelConversion, 0, 1) * 1.3 - 0.3
  local negativeSaturation = 0.99 -- 99% energy saturation, where minimum field drain begins.
  local heat = negativeSaturation^3 / (100 - negativeSaturation) + 444.7 + 1000 * conversion
  local lo, hi = 8000, 19800
  if (1 - conversion) * 40^4 / 60 >= heat then return lo, false end
  while hi - lo > 0.001 do
    local middle = (hi + lo) / 2
    local scaled = middle / 200
    if (1 - conversion) * scaled^4 / (100 - scaled) < heat then lo = middle else hi = middle end
  end
  local temperature = (hi + lo) / 2
  local drain = 1 + 0.0000025 * (temperature - 8000)^2
  local injector = (1 - M.EFFICIENCY_FIELD) * M.clamp(1 - math.max(0, temperature - 15000) / 10000, 0, 1)
  -- Divide generation and input requirement by their common base RF rate.
  local breakEven = (1 + 2 * conversion) * 10.923556 * injector <= drain
  return temperature, breakEven
end

function M.computeControl(info, targetTemp, targetShield, multiplier, nextFieldDrain)
  if not info then return {} end

  local targetTemp50  = math.min((targetTemp / 10000) * 50, 99)
  local convLVL       = (M.safeDiv(info.fuelConversion, info.maxFuelConversion, 0) * 1.3) - 0.3

  local targetTempResist = (targetTemp50^4) / (100 - targetTemp50)
  local targetTempExpo   = -(targetTempResist * convLVL) - 1000*convLVL + targetTempResist

  local targetCoreSat = equilibriumSaturation(targetTempExpo)
  -- The thermal equation uses pre-generation saturation. DE's phase
  -- sample includes generation, so compare against a target in that phase.
  local generated = (info.thermalPhase or 0) * math.max(0, info.generationRate or 0)
  local capacityRF = info.maxEnergySaturation
  local targetSat = math.min(capacityRF, targetCoreSat * capacityRF + generated)
  local satError = info.energySaturation - targetSat

  local tempDrainFactor = 0
  local t = info.temperature
  if     t > 8000 then tempDrainFactor = 1 + (t-8000)^2 * 0.0000025
  elseif t > 2000 then tempDrainFactor = 1
  elseif t > 1000 then tempDrainFactor = (t-1000)/1000
  end

  -- A phase-aligned DE core starts each tick at its previous post-drain field.
  local field = info.fieldStrength
  local capacity = info.maxFieldStrength
  if info.fieldSampleAfterDrain and info.fieldSampleStrength
      and info.fieldSampleCapacity and info.fieldSampleCapacity > 0 then
    field = info.fieldSampleStrength
    capacity = info.fieldSampleCapacity
  end
  local fsError = capacity * targetShield - field
  local headroom = capacity - field
  local thermalEfficiency = M.clamp(1 - math.max(0, t - 15000) / 10000, 0, 1)
  local packetEfficiency = 1
  if (info.fieldTickPackets or 0) > 0 and info.fieldTickStart and info.fieldTickCredit
      and info.fieldTickInputRF and info.fieldTickInputRF > 0 and capacity > 0 then
    local startHeadroom = math.max(0, capacity - info.fieldTickStart)
    local unpenalizedCredit = math.min(info.fieldTickInputRF * startHeadroom / capacity, startHeadroom)
    local measured = M.safeDiv(info.fieldTickCredit, unpenalizedCredit, thermalEfficiency)
    if info.fieldTickPackets == 1 and math.abs(measured - thermalEfficiency) <= 0.000001 then
      -- A single delivery resolves temperature more finely than the OC reading.
      thermalEfficiency = M.clamp(measured, 0, 1)
    elseif info.status == "running" and info.fieldTickPackets > 1 and thermalEfficiency > 0
        and info.fieldTickCredit > 0 and info.fieldTickCredit < startHeadroom * 0.9
        and info.fieldTickInputRF <= capacity then
      -- Each delivery has less headroom than the previous one, even within a tick.
      packetEfficiency = M.clamp(measured / thermalEfficiency, 0.6, 1)
    end
  end
  local commandDrain = nextFieldDrain or info.fieldDrainRate
  local injectorEfficiency = thermalEfficiency * packetEfficiency * M.safeDiv(headroom, capacity, 0)
  local inputLimit = capacity
  local plannedCredit = commandDrain + fsError
  local legacyInputLimited = capacity > 0
      and math.max(info.fieldDrainRate, plannedCredit) >= capacity * injectorEfficiency
  if info.fieldTopUp then
    injectorEfficiency = math.max(0.05, thermalEfficiency)
    inputLimit = capacity / injectorEfficiency
    plannedCredit = math.max(commandDrain, info.fieldDrainRate) + fsError
  end
  local reqInput = M.clamp(M.safeDiv(info.fieldDrainRate, injectorEfficiency, 0), 0, inputLimit)
  local inputCmd = M.clamp(M.safeDiv(plannedCredit, injectorEfficiency, 0), 0, inputLimit)
  if info.fieldTopUp then reqInput,inputCmd = math.ceil(reqInput),math.ceil(inputCmd) end

  local saturationAdvance = 0
  if info.status == "running" and info.phaseSaturation and info.maxFuelConversion > 0 then
    -- Reserve the growth in the saturation target over the next tick of fuel burn.
    local convertedNext = math.min(info.maxFuelConversion,
      info.fuelConversion + math.max(0, info.fuelConversionRate or 0) / 1000000)
    local nextConversion = convertedNext / info.maxFuelConversion * 1.3 - 0.3
    local nextExpo = targetTempResist * (1 - nextConversion) - 1000 * nextConversion
    saturationAdvance = math.min(capacityRF, equilibriumSaturation(nextExpo) * capacityRF + generated) - targetSat
  end
  local outputNeeded = math.min(satError - saturationAdvance, info.maxEnergySaturation / 40)
    + (info.generationRate or 0)

  return {
    satError           = satError,
    saturationAdvance  = saturationAdvance,
    thermalEfficiency  = thermalEfficiency,
    fieldStrengthError = fsError,
    requiredInput      = reqInput,
    outputNeeded       = outputNeeded,
    inputCommand       = inputCmd,
    legacyInputLimited = legacyInputLimited,
    targetCoreSat      = targetCoreSat,
    tempDrainFactor    = tempDrainFactor,
    convLVL            = convLVL,
    targetTempResist   = targetTempResist,
  }
end

function M.readInfo(reactor)
  local ok, s = pcall(function() return reactor.getReactorInfo() end)
  if not ok or not s then return nil end
  return {
    phase               = s.phase,
    supportsDraconicFieldTopUp = s.supportsDraconicFieldTopUp == true,
    serverTick          = tonumber(s.serverTick),
    operatingMode       = tostring(s.operatingMode or ""),
    ignitionStatus      = s.ignitionStatus,
    remainingTicks      = tonumber(s.remainingTicksEstimate),
    active              = s.active == true,
    massNB              = tonumber(s.massNB) or 0,
    burnNB              = tonumber(s.burnNB),
    shedRateNB          = tonumber(s.shedRateNB) or 0,
    moderatorDripNB     = s.moderatorDripNB or "0",
    moderatorFeedNB     = tonumber(s.moderatorFeedNB),
    moderatorStoredNB   = tonumber(s.moderatorStoredNB),
    moderatorNB         = tonumber(s.moderatorNB),
    conversionNB        = tonumber(s.conversionNB),
    radius              = tonumber(s.radius) or 0,
    compression         = s.compression,
    nextPressureFactor  = tonumber(s.nextPressureFactor) or 1,
    gross               = s.gross,
    net                 = s.net,
    requestedExport     = s.requestedExport,
    actualExport        = s.actualExport,
    rejectedFlux        = s.rejectedFlux,
    fluxRejectionRatio  = tonumber(s.fluxRejectionRatio) or 0,
    confinementCostMultiplier = tonumber(s.confinementCostMultiplier) or 1,
    confinementPercent = tonumber(s.confinementPercent) or 0,
    collapseDiameter   = tonumber(s.collapseDiameter) or 0.1,
    autoCompressionRFt = s.autoCompressionRFt,
    idleCompressorEstimate = s.idleCompressorEstimate,
    status              = tostring(s.status or "unknown"),
    temperature         = tonumber(s.temperatureExact or s.temperature) or 0,
    fieldStrength       = tonumber(s.fieldStrength)       or 0,
    maxFieldStrength    = tonumber(s.maxFieldStrength)    or 0,
    fieldSampleStrength = tonumber(s.fieldSampleStrength),
    fieldSampleCapacity = tonumber(s.fieldSampleCapacity),
    fieldSampleTick     = tonumber(s.fieldSampleTick),
    fieldSampleAfterDrain = s.fieldSampleAfterDrain == true,
    fieldTickStart      = tonumber(s.fieldTickStart),
    fieldTickInputRF    = tonumber(s.fieldTickInputRF),
    fieldTickPackets    = tonumber(s.fieldTickPackets),
    fieldTickCredit     = tonumber(s.fieldTickCredit),
    fieldTickRequestedDrain = tonumber(s.fieldTickRequestedDrainLong or s.fieldTickRequestedDrain),
    fieldTickDrain      = tonumber(s.fieldTickDrain),
    phaseSaturation     = tonumber(s.saturationSampleLong or s.saturationSample) ~= nil,
    energySaturation    = tonumber(s.saturationSampleLong or s.saturationSample)
                          or tonumber(s.energySaturationLong or s.energySaturation) or 0,
    maxEnergySaturation = tonumber(s.maxEnergySaturationLong or s.maxEnergySaturation) or 0,
    fuelConversion      = tonumber(s.fuelConversionExact or s.fuelConversion) or 0,
    maxFuelConversion   = tonumber(s.maxFuelConversion)   or 0,
    fuelConversionRate  = tonumber(s.fuelConversionRate)  or 0,
    generationRate      = tonumber(s.generationSampleLong or s.generationSample)
                          or tonumber(s.generationRateLong or s.generationRate) or 0,
    fieldDrainRate      = tonumber(s.fieldDrainRateLong or s.fieldDrainRate) or 0,
  }
end

function M.rawSetGate(g, v)
  if not g then return false end
  v = math.floor(M.clamp(v or 0, 0, M.MAX_GATE_FLOW) + 0.5) + 0.0
  pcall(function() g.setOverrideEnabled(true) end)
  return pcall(function() g.setFlowOverride(v) end)
end

function M.rawGetGate(g)
  if not g then return 0 end
  local ok, v = pcall(function() return g.getFlowOverride() end)
  if ok then return tonumber(v) or 0 end
  ok, v = pcall(function() return g.getFlow() end)
  if ok then return tonumber(v) or 0 end
  return 0
end

function M.formatRF(n)
  n = tonumber(n) or 0
  if math.abs(n) >= 1e15 then return string.format("%.2f PRF/t", n/1e15) end
  if math.abs(n) >= 1e12 then return string.format("%.2f TRF/t", n/1e12) end
  if math.abs(n) >= 1e9 then return string.format("%.2f GRF/t", n/1e9) end
  if math.abs(n) >= 1e6 then return string.format("%.2f MRF/t", n/1e6) end
  if math.abs(n) >= 1e3 then return string.format("%.2f kRF/t", n/1e3) end
  return string.format("%d RF/t", math.floor(n+0.5))
end

function M.formatPct(p)
  return string.format("%.1f%%", M.clamp(tonumber(p) or 0, 0, 1)*100)
end

function M.formatETA(sec)
  sec = tonumber(sec)
  if not sec or sec ~= sec or sec == math.huge or sec < 0 then return "--:--:--" end
  if sec > 359999 then return ">99h" end
  sec = math.floor(sec + 0.5)
  local h = math.floor(sec / 3600)
  local m = math.floor((sec % 3600) / 60)
  local s = sec % 60
  return string.format("%d:%02d:%02d", h, m, s)
end

function M.formatChaosETA(info)
  local ticks = info.remainingTicks
  if ticks == 0 then return M.formatETA(0) end
  if not info.active or not ticks then return M.formatETA(nil) end
  if ticks == -2 then return "Measuring..." end
  if ticks == -1 then return "No net burn" end
  return M.formatETA(ticks / M.MC_TICKS_PER_S)
end

return M
]=],
  ["/home/dc18_interface.lua"] = [[
-- Bridges the Redux reactor and virtual gate controls to a bound interface.
local M = {}
local faces = {down=0, up=1, north=2, south=3, west=4, east=5}

function M.collect(component, prefix)
  local reactors, byCore = {}, {}
  for address in component.list("chaos_reactor_interface", true) do
    if not prefix or address:sub(1,#prefix) == prefix then
      local function call(method, ...)
        return component.invoke(address, method, ...)
      end
      local ok, sides = pcall(call, "getSideConfiguration")
      local linked, info = pcall(call, "getControlInfo")
      if ok and linked and type(sides)=="table" and type(info)=="table" and sides.compressionSource then
        local key = info.reactorKey or address
        local current = byCore[key]
        if not current or info.ownsPhaseControl and not current.owner
            or info.ownsPhaseControl == current.owner and address < current.address then
          byCore[key] = {address=address, call=call, face=faces[sides.compressionSource], owner=info.ownsPhaseControl}
        end
      end
    end
  end
  for _, reactor in pairs(byCore) do reactors[#reactors+1] = reactor end
  table.sort(reactors,function(a,b) return a.address<b.address end)
  return reactors
end

function M.attach(endpoint)
  local call = endpoint.call
  local draconic, chaos, export
  local savedDrip, nextPlan, manualOverride
  local positiveFuelPlans = 0
  local lastFuelTick, fuelCompression, fuelTrimReturning
  local lastTarget, lastTick, integral, correction = nil, nil, 0, 1
  local function profile(input, compression)
    if input == draconic and compression == chaos then return end
    local ok, reason = call("setPhaseCompression", endpoint.face+0.0,
      string.format("%.0f",input), type(compression)=="string" and compression or string.format("%.0f",compression))
    assert(ok,reason or "Interface declined phase control")
    draconic, chaos = input, compression
  end
  local draconicExport
  local function output(rate)
    if draconicExport == rate then return end
    local accepted, reason = call("setDraconicExportLimit",string.format("%.0f",rate))
    assert(accepted,reason or "Interface declined Draconic export limit")
    draconicExport = rate
  end
  local proxy = {address=endpoint.address}
  function proxy.getReactorInfo() return call("getControlInfo") end
  for _, method in ipairs({"chargeReactor","activateReactor","stopReactor","armIgnition","setIdleMode"}) do
    proxy[method] = function(...) return call(method,...) end
  end
  local inputGate = {setOverrideEnabled=function() end, maxFlow=9007199254740991}
  function inputGate.setFlowOverride(value) profile(value,chaos or 120000000) end
  function inputGate.getFlow() return draconic or 0 end
  local outputGate = {setOverrideEnabled=function() end, setFlowOverride=output,maxFlow=inputGate.maxFlow}
  function outputGate.getFlow() return draconicExport or 0 end

  local fieldTopUp
  function endpoint.setFieldTopUp(enabled)
    if fieldTopUp == enabled then return true end
    local accepted = call("setDraconicFieldTopUp",enabled)
    if accepted then fieldTopUp = enabled end
    return accepted
  end

  function endpoint.setModeratorDrip(value)
    local accepted, reason = call("setModeratorDrip",value)
    if accepted and savedDrip~=nil then
      savedDrip, manualOverride = nil, true
      fuelCompression = nil
      fuelTrimReturning = false
      endpoint.efficiencyActive = false
    end
    return accepted, reason
  end

  function endpoint.setFuelTarget(value)
    endpoint.fuelTarget = value
    manualOverride, nextPlan = nil, nil
    positiveFuelPlans = 0
    lastFuelTick = nil
    fuelCompression = nil
    fuelTrimReturning = false
  end

  function endpoint.stopEfficiency()
    if savedDrip~=nil then
      assert(call("setModeratorDrip",savedDrip),"Could not restore the manual moderator drip")
    end
    savedDrip, nextPlan, manualOverride = nil, nil, nil
    positiveFuelPlans = 0
    lastFuelTick = nil
    fuelCompression = nil
    fuelTrimReturning = false
    endpoint.efficiencyActive = false
  end

  local function planFuelCompression(info, drip)
    local mass = info.massNB
    local goal = tonumber(endpoint.fuelTarget) * 1000000
    local burn = (info.burnNB or 0) + (info.shedRateNB or 0)
    local conversion = info.conversionNB or 0
    local exportRate = tonumber(info.actualExport) or 0
    local input = tonumber(info.compression) or 0
    local floor = math.max(1, tonumber(info.idleCompressorEstimate) or 0)
    if info.conversionNB==nil or exportRate<=input or floor>=exportRate then return nil end

    local errorNB = mass + 36 * (conversion-burn) - goal
    local tolerance = 1000000 -- 1 mB in nB
    local measured = info.confinementPercent
    local maxStep = math.min(0.35, math.max(0.01, (100-measured)*0.1))
    local nextTarget
    if errorNB>tolerance and (tonumber(drip) or 0)==0 then
      nextTarget = measured + math.min(maxStep, 0.04*errorNB/tolerance)
      if nextTarget>99.5 then return nil end
    elseif errorNB < -tolerance and conversion<burn
        and (math.min(tonumber(drip) or 0, info.moderatorStoredNB or 0)<=conversion
            or info.moderatorFeedNB and info.moderatorFeedNB<conversion+(burn-conversion)*0.5) then
      nextTarget = measured - math.min(maxStep, -0.04*errorNB/tolerance)
      if nextTarget<=0 then return nil end
    else
      return nil
    end

    local request = call("getConfinementTargetInput",nextTarget,1)
    local requestedRate = tonumber(request)
    if not requestedRate or requestedRate<floor or requestedRate>0.95*exportRate then return nil end
    if nextTarget>measured and requestedRate<=input or nextTarget<measured and requestedRate>=input then return nil end
    return request
  end

  function endpoint.tick(info, efficiency, now)
    local requested = efficiency or endpoint.fuelTarget~=nil
    local auto = requested and not manualOverride
    if not auto and (savedDrip~=nil or not requested and manualOverride) then endpoint.stopEfficiency() end
    local target = endpoint.confinementTarget
    if auto and endpoint.fuelTarget and target then target = math.max(0.1, math.min(99.9, target)) end
    if auto and info.active and info.operatingMode=="ACTIVE" then
      -- In AUTO, forecast moderator use at the live confinement without
      -- turning that reading into a fixed compressor setpoint.
      local planningTarget = target or info.confinementPercent
      if planningTarget and planningTarget>0 and planningTarget<100 then
        local fuelTick = endpoint.fuelTarget and info.serverTick
        local shouldPlan = fuelTick and fuelTick ~= lastFuelTick
                          or not fuelTick and now >= (nextPlan or 0)
        if shouldPlan then
          local drip, reason = call("getEfficiencyModeratorDrip",planningTarget,endpoint.fuelTarget or "0")
          assert(drip,reason or "Moderator efficiency requires a newer reactor build")
          if savedDrip==nil then savedDrip=info.moderatorDripNB end
          local requestedDrip = drip
          if endpoint.fuelTarget then
            local proposed = assert(tonumber(drip), "Invalid automatic moderator drip")
            local current = tonumber(info.moderatorDripNB) or 0
            if proposed == 0 then
              positiveFuelPlans = 0
            else
              positiveFuelPlans = math.min(2, positiveFuelPlans + 1)
              if current == 0 and positiveFuelPlans < 2 and proposed < 1000000 then
                drip = "0"
              elseif math.abs(proposed-current) <= math.max(1, math.min(5000, current*0.002)) then
                drip = info.moderatorDripNB
              elseif proposed > current then
                local step = math.max(1, math.floor((proposed-current)*0.9))
                drip = string.format("%.0f", current+step)
              end
            end
          end
          if drip~=info.moderatorDripNB then
            assert(call("setModeratorDrip",drip),"The reactor declined the automatic moderator drip")
          end
          endpoint.efficiencyActive = true
          fuelCompression = endpoint.fuelTarget and planFuelCompression(info, requestedDrip) or nil
          if fuelTick then lastFuelTick = fuelTick
          else nextPlan = now + (endpoint.fuelTarget and 0.05 or 1) end
        end
      elseif savedDrip~=nil then
        endpoint.stopEfficiency()
      end
    elseif savedDrip~=nil then
      if info.moderatorDripNB~="0" then assert(call("setModeratorDrip","0"),"Could not pause moderator drip") end
      nextPlan = nil
      lastFuelTick = nil
      fuelCompression = nil
      fuelTrimReturning = false
      positiveFuelPlans = 0
      endpoint.efficiencyActive = false
    end
    local factor = tonumber(info.confinementCostMultiplier) or 1
    local requirement = tonumber(info.idleCompressorEstimate) or 0
    -- Keep the handoff profile and offset full backpressure at ordinary fuel loads.
    local base = 120000000 * factor * (info.nextPressureFactor or 1)
    local rate = info.autoCompressionRFt or math.floor(math.max(base,requirement))
    if rate=="0" or rate==0 then rate=1 end
    if target~=lastTarget or not info.active or info.operatingMode~="ACTIVE" then
      lastTarget, lastTick, integral, correction = target, nil, 0, 1
    end
    if target~=nil and not fuelCompression then
      local tick = info.serverTick
      if tick and tick~=lastTick and info.active and info.operatingMode=="ACTIVE" and target>0 and target<100 then
        local elapsed = lastTick and math.max(1,math.min(4,tick-lastTick)) or 1
        lastTick = tick
        local error = (target-info.confinementPercent)/math.max(5,target)
        local headroom = math.min(0.12,0.30*(100-target)/math.max(5,target))
        integral = math.max(-0.08,math.min(math.min(0.08,headroom),integral+0.035*error*elapsed))
        correction = math.max(0.88,math.min(1+headroom,1+0.55*error+integral))
      end
      local requested, reason = call("getConfinementTargetInput",target,correction)
      rate = assert(requested,reason or "The reactor declined the confinement target")
    end
    rate = fuelCompression or rate
    if auto and endpoint.fuelTarget and info.active and info.operatingMode=="ACTIVE" then
      local floor = math.max(1, tonumber(info.idleCompressorEstimate) or 0)
      local exported = tonumber(info.actualExport) or 0
      local received = tonumber(info.compression) or 0
      local ceiling = math.max(received, math.floor(0.95 * exported))
      -- Rate-limit fuel trims and the return to the regular setpoint.
      -- At the compact end a fraction of a percent changes RF draw sharply.
      fuelTrimReturning = exported>received and received>0 and (fuelCompression~=nil or fuelTrimReturning)
      if fuelTrimReturning then
        local desired = tonumber(rate)
        local step = math.max(1, received*0.03)
        local limited = math.max(received-step, math.min(received+step, desired))
        if limited~=desired then rate=string.format("%.0f",limited)
        elseif fuelCompression==nil then fuelTrimReturning=false end
      end
      if tonumber(rate)<floor then
        rate=string.format("%.0f",floor)
      elseif exported>received and ceiling>floor and tonumber(rate)>ceiling then
        -- Apply the export cap only once a profitable operating point exists.
        -- At idle or during recovery, low export cannot fund recompression.
        rate=string.format("%.0f",ceiling)
      end
    end
    profile(draconic or 2000000,rate)
    if not export then
      local accepted = call("setChaosExportLimit","9223372036854775807")
      export = accepted == true
    end
  end
  return proxy,inputGate,outputGate
end

return M
]],
}

local function readFile(path)
  if sources[path] then return sources[path] end
  local ok, text=pcall(selene.read,path:gsub("^/home/",""))
  if ok then return text end
end
local function writeFile(path,text) return selene.write(path:gsub("^/home/",""),text) end
return dashboard(selene.components,readFile,writeFile,{...})
]==]
local ok, old = pcall(selene.read, "dc18c.lua")
if not ok or old ~= program then selene.write("dc18c.lua", program) end
print("Installed DC18. Run: run dc18c.lua")
