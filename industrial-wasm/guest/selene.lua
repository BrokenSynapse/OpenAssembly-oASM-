-- Selene kernel. The journal indexes file spans and reads contents on demand.
local function word(at)
  local shift = at % 4 * 8
  local a = storage(1, at - at % 4)
  if shift == 0 then return a end
  return ((a >> shift) | (storage(1, at - at % 4 + 4) << (32 - shift))) & 0xffffffff
end

local base, limit
for slot = 0, 3 do
  local entry = 446 + 16 * slot
  if word(entry + 4) & 255 == 0xdb then
    base = word(entry + 8) * 512
    limit = base + word(entry + 12) * 512
    break
  end
end
assert(base and base >= 512 and base < limit and limit <= storage(0), "Invalid Selene volume")

local function read(at, size)
  if size == 0 then return "" end
  local parts = {}
  while size > 0 do
    local block = blockread(9, at):sub(1, size)
    assert(#block > 0, "Disk read failed")
    parts[#parts + 1] = block
    at, size = at + #block, size - #block
  end
  return table.concat(parts)
end

local entries, tail = {}, base
local function refreshJournal()
  while tail + 4 <= limit do
    local size = word(tail)
    if size == 0 then break end
    assert(size >= 3 and tail + 4 + size <= limit, "Damaged Selene record")
    local count, flags = string.unpack("BB", read(tail + 4, 2))
    assert(count > 0 and count + 2 <= size and flags <= 1, "Damaged Selene file")
    local name = read(tail + 6, count)
    entries[name] = flags == 0 and {tail + 6 + count, size - count - 2} or nil
    tail = tail + 4 + (size + 3) // 4 * 4
  end
end
refreshJournal()

local function filename(name)
  assert(type(name) == "string", "Expected a file path")
  name = name:gsub("^/+", "")
  assert(#name <= 96 and name:match("^[%w_.-]+$") and name ~= "." and name ~= "..",
         "Expected a file name in the Selene volume")
  return name
end

local function save(name, data, deleted)
  refreshJournal()
  name = filename(name)
  local size = 2 + #name + #data
  local span = (size + 3) // 4 * 4
  assert(tail + 8 + span <= limit, "Selene volume is full")
  local record = string.pack("BB", #name, deleted and 1 or 0) .. name .. data
  record = record .. string.rep("\0", span - size)
  for i = 1, span, 4 do storage(2, tail + 3 + i, string.unpack("<I4", record, i)) end
  storage(2, tail + 4 + span, 0)
  storage(2, tail, size)
  entries[name] = not deleted and {tail + 6 + #name, #data} or nil
  tail = tail + 4 + span
end

local x, y, ink = 0, 0, 0xdce7ff
console(18, 1)
local function setColor(color)
  if ink ~= color then ink = color; console(14, ink, 0) end
end
local function newline()
  x = 0
  if y < 24 then y = y + 1; return end
  console(7, (24 << 24) | (80 << 16) | (1 << 8), 0xff00)
  console(6, (1 << 24) | (80 << 16) | (24 << 8), 32)
end
local function write(text, color)
  setColor(color or 0xdce7ff)
  for i = 1, #text do
    local c = text:byte(i)
    if c == 10 then newline()
    elseif c >= 32 then
      if x >= 80 then newline() end
      console(5, y * 80 + x, c)
      x = x + 1
    end
  end
end

local function say(...)
  local n = select("#", ...)
  for i = 1, n do
    if i > 1 then write("  ") end
    write(tostring(select(i, ...)))
  end
  write("\n")
end

local platform = {
  components = component,
  clear = function()
    console(6, (25 << 24) | (80 << 16), 32)
    x, y = 0, 0
  end,
  uptime = uptime,
  poll = function() return console(17, 0) end,
  wait = function() return console(17, 1) end,
  yield = function() console(20) end,
  graphics = function(op, a, b) return gpu(op, a or 0, b or 0) end,
  read = function(name)
    refreshJournal()
    local span = assert(entries[filename(name)], "File not found")
    return read(span[1], span[2])
  end,
  write = function(name, data) return save(name, data) end,
}
local env = setmetatable({selene = platform, print = say}, {__index = _G})
env._G = env
local commands = {}
local function download(method, argument, cap)
  discover(true)
  local address = assert(component.list("internet", true)(), "No reachable Satellite Internet Relay")
  local token, reason = component.invoke(address, method, argument)
  assert(token, reason or "Request refused")
  local deadline = uptime() + 60
  local function call(method, ...)
    local value, failure = component.invoke(address, "iocStream", token, method, ...)
    if value == nil and failure then error(failure, 0) end
    return value
  end
  local function wait()
    assert(uptime() < deadline, "Request timed out")
    console(20)
  end
  local ok, data = pcall(function()
    while not call("finishConnect") do wait() end
    local status = call("response")
    assert(type(status) == "number" and status >= 200 and status < 300,
           "Request failed (HTTP " .. tostring(status) .. ")")
    local chunks, size = {}, 0
    while true do
      local chunk = call("read", 4096)
      if chunk == nil then break end
      if #chunk == 0 then wait() else
        size = size + #chunk
        assert(size <= cap, "Insufficient disk space or memory for download")
        chunks[#chunks + 1] = chunk
        deadline = uptime() + 60
      end
    end
    return table.concat(chunks)
  end)
  pcall(call, "close")
  if not ok then error(data, 0) end
  return data
end
local function fetch(args)
  local id, dest = args:match("^get%s+([a-zA-Z0-9]+)%s+(%S+)$")
  local action = "get"
  if not id then
    id = args:match("^run%s+([a-zA-Z0-9]+)%s*$")
    action, dest = "run", ""
  end
  assert(id and #id <= 64 and
         ((action == "get" and dest:match("^%S+$")) or (action == "run" and dest == "")),
         "Usage: pastebin get ID FILE or pastebin run ID")
  if action == "get" then
    dest = filename(dest)
    assert(not entries[dest], "Destination already exists")
  end
  local cap = math.min(1024 * 1024, ioc_heap(true) // 4)
  if action == "get" then cap = math.min(cap, limit - tail - #dest - 16) end
  local data = download("request", "https://pastebin.com/raw/" .. id, cap)
  if action == "run" then
    return assert(load(data, "=pastebin:" .. id, "t", env))()
  end
  save(dest, data)
  say("Saved", #data, dest)
end

-- INSERT_FETCH_ART
function commands.fastfetch(args)
  -- Converted from art/fastfetch/selene-round.png using ASCII Magic.
  local art = {
    "                      .:::.",
    "                   :=++=:",
    "                 :+++=:.",
    "               .+**+=:.",
    "              .#%#*+-.",
    "              *#*++-.",
    "             =#=-==-.",
    "             **===-:.",
    "             +#*+-::.",
    "             -*#+-::.",
    "              *#*+=-:",
    "              .##*+=-.",
    "                +#*+=:",
    "                 :+*+=:",
    "                   .-==-.",
    "                      .:::.",
  }
  local function hardware(op, fallback)
    local chars = {}
    for index = 0, 94 do
      local c = console(op, index)
      if c == 0 then break end
      chars[#chars + 1] = string.char(c)
    end
    return #chars == 0 and fallback or table.concat(chars)
  end
  local stats = {
    {"OS", "Selene 1.0.0"},
    {"Host", "OpenAssembly"},
    {"Kernel", ioc_lua_release .. " / wasm32"},
    {"Uptime", math.floor(uptime()) .. " s"},
    {"Shell", "Selene"},
    {"Resolution", "80x25 cells"},
    {"DE", "None"},
    {"Terminal", "oASM"},
    {"CPU", hardware(22, "oASM CPU (" .. console(0) .. ") @ unknown")},
    {"GPU", hardware(23, "Unknown")},
    {"Memory", ((ioc_heap(false) - ioc_heap(true)) // 1024) .. " KiB Lua heap in use"},
    {"Disk", ((limit - tail) // 1024) .. " KiB free on volume"},
  }
  local shades = " .:-=+*#%@"
  local colors = {0x647ea8, 0x677bb2, 0x7692cb, 0x7e9fe2, 0x8eb4ed,
                  0xa8caff, 0xbcd6f5, 0xd5e3fb, 0xe8ebff, 0xf9f7ff}
  local inline = (args == "" or args == "--hd") and hd_art and ioc_show_fetch(hd_art, y, colors)
  if inline then
    stats[6][2] = "1280x720"
    table.insert(stats, 1, {"--------------", ""})
    table.insert(stats, 1, {"Selene 1.0.0", ""})
  end
  for i = 1, math.max(inline and 18 or #art, #stats) do
    local row = not inline and art[i] or ""
    for j = 1, #row do
      local glyph = row:sub(j, j)
      write(glyph, colors[shades:find(glyph, 1, true)])
    end
    write(string.rep(" ", 42 - #row))
    local field = stats[i]
    if field then
      write(string.format(field[1] == "CPU" and #field[2] > 26 and "%s " or "%-12s", (field[2] == "" and field[1] or field[1] .. ":")), 0x9dbaff)
      say(field[2])
    else say("") end
  end
end
function commands.help(args)
  if args == "spi" then return commands.spi("--help") end
  say("fastfetch [--text]  files  cat FILE  write FILE TEXT  rm FILE  run FILE")
  say("devices  pastebin get ID FILE  pastebin run ID  exit")
  say("spi -a PACKAGE  spi --help  pkg (compatibility)")
  say("Enter Lua expressions or statements directly. Use selene.components for hardware.")
  say("Tab completes names. Up/Down recall commands. Ctrl+D shuts down.")
end
function commands.files()
  local names = {}
  for name in pairs(entries) do names[#names + 1] = name end
  table.sort(names)
  for _, name in ipairs(names) do say(name) end
end
function commands.cat(args) say(platform.read(args)) end
function commands.write(args)
  local name, data = args:match("^(%S+)%s+(.*)$")
  assert(name, "Usage: write FILE TEXT")
  save(name, data)
end
function commands.rm(args)
  assert(entries[filename(args)], "File not found")
  save(args, "", true)
end
function commands.run(args)
  local words = {}
  for word in args:gmatch("%S+") do words[#words + 1] = word end
  local path = assert(words[1], "Usage: run FILE [ARG ...]")
  local program = assert(load(platform.read(path), "@" .. path, "t", env))
  local id = console(44, 1, 0)
  assert(id ~= 4294967295 and id >= 0, "Task unavailable")
  if id == 0 then
    local ok, err = pcall(program, table.unpack(words, 2))
    if not ok then say(err) end
    console(45, ok and 0 or 1, 0)
  end
end
function commands.upgrade(args)
  assert(args == "", "Usage: upgrade")
  say("Upgrading from the OS disc...")
  gpu(39, 0, 0)
  say("Upgrade refused or interrupted. Insert the matching disc and close other tasks.")
end
function commands.devices()
  for address, kind in component.list() do say(kind, address) end
end
commands.pastebin = fetch

local packages = nil
local function packageArguments(args)
  local action, name = args:match("^(%S+)%s*(.-)%s*$")
  if not action then return "", "" end
  if name:sub(1, 1) == '"' or name:sub(1, 1) == "'" then
    if #name < 2 or name:sub(-1) ~= name:sub(1, 1) then return "", "" end
    name = name:sub(2, -2)
  end
  if name ~= "" and not name:match("^[%w_.-]+$") then return "", "" end
  return action, name
end

function commands.pkg(args)
  local action, name = packageArguments(args)
  if (action == "refresh" or action == "list") and name == "" then
    if action == "refresh" or not packages then
      local rows = download("repoIndex", "selene", 65536)
      local nextIndex = {}
      for line in rows:gmatch("[^\n]+") do
        local key, version, id = line:match("^([^\t]+)\t([^\t]+)\t([^\t]+)$")
        assert(id, "Invalid repository response")
        nextIndex[key] = {version, id}
      end
      packages = nextIndex
    end
    local names = {}
    for key in pairs(packages) do names[#names + 1] = key end
    table.sort(names)
    for _, key in ipairs(names) do say(key, packages[key][1]) end
    if #names == 0 then say("No packages for Selene") end
  elseif (action == "install" or action == "update") and name ~= "" then
    commands.pkg("refresh")
    local selected = assert(packages[name], "Package unavailable for Selene")
    say(action, name, selected[1])
    fetch("run " .. selected[2])
  else
    say("pkg refresh | list | install NAME | update NAME")
  end
end

local spiFlags = {["-a"]="install", ["-u"]="update", ["-r"]="refresh", ["-l"]="list"}
function commands.spi(args)
  local flag, name = packageArguments(args)
  local action = spiFlags[flag]
  if action and (name ~= "") == (flag == "-a" or flag == "-u") then
    return commands.pkg(action .. (name ~= "" and " " .. name or ""))
  end
  say("spi -a PACKAGE   Install a package")
  say("spi -u PACKAGE   Update a package")
  say("spi -r           Refresh the package catalog")
  say("spi -l           List catalog packages")
  say("spi -h, --help   Show this help")
end

local keywords = {}
for word in ("and break do else elseif end false for function goto if in local nil not or repeat return then true until while"):gmatch("%S+") do
  keywords[word] = true
end
local function completions(text)
  local prefix, stem = text:match("^(.-)([%w_.-]+)$")
  local function packagePrefix(value)
    return value:match("^pkg%s+install%s+[\"']?$") or value:match("^pkg%s+update%s+[\"']?$")
      or value:match("^spi%s+-[au]%s+[\"']?$")
  end
  if not stem then
    if text:match("^pkg%s+$") or text:match("^spi%s+$") or packagePrefix(text) then prefix, stem = text, ""
    else return {} end
  end
  local seen, matches = {}, {}
  local function scan(list)
    for name in pairs(list) do
      if type(name) == "string" and #name > #stem and name:sub(1, #stem) == stem and not seen[name] then
        seen[name] = true
        matches[#matches + 1] = name:sub(#stem + 1)
      end
    end
  end
  if packagePrefix(prefix) then scan(packages or {})
  elseif prefix:match("^spi%s+$") then scan({["-a"]=true,["-u"]=true,["-r"]=true,["-l"]=true,["-h"]=true,["--help"]=true})
  elseif prefix:match("^pkg%s+$") then scan({install=true, list=true, refresh=true, update=true})
  elseif prefix == "" then scan(commands); scan(keywords); scan(env); scan(_G)
  else scan(entries) end
  table.sort(matches)
  return matches
end

local function palette(text)
  local colors, i = {}, 1
  while i <= #text do
    local start, c, color = i, text:sub(i, i), 0xdce7ff
    if text:sub(i, i + 1) == "--" then
      i, color = #text + 1, 0x8996a8
    elseif c == "'" or c == '"' then
      i, color = i + 1, 0xadd0b0
      while i <= #text do
        local byte = text:sub(i, i)
        i = i + 1
        if byte == c then break end
        if byte == "\\" then i = i + 1 end
      end
    elseif c:match("[%w_]") then
      local token = text:match("^[%w_]+", i)
      i = i + #token
      if keywords[token] or (start == 1 and commands[token]) then color = 0x9dbaff
      elseif c:match("%d") then color = 0xe7ca82 end
    else i = i + 1 end
    for index = start, math.min(i - 1, #text) do colors[index] = color end
  end
  return colors
end

local history = {}
local function line()
  local prompt, text, draft, pos, selected = "selene> ", "", "", 0, #history + 1
  write(prompt, 0x9dbaff)
  local origin, width = x, 80 - x
  local old, colors, drawn = "", {}, 0
  local base, choices, index
  while true do
    local matches = not base and pos == #text and completions(text) or {}
    local suffix = matches[1] or ""
    local offset = math.max(0, pos - width + 1)
    local visible = (text .. suffix):sub(offset + 1, offset + width)
    local logicalStyles, styles = palette(text), {}
    for i = 1, #visible do styles[i] = logicalStyles[offset + i] or 0x707b92 end
    local keep = 0
    while keep < #visible and visible:byte(keep + 1) == old:byte(keep + 1)
        and styles[keep + 1] == colors[keep + 1] do keep = keep + 1 end
    for i = keep + 1, math.max(drawn, #visible) do
      setColor(styles[i] or 0xdce7ff)
      console(5, y * 80 + origin + i - 1, visible:byte(i) or 32)
    end
    old, colors, drawn = visible, styles, #visible
    console(12, y * 80 + origin + pos - offset)
    local c = console(13)
    if c ~= 9 then base = nil end
    if c == 4 or c == 10 or c == 13 then
      setColor(0xdce7ff)
      for i = #text - offset + 1, drawn do console(5, y * 80 + origin + i - 1, 32) end
      console(12, -1); newline()
      if c == 4 then return nil end
      if text ~= "" and history[#history] ~= text then
        history[#history + 1] = text
        if #history > 32 then table.remove(history, 1) end
      end
      return text
    elseif c == 9 then
      if not base and #matches > 0 then
        base, choices, index = text, matches, 0
      end
      if base then
        index = index % #choices + 1
        if #base + #choices[index] <= 1024 then
          text = base .. choices[index]; pos = #text
        end
      end
    elseif c == 6 and suffix ~= "" and #text + #suffix <= 1024 then
      text = text .. suffix; pos = #text
    elseif c == 2 then pos = math.max(0, pos - 1)
    elseif c == 6 then pos = math.min(#text, pos + 1)
    elseif (c == 8 or c == 127) and pos > 0 then
      text = text:sub(1, pos - 1) .. text:sub(pos + 1); pos = pos - 1
    elseif c == 16 or c == 14 then
      if selected == #history + 1 then draft = text end
      selected = math.max(1, math.min(#history + 1, selected + (c == 16 and -1 or 1)))
      text = history[selected] or draft; pos = #text
    elseif c >= 32 and c < 127 and #text < 1024 then
      text = text:sub(1, pos) .. string.char(c) .. text:sub(pos + 1); pos = pos + 1
    end
  end
end

collectgarbage("generational")
local started = false
write("Selene 1.0.0", 0x9dbaff); say(" / " .. ioc_lua_release .. "   Type help.")
while true do
  -- BEGIN default shell
  refreshJournal()
  if not entries["stitch.lua"] then started = false
  elseif not started then
    started = true
    local ok, err = pcall(function()
      local program = platform.read("stitch.lua")
      assert(program:match("^%-%- Stitch shell v1\n"), "Unrecognized stitch.lua")
      assert(load(program, "@stitch.lua", "t", env))()
    end)
    platform.clear()
    if not ok then say(err) end
    say("Returned to Selene.")
  end
  -- END default shell
  local text = line()
  if not text or text == "exit" then return end
  refreshJournal()
  local command, args = text:match("^%s*([%w_]+)%s*(.*)$")
  local action = command and commands[command]
  if action and (args == "" or text:match("^%s*[%w_]+%s")) then
    local ok, err = pcall(action, args)
    if not ok then say(err) end
  elseif text:match("%S") then
    local fn, err = load("return " .. text, "=console", "t", env)
    if not fn then fn, err = load(text, "=console", "t", env) end
    if fn then
      local values = table.pack(pcall(fn))
      if values.n > 1 then say(table.unpack(values, 2, values.n)) end
    else say(err) end
  end
end
