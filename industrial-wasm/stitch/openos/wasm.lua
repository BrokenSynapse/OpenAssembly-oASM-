-- Interpreter for the integer/control subset used by the portable Stitch module.
-- Imports are resolved exclusively from the caller's explicit capability table.
return function(bytes,adapter)
  local at=1
  local function byte() local b=assert(bytes:byte(at),"truncated WASM"); at=at+1; return b end
  local function number(signed)
    local v,p=0,1
    for _=1,5 do local b=byte(); v=v+(b%128)*p;p=p*128
      if b<128 then return signed and b>=64 and v-p or v end
    end
    error("invalid LEB128")
  end
  local function str() local n=number(); local s=bytes:sub(at,at+n-1);at=at+n;return s end
  assert(bytes:sub(1,8)=="\0asm\1\0\0\0");at=9
  local funcs,exports,types,defined={},{},{},{}
  local function block()
    local seq={}
    while true do local op=byte()
      if op==11 or op==5 then return seq,op end
      local v={op};seq[#seq+1]=v
      if op==3 or op==4 then assert(byte()==64);local stop;v[2],stop=block();if stop==5 then v[3]=block() end
      elseif op==65 then v[2]=number(true)
      elseif op==12 or op==16 or op==32 or op==33 then v[2]=number()
      else assert(op==15 or op==69 or op==70 or op==77 or op==79 or op==106 or op==107 or op==113 or op==114,"unsupported WASM opcode "..op) end
    end
  end
  while at<=#bytes do
    local id=byte();local size=number();local finish=at+size
    assert(finish<=#bytes+1)
    if id==1 then for i=1,number() do assert(byte()==96);local n=number();for j=1,n do assert(byte()==127) end
      local r=number();assert(r<=1);if r==1 then assert(byte()==127) end;types[i]={n,r} end
    elseif id==2 then for i=1,number() do assert(str()=="stitch_v1");local name=str();assert(byte()==0);funcs[i]={types[number()+1],assert(adapter[name],name)} end
    elseif id==3 then for i=1,number() do defined[i]=types[number()+1] end
    elseif id==7 then for i=1,number() do local name=str();assert(byte()==0);exports[name]=number()+1 end
    elseif id==10 then for i=1,number() do local len=number();local last=at+len;local n=0
      for j=1,number() do n=n+number();assert(byte()==127) end
      local body=block();assert(at==last);funcs[#funcs+1]={defined[i],nil,body,n} end
    else assert(id==0,"unsupported WASM section");at=finish end
    assert(at==finish)
  end
  local invoke
  local function exec(seq,stack,vars)
    local function pop() return assert(table.remove(stack),"invalid WASM stack") end
    for _,v in ipairs(seq) do local op,k=v[1],v[2]
      if op==65 then stack[#stack+1]=k
      elseif op==32 then stack[#stack+1]=vars[k+1]
      elseif op==33 then vars[k+1]=pop()
      elseif op==15 then return -1
      elseif op==12 then return k
      elseif op==3 then repeat local r=exec(k,stack,vars);if r==nil then break elseif r~=0 then return r<0 and r or r-1 end until false
      elseif op==4 then local r=exec(pop()~=0 and k or v[3] or {},stack,vars);if r and r~=0 then return r<0 and r or r-1 end
      elseif op==16 then local f=funcs[k+1];local args={};for j=f[1][1],1,-1 do args[j]=pop() end
        local r=invoke(f,args);if f[1][2]==1 then stack[#stack+1]=r end
      elseif op==69 then local a=pop();stack[#stack+1]=(a==0 and 1 or 0)
      else local b,a=pop(),pop();local r
        if op==70 then r=a==b elseif op==77 then r=a%4294967296<=b%4294967296 elseif op==79 then r=a%4294967296>=b%4294967296
        elseif op==106 then r=a+b elseif op==107 then r=a-b elseif op==113 then r=(a~=0 and b~=0) elseif op==114 then r=(a~=0 or b~=0) end
        stack[#stack+1]=type(r)=="boolean" and (r and 1 or 0) or r
      end
    end
  end
  function invoke(f,args)
    if f[2] then return f[2](table.unpack(args)) end
    for i=1,f[4] do args[#args+1]=0 end
    local stack={};exec(f[3],stack,args);return stack[#stack]
  end
  local result={};for name,index in pairs(exports) do local f=funcs[index];result[name]=function(...) return invoke(f,{...}) end end
  return result
end

