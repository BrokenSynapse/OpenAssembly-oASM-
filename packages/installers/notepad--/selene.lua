local program = [==[
-- Notepad-- editor and oASM console adapter shared by all three guests.
local function dashboard(physical, readFile, writeFile, args, programPath)
  local screen, keyboard = "ioc-screen", "ioc-keyboard"
  local native = type(console_cells)=="function"
  local resolution = native and console(38,1) or 0
  if native and resolution==0 then console(38,0) end
  local W,H=resolution>0 and resolution>>16 or 80,resolution>0 and resolution&65535 or 25
  local fg,bg=0xffffff,0
  local frame={}
  local displayed={}
  local function flushDisplay()
    if not native then return end
    local packets={}
    for cell, record in pairs(frame) do
      if displayed[cell]~=record then
        displayed[cell]=record
        packets[#packets+1]=record
      end
      if #packets==1000 then
        assert(console_cells(table.concat(packets)),"Console batch rejected")
        packets={}
      end
    end
    if #packets>0 then assert(console_cells(table.concat(packets)),"Console batch rejected") end
    frame={}
  end
  local function setCell(cell, glyph)
    if native then frame[cell]=string.pack(">I2I2I4I4",cell,glyph<=65535 and glyph or 63,fg,bg)
    else console(5,cell,glyph) end
  end
  local cursorX, cursorY = 1, 1
  local terminal = {}
  local function rect(x,y,w,h)
    return (x-1) | ((y-1)<<8) | (w<<16) | (h<<24)
  end
  function terminal.getScreen() return screen end
  function terminal.getResolution() return W,H end
  terminal.maxResolution = terminal.getResolution
  function terminal.bind(address) return address == screen end
  function terminal.setResolution(w,h) return w==W and h==H end
  function terminal.getForeground() return fg end
  function terminal.getBackground() return bg end
  function terminal.setForeground(value)
    local old=fg; fg=value
    if not native and fg~=old then console(14,fg,bg) end
    return old
  end
  function terminal.setBackground(value)
    local old=bg; bg=value
    if not native and bg~=old then console(14,fg,bg) end
    return old
  end
  function terminal.set(x,y,value)
    if y<1 or y>H then return false end
    for _,cp in utf8.codes(value) do
      if x>=1 and x<=W then setCell((y-1)*W+x-1,cp) end
      x=x+1
    end
    return true
  end
  function terminal.fill(x,y,w,h,value)
    local x2,y2=math.min(W,x+w-1),math.min(H,y+h-1)
    x,y=math.max(1,x),math.max(1,y)
    if x2<x or y2<y then return false end
    local glyph=utf8.codepoint(value)
    if native then
      for cy=y,y2 do for cx=x,x2 do setCell((cy-1)*W+cx-1,glyph) end end
      return true
    end
    return console(6,rect(x,y,x2-x+1,y2-y+1),glyph)==1
  end
  function terminal.copy(x,y,w,h,dx,dy)
    flushDisplay()
    displayed={}
    return console(7,rect(x,y,w,h),(dx&255)|((dy&255)<<8))==1
  end
  local term = {
    gpu=function() return terminal end,
    clear=function()
      terminal.fill(1,1,W,H," ")
      cursorX,cursorY=1,1
    end,
    setCursor=function(x,y) cursorX,cursorY=x,y end,
  }
  local function printLine(...)
    if cursorY>H then
      flushDisplay()
      console(7,rect(1,2,W,H-1),0xff00)
      terminal.fill(1,H,W,1," ")
      cursorY=H
    end
    local out={}
    for i=1,select("#",...) do out[i]=tostring(select(i,...)) end
    terminal.set(cursorX,cursorY,table.concat(out,"  "))
    cursorX,cursorY=1,cursorY+1
  end

  local function getSignal(wait)
    local code = console(17,wait and 1 or 0)
    if code & 0x10000000 ~= 0 then
      local kind=({"touch","drag","drop","scroll"})[(code>>16&3)+1]
      local button=code>>18&7
      if kind=="scroll" then button=button==0 and -1 or 1 end
      return kind,screen,code&127,code>>7&63,button,"player"
    elseif code & 0x40000000 ~= 0 then
      if code & 0x20000000 ~= 0 then return "key_up",keyboard,code&65535,(code>>16)&255,"player" end
      return "key_down",keyboard,code&65535,(code>>16)&255,"player"
    elseif code==3 or code==4 then
      return "interrupted"
    elseif code>0x10000 then
      for _=1,code-0x10000 do console(2) end
    elseif code>0 then
      return "key_down",keyboard,code,({[2]=203,[6]=205,[14]=208,[16]=200,[10]=28,[9]=15})[code] or 0,"player"
    end
  end
  local function pull(timeout, filter)
    flushDisplay()
    if timeout==nil and not filter then
      repeat
        local name,address,a,b,c,player=getSignal(true)
        if name then return name,address,a,b,c,player end
      until false
    end
    if timeout==0 then
      local signal=table.pack(getSignal())
      if not filter or signal[1]==filter then return table.unpack(signal,1,signal.n) end
      return
    end
    local deadline=uptime()+(timeout or math.huge)
    repeat
      local signal=table.pack(getSignal())
      if signal[1] and (not filter or signal[1]==filter) then return table.unpack(signal,1,signal.n) end
      console(20)
    until uptime()>=deadline
  end
  local function truncate(text, limit)
    if limit<=0 then return "" end
    local offset=utf8.offset(text,limit)
    return offset and text:sub(1,offset-1) or text
  end
  local function serialize(value)
    if type(value)=="table" then
      local result={}
      for key, child in pairs(value) do
        result[#result+1]="["..serialize(key).."]="..serialize(child)
      end
      return "{"..table.concat(result,",").."}"
    elseif type(value)=="string" then return string.format("%q",value)
    elseif type(value)=="number" or type(value)=="boolean" then return tostring(value) end
    error("Unsupported cache value")
  end
  local function unicodeSub(text, first, last)
    local size=utf8.len(text)
    if first<0 then first=size+first+1 end
    if not last then last=size elseif last<0 then last=size+last+1 end
    first,last=math.max(first,1),math.min(last,size)
    if last<first then return "" end
    return text:sub(utf8.offset(text,first),utf8.offset(text,last+1)-1)
  end
  local components=setmetatable({}, {__index=function(_,kind)
    local address=physical.list(kind,true)()
    return address and physical.proxy(address)
  end})
  components.list=physical.list
  components.proxy=physical.proxy
  components.invoke=physical.invoke
  function components.get(prefix, kind)
    local found
    for address in physical.list(kind,true) do
      if address:sub(1,#prefix)==prefix then
        if found then return nil,"Ambiguous component address" end
        found=address
      end
    end
    return found
  end
  function components.isAvailable(kind) return physical.list(kind,true)()~=nil end
  local modules={
    component=components,
    term=term,
    event={pull=pull},
    computer={pullSignal=pull,uptime=uptime,flushDisplay=flushDisplay,controlBarrier=function() console(20) end},
    unicode={wlen=utf8.len,wtrunc=truncate,sub=unicodeSub,char=utf8.char},
    filesystem={exists=function(path) return readFile(path)~=nil end},
    serialization={serialize=serialize,unserialize=function(text)
      return assert(load("return "..text,"=gate cache","t",{}))()
    end},
  }
  local function file(path, mode)
    if mode=="r" then
      local data=readFile(path)
      if not data then return nil,"File not found" end
      return {
        read=function() return data end,
        lines=function()
          local offset=1
          return function()
            if offset>#data then return end
            local ending=data:find("\n",offset,true)
            local value=data:sub(offset,ending and ending-1 or -1)
            offset=ending and ending+1 or #data+1
            return value
          end
        end,
        close=function() return true end,
      }
    end
    if mode~="w" and mode~="a" then return nil,"Unsupported mode" end
    local existing=mode=="a" and (readFile(path) or "") or ""
    local items, first, last, size = {[1]=existing}, 1, 1, #existing
    local rollingLog = path == "/home/dc18_log.txt"
    local limit = rollingLog and 8192 or 262144
    local savedAt, dirty = uptime(), false
    local function save(force)
      if not dirty then return true end
      local now=uptime()
      if rollingLog and not force and now-savedAt < 60 then return true end
      local ok, result, reason = pcall(writeFile,path,table.concat(items,"",first,last))
      savedAt=now
      if not ok or result==false or reason then return nil, tostring(reason or result) end
      dirty=false
      return true
    end
    return {
      write=function(_,text)
        if #text>limit or (not rollingLog and size+#text>limit) then return nil,"File limit exceeded" end
        while size+#text>limit do
          size=size-#items[first]; items[first]=nil; first=first+1
        end
        last=last+1; items[last]=text; size=size+#text
        if first>256 then
          items=table.move(items,first,last,1,{})
          last=last-first+1; first=1
        end
        dirty=true
        return true
      end,
      flush=function() return save(false) end,
      setvbuf=function() return true end,
      close=function() return save(true) end,
    }
  end
  local env=setmetatable({
    require=function(name) return assert(modules[name],"Unsupported OC module: "..name) end,
    io={open=file,stderr={write=function(_,text) printLine(text) end}},
    os=setmetatable({sleep=function(seconds) pull(seconds,"") end},{__index=os}),
    print=printLine,
  },{__index=_G})
  env._G=env
  env.dofile=function(path)
    return assert(load(assert(readFile(path),"Missing "..path),"@"..path,"t",env))()
  end
  console(18,1)
  console(12,-1)
  console(14,fg,bg)
  term.clear()
  local path=programPath or "/home/notepad.lua"
  local program=assert(readFile(path),"Missing "..path)
  local ok,result=pcall(assert(load(program,"@"..path,"t",env)),table.unpack(args))
  if native then console(38,0) end
  if not ok then error(result,0) end
  return result
end

local sources = {
  ["/home/notepad.lua"] = [[
local term, event, computer = require("term").gpu(), require("event"), require("computer")
local W, H = term.getResolution()
local docs, active, serial = {}, 1, 0
local dialog, notice, languageMenu, menu, menuItems
local tabs, visibleRows = {}, {}
local previousView
local highlightCache = {}
local C = {head=0x102627, bar=0x1a3334, tab=0x285052, paper=0x152123, row=0x23383a,
  gutter=0x101b1d, fg=0xe3eeee, muted=0x92adad, accent=0x65ddc1,
  key=0x86baff, string=0xc9e39b, number=0xfec486, comment=0x7f9f99}
local languages = {"Plain Text","JSON","Lua","Python","C","C++","JavaScript","Java","Markdown","Shell","XML","YAML","INI"}
local ext = {json="JSON",lua="Lua",py="Python",c="C",h="C",cpp="C++",hpp="C++",
  js="JavaScript",java="Java",md="Markdown",sh="Shell",xml="XML",yml="YAML",yaml="YAML",ini="INI",conf="INI"}
local words={
  Lua="if else elseif end then do while for in function local return true false nil break repeat until goto",
  Python="if else elif while for in def return import from as class yield None True False break continue try except with async await lambda",
  C="if else while for return break continue const int void struct static switch case char long unsigned typedef enum sizeof",
  ["C++"]="if else while for return break continue const int void struct static switch case class public private new auto namespace template",
  JavaScript="if else while for in function return import from as class yield true false null const let var new switch case async await",
  Java="if else while for return import class true false null int void public private static new switch case extends throws",
  JSON="true false null", YAML="true false null yes no", Shell="if then elif else fi for in do done case esac function export local",
}
local keywordSets={}
for lang,list in pairs(words) do
  local set={}
  for word in list:gmatch("%S+") do set[word]=true end
  keywordSets[lang]=set
end
local function language(path)
  return ext[(path:match("%.([%w]+)$") or ""):lower()] or "Plain Text"
end
local function width(s) return utf8.len(s) or #s end
local function at(s,n) return utf8.offset(s,n) or (#s+1) end
local function part(s,a,b) return s:sub(at(s,a),b and at(s,b+1)-1 or #s) end
local function paint(x,y,s,fg,bg)
  if y<1 or y>H or x>W then return end
  term.setForeground(fg);term.setBackground(bg);term.set(x,y,part(s,1,W-x+1))
end
local function lineFill(y,bg) paint(1,y,(" "):rep(W),C.fg,bg) end
local function document(path, data)
  serial=serial+1
  local rows={}
  local normalized=(data or ""):gsub("\r\n","\n")
  for row in (normalized.."\n"):gmatch("(.-)\n") do rows[#rows+1]=row end
  local d={path=path, label=path and (path:match("[^/]+$") or path) or ("untitled-"..serial),
    lines=rows, x=1,y=1,top=1,left=1,lang=language(path or ""), past={},future={},revision=0,
    sequence=0,saved=0,folds={},crlf=data and data:find("\r\n",1,true)~=nil}
  docs[#docs+1]=d;active=#docs
  return d
end
document()
local function dirty(d) return d.saved~=d.revision end
local function colors(text, lang)
  local out,i={},1
  if lang=="Plain Text" then return out end
  while i<=#text do
    local first,c,style=i,text:sub(i,i),C.fg
    local startComment=((lang=="Lua" or lang=="SQL") and text:sub(i,i+1)=="--")
      or ((lang=="Python" or lang=="Shell" or lang=="YAML") and c=="#")
      or (lang=="INI" and (c==";" or c=="#"))
      or ((lang=="C" or lang=="C++" or lang=="Java" or lang=="JavaScript") and text:sub(i,i+1)=="//")
    if startComment then i,style=#text+1,C.comment
    elseif lang=="Markdown" and i==1 and c=="#" then i,style=#text+1,C.accent
    elseif c=="'" or c=='"' then
      i=i+1;style=C.string
      while i<=#text do
        local part=text:sub(i,i);i=i+1
        if part==c then break end
        if part=="\\" then i=i+1 end
      end
      if lang=="JSON" and text:sub(i):match("^%s*:") then style=C.key end
    elseif c:match("[%w_]") then
      local word=text:sub(i):match("^[%w_]+")
      i=i+#word
      if (keywordSets[lang] or {})[word] then style=C.key
      elseif c:match("%d") then style=C.number
      elseif lang=="XML" and text:sub(1,first-1):match("<[/!]?$") then style=C.key
      elseif (lang=="YAML" or lang=="INI") and text:sub(i):match("^%s*[:=]") then style=C.key end
    else
      if c:match("[{}%[%]()<>=:]") then style=C.accent end
      i=i+1
    end
    for byte=first,math.min(i-1,#text) do out[byte]=style end
  end
  return out
end
local function lineColors(text, lang, n)
  local slot=n%128
  local cached=highlightCache[slot]
  if not cached or cached.text~=text or cached.lang~=lang then
    cached={text=text,lang=lang,ink=colors(text,lang)}
    -- Avoid retaining per-byte tables for unusually long lines.
    if #text<=4096 then highlightCache[slot]=cached end
  end
  return cached.ink
end
local topMenus={{15,"File"},{23,"Edit"},{31,"View"},{39,"Encoding"},{51,"Language"},{63,"Settings"}}
local showNumbers, highlightLine = true, true
local function foldEnd(d,n,markerOnly)
  local line=d.lines[n]
  if not line or line:match("^%s*$") then return end
  local depth=#line:match("^%s*")
  local i=n+1
  while d.lines[i] and d.lines[i]:match("^%s*$") do i=i+1 end
  if not d.lines[i] or #d.lines[i]:match("^%s*")<=depth then return end
  if markerOnly then return true end
  while d.lines[i] and (d.lines[i]:match("^%s*$") or #d.lines[i]:match("^%s*")>depth) do i=i+1 end
  return i-1
end
local function drawHeader(d)
  lineFill(1,C.head);paint(2,1,"Notepad--",C.accent,C.head)
  for _,item in ipairs(topMenus) do
    paint(item[1],1," "..item[2].." ",menu==item[2] and C.accent or C.fg,menu==item[2] and C.tab or C.head)
  end
  lineFill(2,C.bar);tabs={}
  local first,x=math.max(1,active-math.max(1,(W-2)//20)+1),2
  for n=first,#docs do
    local tab=docs[n];local title=" "..part(tab.label,1,17)..(dirty(tab) and " * " or " ")
    if x+width(title)>W then break end
    local bg=n==active and C.tab or C.bar
    paint(x,2,title,n==active and C.accent or C.muted,bg)
    tabs[#tabs+1]={x,x+width(title)-1,n};x=x+width(title)+1
  end
end
local function draw()
  local d=docs[active]
  local old=previousView
  if not old or old.overlay or menu or old.doc~=d or old.tabs~=#docs or
      old.dirty~=dirty(d) or old.label~=d.label then drawHeader(d) end
  local n=d.top
  local rows={}
  for y=3,H-2 do
    rows[y]=n
    n=(d.folds[n] or n)+1
  end
  local reuse=old and old.doc==d and old.left==d.left and old.lang==d.lang
    and old.numbers==showNumbers and old.highlight==highlightLine
    and not old.overlay and not menu and not languageMenu
  visibleRows=rows
  previousView={doc=d,tabs=#docs,dirty=dirty(d),label=d.label,left=d.left,lang=d.lang,numbers=showNumbers,
    highlight=highlightLine,x=d.x,y=d.y,overlay=menu or languageMenu,rows=rows,lines={},folds={}}
  for y=3,H-2 do
    local n=rows[y]
    previousView.lines[y]=d.lines[n]
    local marker=d.folds[n] and "+" or (foldEnd(d,n,true) and "-")
    previousView.folds[y]=marker
    if reuse and old.rows[y]==n and old.lines[y]==d.lines[n] and old.folds[y]==marker
        and n~=old.y and n~=d.y then
      goto nextRow
    end
    do
    local text=d.lines[n]
    local bg=n==d.y and highlightLine and C.row or C.paper
    lineFill(y,bg);paint(1,y,text and showNumbers and string.format("%5d ",n) or "      ",C.muted,C.gutter)
    if text then
      if marker then paint(6,y,marker,C.accent,C.gutter) end
      local ink=lineColors(text,d.lang,n)
      local byte=at(text,d.left)
      local x=7
      while byte<=#text and x<=W do
        local fg=ink[byte] or C.fg
        local start, column=byte,x
        repeat
          byte=utf8.offset(text,2,byte) or (#text+1)
          x=x+1
        until byte>#text or x>W or (ink[byte] or C.fg)~=fg
        paint(column,y,text:sub(start,byte-1):gsub("\t"," "),fg,bg)
      end
      if n==d.y and d.x>=d.left and d.x-d.left+7<=W then
        local glyph=part(text,d.x,d.x)
        paint(7+d.x-d.left,y,glyph=="" and " " or glyph:gsub("\t"," "),C.gutter,C.accent)
      end
    end
    end
    ::nextRow::
  end
  local hint=dialog and (dialog.label..": "..dialog.input.."_") or (notice or "F2 New   F3 Open   F4 Save   Ctrl+F Find   F11 Find next")
  previousView.hint=hint
  if not old or old.hint~=hint or old.overlay then
    lineFill(H-1,C.bar)
    paint(2,H-1,hint,C.accent,C.bar)
  end
  local status=string.format("%s  |  %d lines  |  Ln %d, Col %d  |  %s  |  %s",
    d.lang,#d.lines,d.y,d.x,d.crlf and "CRLF" or "LF",dirty(d) and "Modified" or "Saved")
  previousView.status=status
  if not old or old.status~=status then
    if not old then lineFill(H,C.head) end
    local prior=old and old.status or ""
    local start=1
    while start<=#status and status:byte(start)==prior:byte(start) do start=start+1 end
    paint(1+start,H,status:sub(start)..(" "):rep(math.max(0,#prior-#status)),C.fg,C.head)
  end
  if languageMenu then
    for n,label in ipairs(languages) do
      paint(2,n+2,(" %-15s "):format(label),n==languageMenu and C.gutter or C.fg,n==languageMenu and C.accent or C.bar)
    end
  end
  if menu and menuItems then
    for _,item in ipairs(topMenus) do
      if item[2]==menu then
        for i,entry in ipairs(menuItems) do
          paint(item[1],i+1,(" %-23s "):format(entry[1]),C.fg,C.tab)
        end
      end
    end
  end
  computer.flushDisplay()
end
local function snapshot(d)
  return {lines={table.unpack(d.lines)}, x=d.x,y=d.y,revision=d.revision,crlf=d.crlf}
end
local function edit(d)
  if #d.lines>6000 then return false end
  d.past[#d.past+1]=snapshot(d)
  if #d.past>20 then table.remove(d.past,1) end
  d.future={};d.folds={};d.sequence=d.sequence+1;d.revision=d.sequence
  return true
end
local function restore(d, from, to)
  local state=table.remove(from)
  if not state then return end
  to[#to+1]=snapshot(d)
  d.lines,d.x,d.y,d.revision,d.crlf=state.lines,state.x,state.y,state.revision,state.crlf
  d.folds={}
end
local function show(d)
  for start,last in pairs(d.folds) do if d.y>start and d.y<=last then d.folds[start]=nil end end
  d.top=math.max(1,math.min(d.top,d.y))
  d.top=math.max(d.top,d.y-H+5)
  d.left=math.max(1,math.min(d.left,d.x))
  d.left=math.max(d.left,d.x-W+7)
end
local function ask(label, fn) dialog={label=label,input="",submit=fn} end
local function pathOf(name)
  if name:sub(1,1)=="/" then return name end
  return "/home/"..name
end
local function open(name)
  local path=pathOf(name)
  for n,d in ipairs(docs) do if d.path==path then active=n;return end end
  local f=io.open(path,"r")
  if not f then notice="Cannot open "..path;return end
  local data=f:read("*a");f:close()
  if not data or #data>262144 or not utf8.len(data) or data:find("\0",1,true) then notice="Expected a text file up to 256 KiB";return end
  document(path,data)
end
local function save(d,name)
  local path=name and pathOf(name) or d.path
  if not path then ask("Save as",function(value) if value~="" then save(d,value) end end);return end
  local f,err=io.open(path,"w")
  if not f then notice=tostring(err);return end
  local ok,why=f:write(table.concat(d.lines,d.crlf and "\r\n" or "\n"))
  if not ok then notice=tostring(why);return end
  ok,why=f:close()
  if not ok then notice=tostring(why);return end
  if not d.path then d.lang=language(path) end
  d.path=path;d.label=path:match("[^/]+$") or path;d.saved=d.revision
  notice="Saved "..path
end
local function find(d, value)
  if value=="" then return end
  d.search=value
  for offset=0,#d.lines do
    local n=(d.y+offset-1)%#d.lines+1
    local at=d.lines[n]:find(value,offset==0 and at(d.lines[n],d.x+1) or 1,true)
    if at then d.x,d.y=width(d.lines[n]:sub(1,at-1))+1,n;notice="Found "..value;return end
  end
  notice="No match for "..value
end
local function closeTab()
  if dirty(docs[active]) then notice="Unsaved changes. Save before closing.";return end
  table.remove(docs,active)
  active=math.max(1,math.min(active,#docs))
  if #docs==0 then document() end
end
local function exit()
  for _,d in ipairs(docs) do if dirty(d) then notice="Unsaved changes. Save before exiting.";return false end end
  return true
end
local function action(key,d)
  if key==60 then document()
  elseif key==61 then ask("Open file",function(n) if n~="" then open(n) end end)
  elseif key==62 then save(d)
  elseif key==63 then ask("Find text",function(n) find(d,n) end)
  elseif key==64 then restore(d,d.past,d.future)
  elseif key==65 then restore(d,d.future,d.past)
  elseif key==66 then
    languageMenu=1
    for n,label in ipairs(languages) do if label==d.lang then languageMenu=n end end
  elseif key==67 then closeTab()
  elseif key==68 then return exit()
  elseif key==87 then if d.search then find(d,d.search) end end
end
local function input(d,c,key)
  local row=d.lines[d.y]
  if key==203 then d.x=math.max(1,d.x-1)
  elseif key==205 then d.x=math.min(width(row)+1,d.x+1)
  elseif key==200 or key==208 or key==201 or key==209 then
    local delta=({[200]=-1,[208]=1,[201]=-(H-4),[209]=H-4})[key]
    d.y=math.max(1,math.min(#d.lines,d.y+delta));d.x=math.min(d.x,width(d.lines[d.y])+1)
  elseif key==199 then d.x=1
  elseif key==207 then d.x=width(row)+1
  elseif c==13 or c==10 or key==28 then
    if edit(d) then
      d.lines[d.y]=part(row,1,d.x-1);table.insert(d.lines,d.y+1,part(row,d.x))
      d.y,d.x=d.y+1,1
    end
  elseif c==8 or key==14 then
    if d.x>1 and edit(d) then
      d.lines[d.y]=part(row,1,d.x-2)..part(row,d.x);d.x=d.x-1
    elseif d.x==1 and d.y>1 and edit(d) then
      table.remove(d.lines,d.y);d.y=d.y-1;d.x=width(d.lines[d.y])+1;d.lines[d.y]=d.lines[d.y]..row
    end
  elseif key==211 then
    if d.x<=width(row) and edit(d) then d.lines[d.y]=part(row,1,d.x-1)..part(row,d.x+1)
    elseif d.x>width(row) and d.y<#d.lines and edit(d) then d.lines[d.y]=row..table.remove(d.lines,d.y+1) end
  elseif c==9 or key==15 or (c>=32 and c<=0xffff and not (c>=0xd800 and c<=0xdfff)) then
    if edit(d) then
      local value=(c==9 or key==15) and "    " or utf8.char(c)
      d.lines[d.y]=part(row,1,d.x-1)..value..part(row,d.x);d.x=d.x+width(value)
    end
  end
end
local function openMenu(name,d)
  menu=name
  local function command(key) return function() return action(key,d) end end
  local all={
    File={{"New tab          F2",command(60)},{"Open file        F3",command(61)},
      {"Save             F4",command(62)},{"Save As",function() ask("Save as",function(v) if v~="" then save(d,v) end end) end},
      {"Close tab        F9",command(67)},{"Exit            F10",command(68)}},
    Edit={{"Undo             F6",command(64)},{"Redo             F7",command(65)}},
    View={{"Previous tab",function() active=(active-2)%#docs+1 end},
      {"Next tab",function() active=active%#docs+1 end}},
    Encoding={{"LF line endings",function() if d.crlf and edit(d) then d.crlf=false end end},
      {"CRLF line endings",function() if not d.crlf and edit(d) then d.crlf=true end end}},
    Language={{"Choose syntax    F8",command(66)}},
    Settings={{"Toggle line numbers",function() showNumbers=not showNumbers end},
      {"Toggle current line",function() highlightLine=not highlightLine end}},
  }
  menuItems=all[name]
end
local redraw,burst=true,0
while true do
  -- Coalesce queued keys, but never wait for a timer before painting a single key.
  local name,_,a,b,direction
  if burst>0 and burst<16 then name,_,a,b,direction=event.pull(0) end
  if not name then
    if redraw then draw();redraw=false end
    burst=0
    name,_,a,b,direction=event.pull()
  end
  burst=burst+1
  local d=docs[active]
  if name=="key_down" then
    redraw=true
    if menu then menu=nil
    elseif languageMenu then
      if b==1 or b==66 then languageMenu=nil
      elseif b==200 or b==208 then languageMenu=(languageMenu+(b==200 and -2 or 0))%#languages+1
      elseif b==28 or a==13 or a==10 then d.lang=languages[languageMenu];languageMenu=nil end
    elseif dialog then
      if b==1 then dialog=nil
      elseif b==28 or a==13 or a==10 then local old=dialog;dialog=nil;old.submit(old.input)
      elseif b==14 or a==8 then dialog.input=part(dialog.input,1,width(dialog.input)-1)
      elseif a>=32 and a<=0xffff and not (a>=0xd800 and a<=0xdfff) and #dialog.input<100 then dialog.input=dialog.input..utf8.char(a) end
    elseif (b>=60 and b<=68) or b==87 then
      if action(b,d) then return end
    elseif a==19 then save(d)
    elseif a==15 then ask("Open file",open)
    elseif a==6 and b==33 then ask("Find text",function(n) find(d,n) end)
    elseif a==26 then restore(d,d.past,d.future)
    else input(d,a,b) end
    show(docs[active])
  elseif name=="touch" then
    redraw=true
    if menu and b>1 then
      local entry=menuItems[b-1]
      for _,item in ipairs(topMenus) do
        if item[2]==menu and entry and a>=item[1] and a<item[1]+25 then
          menu=nil
          if entry[2]() then return end
          break
        end
      end
      menu=nil
    elseif languageMenu then
      if a>=2 and a<=18 and languages[b-2] then d.lang=languages[b-2] end
      languageMenu=nil
    elseif b==1 then
      local previous=menu;menu=nil
      for _,item in ipairs(topMenus) do
        if a>=item[1] and a<=item[1]+#item[2]+1 and previous~=item[2] then openMenu(item[2],d);break end
      end
    elseif b==2 then
      for _,tab in ipairs(tabs) do if a>=tab[1] and a<=tab[2] then active=tab[3];break end end
    elseif not dialog and b>=3 and b<=H-2 then
      local n=math.min(#d.lines,visibleRows[b] or d.top)
      if a==6 then
        if d.folds[n] then d.folds[n]=nil
        else
          d.folds[n]=foldEnd(d,n)
          if d.folds[n] and d.y>n and d.y<=d.folds[n] then d.y,d.x=n,1 end
        end
      else
        d.y=n;d.x=math.max(1,math.min(width(d.lines[d.y])+1,d.left+a-7))
      end
    end
  elseif name=="scroll" and not dialog then
    local top=math.max(1,math.min(#d.lines,d.top-3*direction))
    redraw=top~=d.top
    d.top=top
  elseif name=="interrupted" and exit() then return end
end
]],
}

local function readFile(path)
  if sources[path] then return sources[path] end
  local ok, text=pcall(selene.read,path:gsub("^/home/",""))
  if ok then return text end
end
local function writeFile(path,text) return selene.write(path:gsub("^/home/",""),text) end
local ok, reason = pcall(dashboard,selene and selene.components or {},
  function(path) return sources[path] or (dashboard_read or readFile)(path) end,
  dashboard_write or writeFile,{...},"/home/notepad.lua")
if selene then selene.clear() end
if not ok then error(reason,0) end
]==]
local ok, old = pcall(selene.read, "notepad.lua")
if not ok or old ~= program then selene.write("notepad.lua", program) end
print("Installed Notepad-- 1.1. Run: run notepad.lua")
