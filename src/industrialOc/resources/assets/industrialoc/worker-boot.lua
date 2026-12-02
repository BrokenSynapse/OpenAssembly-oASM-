-- Boot OpenOS services without claiming the primary terminal or starting a shell.
do
  local list = component.list
  local hidden = {gpu=true, screen=true, keyboard=true}
  component.list = function(filter, exact)
    local found = {}
    for address, kind in list(filter, exact) do
      if not hidden[kind] then found[address] = kind end
    end
    local cursor
    return setmetatable(found, {__call=function()
      cursor = next(found, cursor)
      if cursor then return cursor, found[cursor] end
    end})
  end
  local bios = component.proxy(assert(list("eeprom", true)()))
  local function bootable(address)
    return address and component.type(address) == "filesystem"
      and component.invoke(address, "exists", "/lib/core/boot.lua")
  end
  local disk = bios.getData()
  if not bootable(disk) then
    for address in list("filesystem", true) do
      if bootable(address) then disk = address; break end
    end
  end
  assert(bootable(disk), "Worker requires an OpenOS filesystem")
  computer.getBootAddress = function() return disk end
  computer.setBootAddress = function(address) disk = address end
  local fs = component.proxy(disk)
  local function readProgram(path)
    local fd = assert(fs.open(path, "rb"))
    local chunks = {}
    while true do
      local data, reason = fs.read(fd, 4096)
      if not data then fs.close(fd); assert(not reason, reason); break end
      chunks[#chunks+1] = data
    end
    return load(table.concat(chunks), "=" .. path, "t", _G)
  end
  assert(readProgram("/lib/core/boot.lua"))(readProgram)
end
