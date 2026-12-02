local component = require("component")
local computer = require("computer")
local shell = require("shell")
local args = shell.parse(...)
if #args ~= 2 then
  io.stderr:write("Usage: install-pair <drive-A-address> <drive-B-address>\n")
  return
end

local source = component.proxy(computer.getBootAddress())
assert(source and source.type == "filesystem" and source.exists("/init.lua"), "Boot OpenOS from the install floppy first.")
local kit
for address in component.list("filesystem", true) do
  local fs = component.proxy(address)
  if fs.exists("/install-pair.lua") and fs.exists("/industrial_scheduler.lua") then
    assert(not kit, "Only one OpenAssembly Companion floppy should be connected.")
    kit = fs
  end
end
assert(kit, "Insert the OpenAssembly Companion floppy.")

local a = component.proxy(assert(component.get(args[1], "filesystem"), "Drive A not found"))
local b = component.proxy(assert(component.get(args[2], "filesystem"), "Drive B not found"))
assert(a.address ~= b.address and a.address ~= source.address and b.address ~= source.address
    and a.address ~= kit.address and b.address ~= kit.address, "Select two distinct destination hard drives.")
assert(not a.isReadOnly() and not b.isReadOnly(), "Both destination drives must be writable.")
assert(a.exists("/") and b.exists("/"), "Both drives must be present.")
assert(next(a.list("/")) == nil and next(b.list("/")) == nil, "Both destinations must be empty to install safely.")

local function copyFile(from, path, target, name)
  local input = assert(from.open(path, "rb"))
  local handle, reason = target.open(name, "wb")
  if not handle then from.close(input); error(reason) end
  local ok, err = pcall(function()
    while true do
      local block, readError = from.read(input, 4096)
      if not block then
        if readError then error(readError) end
        break
      end
      assert(target.write(handle, block))
    end
  end)
  from.close(input)
  target.close(handle)
  assert(ok, err)
end

local function copyTree(path)
  for _, child in pairs(source.list(path)) do
    local name = path .. child
    if child:sub(-1) == "/" then
      assert(a.makeDirectory(name))
      assert(b.makeDirectory(name))
      copyTree(name)
    else
      copyFile(source, name, a, name)
      copyFile(source, name, b, name)
    end
    os.sleep(0)
  end
end

copyTree("/")
for _, target in ipairs({a, b}) do
  copyFile(kit, "/industrial_scheduler.lua", target, "/lib/industrial_scheduler.lua")
  copyFile(kit, "/industrial-worker.lua", target, "/bin/industrial-worker.lua")
  if not target.exists("/usr") then assert(target.makeDirectory("/usr")) end
  assert(target.makeDirectory("/usr/industrial-jobs"))
end
print("Identical OpenOS installations and scheduler files copied to both drives.")
print("Place each target in its matching internal drive slot, then power on the case. The worker starts automatically.")
