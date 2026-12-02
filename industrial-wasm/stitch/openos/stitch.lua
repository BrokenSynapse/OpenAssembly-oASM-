local sh=require("sh")
local args=table.pack(...)
if args.n==1 and (args[1]=="--default" or args[1]=="--stock") then
  local f=assert(io.open("/etc/stitch-shell","w"));f:write(args[1]=="--default" and "on" or "off");f:close()
  print("Shell preference saved for the next boot.");return
end
if args.n>0 then return sh.execute(table.unpack(args,1,args.n)) end
if os.getenv("STITCH_ACTIVE")=="Stitch" then return end
require("shell").prime()
local login=os.getenv("SHELL")=="/bin/stitch.lua"
if login and io.stdin.tty and io.stdout.tty then dofile("/etc/profile.lua") end
local previousPath=os.getenv("PATH")
os.setenv("PATH","/usr/share/stitch/bin:"..(previousPath or "/bin"))
local previous=os.getenv("STITCH_ACTIVE");os.setenv("STITCH_ACTIVE","Stitch")
local adapter=setmetatable({},{__index=require("stitch.adapter")})
local gpu=require("term").gpu()
function adapter.prompt()
  local ps=os.getenv("PS1") or "$ "
  local first,last=ps:find("%$PWD%f[^%w_]")
  if not first then first,last=ps:find("%$%{PWD%}") end
  if not first or gpu.getDepth()<2 then return sh.expand(ps) end
  io.write(sh.expand(ps:sub(1,first-1)));io.flush()
  local old,palette=gpu.getForeground()
  gpu.setForeground(0xf0ab59)
  io.write(os.getenv("PWD") or adapter.cwd());io.flush()
  local suffix=ps:sub(last+1)
  local marker=suffix:match("^(%s*#)")
  if marker then io.write(marker);io.flush();suffix=suffix:sub(#marker+1) end
  gpu.setForeground(old,palette)
  return sh.expand(suffix)
end
local ok,err=pcall(require("stitch.session").session,adapter,{login=login})
os.setenv("STITCH_ACTIVE",previous)
os.setenv("PATH",previousPath)
if not ok then error(err,0) end
