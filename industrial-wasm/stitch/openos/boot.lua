local f=io.open("/etc/stitch-shell","r")
local enabled=true
if f then enabled=f:read("*l")~="off";f:close() end
if enabled and require("filesystem").exists("/bin/stitch.lua") then
  os.setenv("SHELL","/bin/stitch.lua")
end
