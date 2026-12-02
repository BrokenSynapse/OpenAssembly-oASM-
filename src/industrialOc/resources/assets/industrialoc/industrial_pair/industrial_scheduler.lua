local component = require("component")
local serialization = require("serialization")
local scheduler = {}

local function memory()
  local address = assert(component.list("shared_ram", true)(), "Shared RAM is only available in a dual-CPU case.")
  return component.proxy(address)
end

function scheduler.submit(job, ...)
  assert(type(job) == "string" and job:match("^[%w_-]+$"), "Invalid job name")
  return memory().submit(serialization.serialize({name=job, args=table.pack(...)}))
end

function scheduler.poll()
  local result = memory().poll()
  if result then return serialization.unserialize(result) end
end

function scheduler.cancel()
  return memory().cancel()
end

return scheduler
