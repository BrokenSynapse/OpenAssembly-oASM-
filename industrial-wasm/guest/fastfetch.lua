local computer, shell, term = require("computer"), require("shell"), require("term")
local art = {"   ______  _____","  / __  / / ___/"," / /_/ / (__  )","/_____/ /____/"}
local gpu = io.stdout.tty and term.isAvailable() and term.gpu()
local color = gpu and gpu.getDepth() > 1
local old, palette
if color then old,palette=gpu.getForeground() end
local i=0
local function row(label,value)
  if value==nil then return end
  i=i+1
  if color then gpu.setForeground(0xf0ab59) end
  io.write(string.format("%-18s  %-13s ",art[i] or "",label))
  io.flush()
  if color then gpu.setForeground(0xffffff) end
  print(value)
end
local function report()
  row("OS",_OSVERSION)
  local native=type(console)=="function" and type(ioc_lua_release)=="string"
  if native then row("Host","OpenAssembly");row("Architecture","wasm32")
  elseif computer.getArchitecture then row("Architecture",computer.getArchitecture()) end
  row("Runtime",ioc_lua_release or _VERSION)
  row("Shell",os.getenv("STITCH_ACTIVE") or "OpenOS")
  row("Directory",shell.getWorkingDirectory())
  if native then row("Logical CPUs",console(0)) end
  row("RAM",math.floor(computer.totalMemory()/1024).." KiB")
  row("Uptime",math.floor(computer.uptime()).." s")
  if native then
    row("Linked GPUs",console(64+18));row("VRAM",math.floor(console(64)/1024).." KiB")
  end
  local display=term.gpu()
  if display then local w,h=display.getResolution();row("Display",w.." x "..h.." cells") end
  if native and storage then row("Boot HDD",storage(0).." bytes") end
end
local ok,reason=pcall(report)
if color then gpu.setForeground(old,palette) end
if not ok then error(reason,0) end
