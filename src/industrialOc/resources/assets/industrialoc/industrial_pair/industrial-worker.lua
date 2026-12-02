local component = require("component")
local serialization = require("serialization")
local event = require("event")
local address = assert(component.list("shared_ram", true)(), "Shared RAM is only available in a dual-CPU case.")
local ram = component.proxy(address)
while true do
  local packet, ticket = ram.take()
  if packet then
    local ok, result = pcall(function()
      local request = assert(serialization.unserialize(packet))
      assert(type(request.name) == "string" and request.name:match("^[%w_-]+$"), "Invalid job name")
      local job = assert(loadfile("/usr/industrial-jobs/" .. request.name .. ".lua"))
      return table.pack(job(table.unpack(request.args, 1, request.args.n)))
    end)
    local encoded, payload = pcall(serialization.serialize, {ok=ok, value=result})
    if not encoded or #payload > math.min(65536, ram.size()) then
      payload = serialization.serialize({ok=false, value="Job result is too large or cannot be serialized."})
    end
    ram.complete(ticket, payload)
  end
  event.pull(0.1)
end
