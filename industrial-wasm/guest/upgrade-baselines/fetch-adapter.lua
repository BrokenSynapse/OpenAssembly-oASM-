local shell,fs=require("shell"),require("filesystem")
local process=require("process")
local A={version=1,id="openos",name=_OSVERSION}
function A.prompt() return require("sh").expand(os.getenv("PS1") or "$ ") end
function A.cwd() return shell.getWorkingDirectory() end
function A.chdir(path) return shell.setWorkingDirectory(shell.resolve(path)) end
function A.getenv(key) return os.getenv(key) end
function A.setenv(key,v) return os.setenv(key,v) end
function A.streams() return io.stdin,io.stdout,io.stderr end
function A.process() return process.info() end
function A.execute(line) return require("sh").execute(_ENV,line) end
function A.interactive(command) return A.execute(command) end
function A.list(dir) return fs.list(shell.resolve(dir)) end
function A.commands()
  local names={}
  for dir in (os.getenv("PATH") or "/bin"):gmatch("[^:]+") do
    if fs.isDirectory(dir) then for f in fs.list(dir) do if f:match("%.lua$") then names[f:sub(1,-5)]=true end end end
  end

  return names
end
function A.complete(line)
  local ok,values=pcall(require("sh").hintHandler,line,#line+1)
  if not ok or type(values)~="table" then values={} end
  if #values==0 and not line:find("%s") then
    for name in pairs(A.commands()) do
      if name:sub(1,#line)==line then values[#values+1]=name end
    end
    table.sort(values)
  end
  local before,prefix=line:match("^(.*%s)([%w_%-]+)$")
  if before and #prefix>=2 then
    local seen={};for _,v in ipairs(values) do seen[v]=true end
    for address,kind in require("component").list() do
      for _,v in ipairs({address,kind}) do local full=before..v
        if v:sub(1,#prefix)==prefix and not seen[full] then values[#values+1]=full;seen[full]=true end
      end
    end
  end
  return values
end
function A.info()
  local computer,component=require("computer"),require("component")
  local values={{"OS",_OSVERSION},{"Runtime",rawget(_G,"ioc_lua_release") or _VERSION},{"Shell",os.getenv("STITCH_ACTIVE") or os.getenv("SHELL")},{"Directory",A.cwd()}}
  local function add(k,v) if v then values[#values+1]={k,tostring(v)} end end
  local console,storage=rawget(_G,"console"),rawget(_G,"storage")
  if type(console)=="function" and type(storage)=="function" and type(rawget(_G,"ioc_lua_release"))=="string" then
    add("Host","OpenAssembly");add("Architecture","wasm32")
    local ok,cpus=pcall(console,0);if ok then add("Logical CPUs",cpus) end
    local hd,n=pcall(storage,0);if hd and n>0 then add("Boot HDD",n.." bytes") end
  end
  if computer.getArchitecture then local ok,a=pcall(computer.getArchitecture);if ok then add("Processor architecture",a) end end
  local ok,media=pcall(require,"mdisc")
  if ok and media.space then local mounted,_,_,cap=pcall(media.space);if mounted then add("Optical capacity",cap.." bytes") end end
  add("RAM",math.floor((computer.totalMemory()-computer.freeMemory())/1024).." / "..math.floor(computer.totalMemory()/1024).." KiB")
  add("Uptime",math.floor(computer.uptime()).." s")
  local gpu=require("term").gpu()
  if gpu then local w,h=gpu.getResolution();add("Display",w.." x "..h.." cells");add("Color depth",gpu.getDepth().." bit") end
  return values
end
return A

