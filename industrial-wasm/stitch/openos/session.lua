local core=require("stitch.core")
local term,event,unicode=require("term"),require("event"),require("unicode")
local M={}
function M.session(adapter,options)
  options=options or {}
  local prefs=core.settings((os.getenv("HOME") or "/home").."/.stitchrc")
  options.theme=options.theme or prefs.theme;options.prompt=options.prompt or prefs.prompt
  assert((options.theme or "default"):match("^[%w_-]+$"),"invalid theme")
  local gpu=assert(term.gpu())
  local original,palette=gpu.getForeground()
  local paper,paperPalette=gpu.getBackground()
  local colors=core.settings("/usr/share/stitch/themes/"..(options.theme or "default")..".theme")
  local lang=core.language(options.language or "shell")
  local commands=adapter.commands()
  local text,pos="",0
  local history,idx,draft={},1,""
  local path=(os.getenv("HOME") or "/home").."/.stitch-history"
  for l in (not options.multiline and core.read(path) or ""):gmatch("[^\r\n]+") do history[#history+1]=l end
  idx=#history+1
  local undo,redo={},{}
  local function push(t) t[#t+1]={text,pos};if #t>32 then table.remove(t,1) end end
  local function insert(s) if #text+#s>4096 then return end;text=text:sub(1,pos)..s..text:sub(pos+1);pos=pos+#s end
  local candidates,choice,originalLine,suggestion,lexState
  local glyph={}
  local anchor
  local function reset() glyph={};anchor=nil end
  local function draw(finished)
    local w=gpu.getResolution()
    if not anchor then
      if term.getCursor()>1 then io.write("\n") end
      io.write(options.prompt or adapter.prompt());io.flush()
      anchor=term.getCursor()
    end
    local cells={}
    local function add(s,k) for i=1,#s do cells[#cells+1]={s:sub(i,i),k} end end

    local lookup=commands;if options.language then lookup=nil end
    for _,span in ipairs(core.tokens(text,lang,lookup,lexState)) do add(span[1],span[2]) end
    suggestion=nil
    if not finished and #text>0 and pos==#text then for i=#history,1,-1 do local h=history[i];if #h>#text and h:sub(1,#text)==text then suggestion=h;add(h:sub(#text+1),"suggestion");break end end end
    if not finished and not suggestion and not options.language and pos==#text and #text>0 then
      if not text:find("%s") then
        for name in pairs(commands) do
          if #name>#text and name:sub(1,#text)==text and (not suggestion or name<suggestion) then suggestion=name end
        end
      elseif text:match("%S$") then
        for _,name in ipairs(adapter.complete(text)) do
          if #name>#text and name:sub(1,#text)==text then suggestion=name;break end
        end
      end
      if suggestion then add(suggestion:sub(#text+1),"suggestion") end
    end
    if not finished then
      local caret=pos+1
      cells[caret]={cells[caret] and cells[caret][1] or " ","caret"}
    end
    local offset=math.max(0,anchor+pos-w)
    local _,y=term.getCursor();term.setCursorBlink(false)
    local nextGlyph={};local i=1;w=w-anchor+1
    while i<=w do
      local a=cells[i+offset] or {" ","argument"};local key=a[2]..a[1];nextGlyph[i]=key
      if glyph[i]==key or (not glyph[i] and not cells[i+offset]) then i=i+1
      else local run=a[1];local j=i+1
        while j<=w do local b=cells[j+offset] or {" ","argument"};if b[2]~=a[2] or glyph[j]==b[2]..b[1] or (not glyph[j] and not cells[j+offset]) then break end
          run=run..b[1];nextGlyph[j]=b[2]..b[1];j=j+1 end
        if a[2]=="caret" then gpu.setBackground(0xd0d0d0);gpu.setForeground(0x151515)
        elseif gpu.getDepth()>1 then gpu.setForeground(tonumber(colors[a[2]] or "ffffff",16)) end
        gpu.set(anchor+i-1,y,run);if a[2]=="caret" then gpu.setBackground(paper,paperPalette) end;i=j
      end
    end
    glyph=nextGlyph;term.setCursor(anchor+pos-offset,y);term.setCursorBlink(false)
  end
  local payload=""
  local function read()
    while true do local e,_,c,k=event.pull()
      if e=="clipboard" then payload=c;return 300
      elseif e=="interrupted" then return 3
      elseif e=="key_down" then
        if c==4 and text=="" then
          if not options.login then draw(true);return -1 end
        elseif k==15 then return 9
        elseif k==200 or k==208 or k==203 or k==205 or k==199 or k==207 or k==211 then return 512+k
        elseif c and c>0 then return c end
      end
    end
  end
  local function edit(k)
    if k~=9 then candidates=nil end
    if k==712 or k==720 then
      if idx==#history+1 then draft=text end
      idx=math.max(1,math.min(#history+1,idx+(k==712 and -1 or 1)));text=history[idx] or draft;pos=#text
    elseif k==26 or k==25 then local a,b=undo,redo;if k==25 then a,b=b,a end
      if #a>0 then push(b);local s=table.remove(a);text,pos=s[1],s[2] end
    else push(undo);redo={}
      if k==9 then if not candidates then originalLine=text:sub(pos+1);local prefix=text:sub(1,pos)
          candidates=options.language and {} or adapter.complete(prefix)
          local before,word=prefix:match("^(.-)([%w_]+)$")
          if before and options.language then for token in pairs(lang.words) do if token:sub(1,#word)==word then candidates[#candidates+1]=before..token end end;table.sort(candidates) end
          choice=0 end
        if #candidates>0 then choice=choice%#candidates+1;text=candidates[choice]..originalLine;pos=#candidates[choice] end
      elseif k==3 then text="";pos=0
      elseif k==23 then local prefix=text:sub(1,pos):gsub("%S*%s*$","");text=prefix..text:sub(pos+1);pos=#prefix
      elseif k==18 then for i=idx-1,1,-1 do if history[i]:find(text,1,true) then idx=i;text=history[i];pos=#text;break end end
      elseif k==300 then insert(payload:gsub("[\r\n]+"," "):gsub("[^ -~]",""))
      elseif k>=32 and k<=126 then insert(string.char(k)) end
    end
  end
  local function submit()
    local line=text;draw(true);term.setCursorBlink(false);gpu.setForeground(original,palette);io.write("\n")
    if line=="exit" and not options.submit then return 0 end
    if line~="" or options.submit then
      if not options.multiline and history[#history]~=line then history[#history+1]=line;if #history>128 then table.remove(history,1) end
        local f=io.open(path,"w");if f then f:write(table.concat(history,"\n"),"\n");f:close() end end
      if options.multiline then local _,nextState=core.tokens(line,lang,nil,lexState);lexState=nextState end
      if options.finish and options.finish(line) then return 0 end
      local ok,why=(options.submit or adapter.execute)(line);if not ok and why then io.stderr:write(tostring(why),"\n") end
    end
    idx=#history+1;text="";pos=0;draft="";undo={};redo={};candidates=nil;reset();return 1
  end
  local vm=require("stitch.wasm")(assert(core.read("/usr/share/stitch/stitch.wasm")),{draw=draw,read=read,edit=edit,submit=submit,
    cursor=function() return pos end,size=function() return #text end,
    move=function(n) if n>#text and suggestion then text=suggestion;n=#text end;pos=math.max(0,math.min(#text,n));candidates=nil end,
    erase=function(a,b) a=math.max(a,0);b=math.min(b,#text);if a<b then push(undo);redo={};text=text:sub(1,a)..text:sub(b+1);pos=a;candidates=nil end end})
  local ok,why=pcall(vm.session);term.setCursorBlink(false);gpu.setForeground(original,palette);if not ok then error(why,0) end
end
return M

