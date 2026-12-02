"""Build an independent OpenOS LTS volume from the installed upstream loot disk."""
import argparse
import io
import struct
import subprocess
import zipfile
from pathlib import Path
import pycdlib
from build import ROOT, SDK, OUT

parser = argparse.ArgumentParser()
parser.add_argument("oc_jar", type=Path)
args = parser.parse_args()
prefix = "assets/opencomputers/loot/openos"
with zipfile.ZipFile(args.oc_jar) as jar:
    stock = {p[len(prefix):]: jar.read(p) for p in jar.namelist()
             if p.startswith(prefix + "/") and not p.endswith("/")}
    stock["/usr/share/licenses/OpenComputers"] = jar.read("LICENSE")
files = stock.copy()
files["/bin/fastfetch.lua"]=(ROOT/"guest/fastfetch.lua").read_bytes()
files["/bin/clear.lua"]=(ROOT/"guest/clear.lua").read_bytes()

def patch(path, old, new):
    source = files[path].decode()
    if source.count(old) != 1:
        raise ValueError("Unexpected upstream source in " + path)
    files[path] = source.replace(old, new).encode()

patch("/bin/sh.lua", "  while true do", '''  local checkStitch = true
  while true do
    if checkStitch and io.stdin.tty and io.stdout.tty then
      checkStitch = false
      if require("filesystem").exists("/bin/stitch.lua") then
        local preference = io.open("/etc/stitch-shell", "r")
        local enabled = true
        if preference then enabled = preference:read("*l") ~= "off"; preference:close() end
        if enabled then
          os.setenv("SHELL", "/bin/stitch.lua")
          return assert(loadfile("/bin/stitch.lua"))()
        end
      end
    end''')
patch("/bin/sh.lua", "        if not result and reason then",
      '        checkStitch = command:match("^install%s") ~= nil\n        if not result and reason then')
patch("/lib/core/boot.lua", '_G._OSVERSION = "OpenOS 1.8.9"',
      '_G._OSVERSION = "OpenOS LTS 1.9.0"\nif collectgarbage then pcall(collectgarbage,"generational") end')
patch("/lib/core/lua_shell.lua", r"\27[32mlua> ", r"\27[33mlua> ")
patch("/lib/package.lua", 'for subPath in string.gmatch', 'for template in string.gmatch')
patch("/lib/package.lua", '    subPath = string.gsub(subPath', '    local subPath = string.gsub(template')
patch("/bin/man.lua", 'for path in string.gmatch', 'for directory in string.gmatch')
patch("/bin/man.lua", '  path = shell.resolve(fs.concat(path', '  local path = shell.resolve(fs.concat(directory')
patch("/lib/uuid.lua", 'local bit32 = require("bit32")', '''local native = load("return function(byte,mask,flag) return (byte & mask) | flag end")
local mark
if native then mark=native() else
  local bits=require("bit32")
  mark=function(b,m,f) return bits.bor(bits.band(b,m),f) end
end''')
for mask, flag in [("0x0F","0x40"),("0x3F","0x80")]:
    patch("/lib/uuid.lua", f"bit32.bor(bit32.band(byte, {mask}), {flag})",f"mark(byte, {mask}, {flag})")
patch("/lib/bit32.lua", "return ~x", "return trim(~x)")
patch("/lib/bit32.lua", "return x // (2 ^ disp)", """x=trim(x)
  if disp<0 then return bit32.lshift(x,-disp) end
  if x>=0x80000000 then x=x-0x100000000 end
  return trim(x >> math.min(disp,32) | (x<0 and (0xffffffff << (32-math.min(disp,32))) or 0))""")
patch("/lib/bit32.lua", "return trim(x << disp)", "return trim(trim(x) << disp)")
patch("/lib/bit32.lua", "return trim(x >> disp)", "return trim(trim(x) >> disp)")
patch("/lib/bit32.lua", "return result\nend", "return result & 0xffffffff\nend")
patch("/lib/bit32.lua", "return (n & ~(m << f)) | ((v & m) << f)", "return trim((n & ~(m << f)) | ((v & m) << f))")
for name in ("lrotate","rrotate"):
    patch("/lib/bit32.lua", f"function bit32.{name}(x, disp)\n  if",f"function bit32.{name}(x, disp)\n  x=trim(x)\n  if")
# The 5.2 OC environment already provides its own bit32.
files["/boot/98_lts.lua"] = b'if not bit32 then _G.bit32=require("bit32") end\n'
patch("/lib/core/full_text.lua", """    for i=1,#subs do
      table.insert(result, index+i-1, subs[i])
    end""", """    if table.move then
      table.move(result,index,#result,index+#subs)
      table.move(subs,1,#subs,index,result)
    else
      for i=1,#subs do table.insert(result,index+i-1,subs[i]) end
    end""")
patch("/lib/process.lua", "      io.stderr:write(result[2])", """      -- Failed coroutines can retain pending close handlers on Lua 5.4+.
      if coroutine.close then coroutine.close(co) end
      io.stderr:write(result[2])""")
patch("/boot/00_base.lua", "function loadfile(filename, ...)", '''-- Compile the scoped variant only on interpreters that accept close variables.
local scoped=load([=[return function(handle)
  local guard <close> = setmetatable({}, {__close=function() handle:close() end})
  local chunks={}
  while true do
    local data,why=handle:read(1024)
    if not data then
      if why then return nil,why end
      return table.concat(chunks)
    end
    chunks[#chunks+1]=data
  end
end]=])
local readScoped=scoped and scoped()
function loadfile(filename, ...)''')
patch("/boot/00_base.lua", "  local buffer = {}", '''  if readScoped then
    local data,why=readScoped(handle)
    if not data then return nil,why end
    return load(data,"="..filename,...)
  end
  local buffer = {}''')
files["/lib/counter64.lua"] = b'''-- Exact signed counters and binary transport, when the interpreter supplies them.
local M={}
function M.parse(value)
  if not math.tointeger then return nil,"64-bit Lua integers unavailable" end
  if type(value)=="string" then
    if not value:match("^[+-]?%d+$") then return nil,"expected a decimal counter" end
    value=tonumber(value)
    if math.type(value)~="integer" then return nil,"counter out of range" end
  elseif math.type(value)=="float" and math.abs(value)>=2^53 then
    return nil,"inexact peripheral number"
  end
  return math.tointeger(value)
end
function M.pack(value) return string.pack(">i8",assert(M.parse(value))) end
function M.unpack(bytes) return string.unpack(">i8",bytes) end
return M
'''
# Use explicit globals on 5.5. Keep the installed module parseable on earlier OC Lua.
source=files["/lib/counter64.lua"].decode()
files["/lib/counter64.lua"]=('local body=[=['+source+']=]\nlocal chunk=load("global math, type, tonumber, string, assert\\n"..body) or assert(load(body))\nreturn chunk()\n').encode()
patch("/bin/df.lua","    available = total - used",'''    if math.tointeger then
      local counter=require("counter64")
      total=counter.parse(total) or total
      used=counter.parse(used) or used
    end
    available = total - used''')
files["/usr/share/doc/openos-lts.txt"]=b"OpenOS LTS 1.9.0 is an independent OpenAssembly distribution derived from OpenOS 1.8.9. Upstream license: /usr/share/licenses/OpenComputers.\n"

files["/boot/97_pixel_terminal.lua"]=b'''if type(rawget(_G,"ioc_lua_release"))=="string" and type(rawget(_G,"console"))=="function" then
  console(18,1)
end
'''
files["/usr/share/doc/iocgraphics.txt"]=b"""OpenOS LTS uses a native 1280x720 framebuffer on an oASM Tier 4 GPU.
Ordinary OpenOS and Stitch applications still address an 80x25 character terminal.
In the interactive Lua interpreter:
g=require("iocgraphics")
print(g.available(),g.resolution())
assert(g.begin()); assert(g.pixel(640,360,0xff00ff)); assert(g.present())
g.terminal()
Pixel coordinates start at zero; colors are 0xRRGGBB, stored as RGB565.
begin clears the graphics page. terminal redraws the underlying OpenOS screen.
The command prompt is hidden while the graphics page owns the display.
"""
files["/bin/install.lua"] = b"""local drive, program = ...
if select("#", ...) == 2 and drive:match("^[A-Za-z]:?$") and program:match("^[%w_-]+$") then
  if drive:sub(1,1):upper() ~= "D" then
    io.stderr:write("Unknown application drive. D: is the oASM optical drive.\\n")
    return 1
  end
  local install, why = loadfile("/bin/disc-install.lua")
  if not install then io.stderr:write(tostring(why), "\\n"); return 1 end
  local ok, err = pcall(install, program)
  if not ok then io.stderr:write(tostring(err), "\\n"); return 1 end
  return 0
end
if drive == "--help" then print("oASM applications: install D: PROGRAM (D: = optical drive)") end
""" + stock["/bin/install.lua"]
files["/bin/disc-install.lua"]=(ROOT/"guest/disc-install.lua").read_bytes()
files["/boot/96_internet.lua"]=(ROOT/"guest/internet-streams.lua").read_bytes()
files["/lib/iocgraphics.lua"]=(ROOT/"guest/iocgraphics.lua").read_bytes()

files["/lib/du_summary.lua"]=(ROOT/"guest/du-summary.lua").read_bytes()
patch("/bin/du.lua","local total = visitor(arg)",
      'local total = bSummary and require("du_summary")(arg, visitor) or visitor(arg)')
files["/lib/tasks.lua"]=(ROOT/"guest/tasks.lua").read_bytes()
for name in ("bg","fg"):
    files["/bin/"+name+".lua"]=(
        'local args={...}; if #args==0 then error("Expected a command") end\n'
        'local lane; if args[1]=="-j" then table.remove(args,1); lane=assert(tonumber(table.remove(args,1)),"Expected CPU index") end; local shell=require("shell"); local cmd=assert(table.remove(args,1),"Expected command")\n'
        'local id=require("tasks").start(function() local ok=shell.execute(cmd,nil,table.unpack(args)); return ok and 0 or 1 end,'
        +("true" if name=="fg" else "false")+',lane); print("Task "..id)\n').encode()

table=bytearray(struct.pack("<4sI",b"LTS1",len(files))+bytes(16*len(files)))
for i,(path,data) in enumerate(sorted(files.items())):
    name=path.encode()
    rec=struct.pack("<H",len(name))+name+struct.pack("<I",len(data))+data
    at=len(table)
    table+=struct.pack("<I",len(rec))+rec+bytes((-len(rec))%4)
    original=stock.get(path)
    if path=="/bin/fastfetch.lua":
        original=(ROOT/"guest/upgrade-baselines/stitch-fastfetch.lua").read_bytes()
    if path=="/bin/disc-install.lua":
        original=(ROOT/"guest/upgrade-baselines/disc-install-v1.lua").read_bytes()
    if original==data:
        original_at=at+10+len(name)
    else:
        original_at=len(table)
        table+=original or b""
    struct.pack_into("<IIII",table,8+16*i,at,original_at,len(original) if original is not None else 0xffffffff,0)
shell=OUT/"lts-installer.wasm"
subprocess.run([SDK/"bin/clang.exe","-O2","-nostdlib","-Wl,--no-entry,--export=industrial_main",
                ROOT/"guest/lts_cd.c","-o",shell],check=True)
assets=ROOT.parent/"src/industrialOc/resources/assets/industrialoc/wasm"
iso=pycdlib.PyCdlib()
iso.new(vol_ident="OPENOS_LTS_190")
streams=[]
for name,data in [("BOOT",shell.read_bytes()),("CATALOG",bytes(table))]:
    streams.append(io.BytesIO(data))
    iso.add_fp(streams[-1],len(data),iso_path="/"+name+".BIN;1")
iso.write(str(assets/"openos-lts.iso"))
iso.close()
