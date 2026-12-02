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
return A
