-- Physical components use the same server-committed device 12 ABI as native guests.
local physicalCall=ioc_peripheral
ioc_peripheral=nil
local pack,unpack=string.pack,string.unpack
local function encode(v,depth)
  assert(depth<9,"component argument nesting limit")
  local t=type(v)
  if v==nil then return "\0" end
  if t=="boolean" then return v and "\2" or "\1" end
  if t=="number" then
    return math.type(v)=="integer" and pack(">Bi8",3,v) or pack(">Bd",4,v)
  end
  if t=="string" then return pack(">Bs2",5,v) end
  assert(t=="table","unsupported component argument")
  local parts,n={},0
  for k,value in pairs(v) do
    n=n+1;assert(n<=1024,"component table too large")
    parts[n]=encode(k,depth+1)..encode(value,depth+1)
  end
  return pack(">BI2",6,n)..table.concat(parts)
end
local function decode(s,at)
  local tag;tag,at=unpack("B",s,at)
  if tag==0 then return nil,at end
  if tag<=2 then return tag==2,at end
  if tag==3 then return unpack(">i8",s,at) end
  if tag==4 then return unpack(">d",s,at) end
  if tag==5 then return unpack(">s2",s,at) end
  assert(tag==6,"invalid component result")
  local n;n,at=unpack(">I2",s,at)
  local map={}
  for i=1,n do
    local k,v;k,at=decode(s,at);v,at=decode(s,at);map[k]=v
  end
  return map,at
end
local function reply(s)
  if s:byte(1)==0 then error((unpack(">s2",s,2)),3) end
  local n,at=s:byte(2),3
  local values={}
  for i=1,n do values[i],at=decode(s,at) end
  return table.unpack(values,1,n)
end
local function rpc(request) return reply(physicalCall(request)) end
local physical,proxies,untilTime={}, {}, -1
local signalTopology
local function discover(force)
  local now=uptime()
  if not force and now<untilTime then return end
  local nextSet=rpc("\0")
  if signalTopology then
    for a,t in pairs(physical) do if nextSet[a]~=t then signalTopology("component_removed",a,t);proxies[a]=nil end end
    for a,t in pairs(nextSet) do if physical[a]~=t then signalTopology("component_added",a,t) end end
  end
  physical=nextSet;untilTime=now+1
end
function component.list(kind,exact)
  discover()
  local map,order={},{}
  local function append(devices)
    for a,t in pairs(devices) do
      if not kind or t==kind or (not exact and t:find(kind,1,true)) then map[a]=t;order[#order+1]=a end
    end
  end
  append(types);append(physical)
  local i=0
  return setmetatable(map,{__call=function() i=i+1;local a=order[i];if a then return a,map[a] end end})
end
function component.type(a) if types[a] then return types[a] end;discover();return physical[a] end
local function invocation(a,m,...)
  local n=select("#",...);assert(n<=255,"too many component arguments")
  local parts={pack(">Bs2s2B",2,a,m,n)}
  for i=1,n do parts[#parts+1]=encode(select(i,...),0) end
  return table.concat(parts)
end
function component.invoke(a,m,...)
  if components[a] then return assert(components[a][m],m)(...) end
  return rpc(invocation(a,m,...))
end
-- Each entry is {address, method, ...}; each reply is table.pack(pcall(...)).
function component.invokeBatch(calls)
  assert(#calls>=1 and #calls<=4,"expected one to four calls")
  local data={pack("BB",4,#calls)}
  for i,call in ipairs(calls) do
    assert(not components[call[1]],"expected a physical component address")
    data[#data+1]=pack(">s2",invocation(table.unpack(call,1,call.n or #call)))
  end
  local raw=table.pack(rpc(table.concat(data)))
  local answers={}
  for i=1,raw.n do answers[i]=table.pack(pcall(reply,raw[i])) end
  return answers
end
function component.invokeAsync(address,method,event,epochs,...)
  local request=invocation(address,method,...)
  local prefix=pack(">Bs2s2",2,address,method)
  return rpc(pack(">Bs2s2s2I2",5,address,method,event,epochs)..request:sub(#prefix+1))
end
function component.pollCompletion(token)
  local state,payload=rpc(pack(">Bi8",6,token))
  if payload then return state,reply(payload) end
  return state
end
function component.replayPolicy(a)
  if components[a] then return nil,"Guest-local component" end
  return rpc(pack(">Bs2",3,a))
end
function component.methods(a)
  local r={}
  if components[a] then
    for k,v in pairs(components[a]) do if type(v)=="function" then r[k]=true end end
  else
    for _,m in ipairs(rpc(pack(">Bs2",1,a))) do r[m]=true end
  end
  return r
end
function component.proxy(a)
  if components[a] then return components[a] end
  local t=component.type(a)
  if not t then return nil,"no such component" end
  if not proxies[a] then
    local p={address=a,type=t,slot=-1}
    for m in pairs(component.methods(a)) do p[m]=function(...) return component.invoke(a,m,...) end end
    proxies[a]=p
  end
  return proxies[a]
end
function component.slot() return -1 end
