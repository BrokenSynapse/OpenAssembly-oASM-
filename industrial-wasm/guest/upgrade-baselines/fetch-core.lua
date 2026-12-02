local root="/usr/share/stitch/"
local function read(path)
  local f=io.open(path,"rb");if not f then return end
  local s=f:read("*a");f:close();return s
end
local function settings(path)
  local r={};for k,v in (read(path) or ""):gmatch("([%w_]+)=([^\r\n]+)") do r[k]=v end;return r
end
local M={read=read}
function M.language(name)
  assert(name:match("^[%w_-]+$"));local def=settings(root.."languages/"..name..".stlang");assert(def.name,"missing language")
  def.words={};for field,category in pairs({keywords="keyword",types="type",constants="constant",functions="function",libraries="type"}) do
    for w in (def[field] or ""):gmatch("%S+") do def.words[w]=category end
  end;return def
end
function M.tokens(line,lang,commands,state)
  local spans,i={},1
  local function emit(n,kind) spans[#spans+1]={line:sub(i,n),kind};i=n+1 end
  while i<=#line do
    local tail=line:sub(i);local c=tail:sub(1,1)
    if state then
      local at=line:find(state.stop,i,true)
      local nested=state.open and line:find(state.open,i,true)
      if nested and (not at or nested<at) then emit(nested+#state.open-1,state.kind);state.depth=state.depth+1
      elseif at and state.depth and state.depth>1 then emit(at+#state.stop-1,state.kind);state.depth=state.depth-1
      else emit(at and at+#state.stop-1 or #line,state.kind);if at then state=nil end end
    elseif lang.longbrackets and (tail:match("^%-%-%[=*%[") or tail:match("^%[=*%[")) then
      local opening=tail:match("^%-%-%[=*%[") or tail:match("^%[=*%[")
      local kind=opening:sub(1,1)=="-" and "comment" or "string"
      emit(i+#opening-1,kind);state={stop="]"..(opening:match("%[(=*)%[") or "").."]",kind=kind}
    elseif lang.blockopen and tail:sub(1,#lang.blockopen)==lang.blockopen then emit(i+#lang.blockopen-1,"comment");state={stop=lang.blockclose,kind="comment",open=lang.nested and lang.blockopen,depth=1}
    elseif lang.longopen and tail:sub(1,#lang.longopen)==lang.longopen then emit(i+#lang.longopen-1,"string");state={stop=lang.longclose,kind="string"}
    elseif lang.comment and tail:sub(1,#lang.comment)==lang.comment then emit(#line,"comment")
    elseif lang.preprocessor and c==lang.preprocessor then local w=tail:match("^#%s*[%w_]+") or "#";emit(i+#w-1,"keyword")
    elseif c=='"' or c=="'" then local j=i+1;while j<=#line do local b=line:sub(j,j);j=j+1;if b=="\\" then j=j+1 elseif b==c then break end end;emit(math.min(#line,j-1),"string")
    else local w=tail:match("^%s+") or tail:match("^%-%-?[%w_-]+") or tail:match("^%$[%w_]+") or tail:match("^0[xX][%da-fA-F]+") or tail:match("^%d+%.?%d*[eE][+-]?%d+") or tail:match("^%d+%.?%d*") or (lang.name=="oASM WebAssembly" and tail:match("^[%a_][%w_.]*")) or tail:match("^[%w_]+") or c
      local kind=lang.words[w] or (w:match("^%d") and "number") or (w:match("^%-") and "flag") or (w:match("^%$") and "variable") or (w:match("^%p+$") and "operator") or "argument"
      if commands and i==1 and w:match("^%w") then kind=commands[w] and "command" or (line:find("%s") and "unknown" or "argument") end
      if commands and kind=="argument" and i==1 and #w==#line then
        for name in pairs(commands) do
          if name:sub(1,#w)==w then kind="command";break end
        end
      end
      emit(i+#w-1,kind)
    end
  end
  return spans,state
end
function M.fetch(adapter)
  local unicode=require("unicode")
  local term=require("term")
  local tty=io.stdout.tty and term.isAvailable()
  local width=tty and term.gpu().getResolution() or 80
  local color=tty and term.gpu().getDepth()>1
  local function paint(code,value)
    return color and ("\27["..code.."m"..value.."\27[0m") or value
  end
  local art,rows={},{}
  local artWidth,keyWidth=0,0
  for line in (read(root.."art/"..adapter.id..".art") or ""):gmatch("[^\r\n]+") do
    art[#art+1]=line;artWidth=math.max(artWidth,unicode.wlen(line))
  end
  for _,r in ipairs(adapter.info()) do
    if r[2] then rows[#rows+1]=r;keyWidth=math.max(keyWidth,unicode.wlen(r[1])) end
  end
  local beside=#art>0 and width>=artWidth+keyWidth+20
  if not beside then for _,line in ipairs(art) do print(paint("36",line)) end end
  for i=1,math.max(#rows,beside and #art or 0) do
    local line=art[i] or ""
    local left=beside and (paint("36",line)..string.rep(" ",artWidth-unicode.wlen(line)+3)) or ""
    local r=rows[i]
    print(left..(r and (paint("33",r[1])..string.rep(" ",keyWidth-unicode.wlen(r[1])+2)..tostring(r[2])) or ""))
  end
end
M.settings=settings
return M
