local M = {}
function M.start(fn, foreground, lane)
  assert(lane == nil or lane >= 0 and lane % 1 == 0, 'Invalid logical CPU index')
  local id = console(44, foreground and 1 or 0, lane and lane + 1 or 0)
  if id == 4294967295 or id < 0 then error("Task unavailable") end
  if id == 0 then
    local ok, value = pcall(fn)
    if not ok then io.stderr:write(tostring(value), "\n") end
    console(45, ok and (tonumber(value) or 0) or 1, 0)
  end
  return id
end
function M.join(id)
  while true do
    local state = console(46, id, 0)
    if state == 1 then return console(47, id, 0) end
    if state ~= 0 then error("Unknown or collected task") end
    console(20, 0, 0)
  end
end
return M
