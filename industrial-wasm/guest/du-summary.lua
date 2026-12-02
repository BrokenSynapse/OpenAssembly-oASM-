-- Only summary mode can reduce independent subtrees without reordering output.
return function(root, visitor)
  local fs, shell = require("filesystem"), require("shell")
  local dir = shell.resolve(root)
  if type(console) ~= "function" then return visitor(root) end
  local lanes = console(0)
  if lanes < 2 then return visitor(root) end
  local paths = {}
  for name in fs.list(dir) do
    paths[#paths+1] = fs.concat(root, name)
  end
  local groups = math.min(lanes, math.floor(#paths / 8))
  if groups < 2 then return visitor(root) end
  local tasks = require("tasks")
  local function subtotal(group)
    local result = 0
    for i=group,#paths,groups do result = result + visitor(paths[i]) end
    return result
  end
  local jobs = {}
  for group=2,groups do
    local ok,id = pcall(tasks.start,function()
      local bytes = subtotal(group)
      return bytes < 0x7ffffffe and ~bytes or 0
    end)
    if ok then jobs[group]=id end
  end
  local success, total = pcall(subtotal,1)
  for group=2,groups do
    local ok,result=false,0
    if jobs[group] then ok,result=pcall(tasks.join,jobs[group]) end
    if ok then result=string.unpack("<i4",string.pack("<I4",result & 0xffffffff)) end
    if success then
      if ok and result < -1 then total=total+(~result)
      else
        local valid,bytes=pcall(subtotal,group)
        if valid then total=total+bytes else success=false;total=bytes end
      end
    end
  end
  if not success then error(total,0) end
  return total
end
