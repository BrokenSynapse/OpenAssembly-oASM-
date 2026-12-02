-- Materialize an OpenOS handle for live streams returned by an installed OC card.
if rawget(_G,"ioc_lua_release") then
  local component=require("component")
  local invoke=component.invoke
  function component.invoke(address,method,...)
    if (method=="request" or method=="connect") and component.type(address)=="internet" then
      local token,why=invoke(address,method,...)
      if type(token)~="string" then return token,why end
      local handle={}
      for _,op in ipairs({"finishConnect","response","read","write","close"}) do
        local name=op
        handle[name]=function(...) return invoke(address,"iocStream",token,name,...) end
      end
      return handle
    end
    return invoke(address,method,...)
  end
end
