local language,target=...
assert(language and target,"usage: stitch-edit LANGUAGE NEWFILE")
local fs,shell=require("filesystem"),require("shell")
target=shell.resolve(target)
assert(not fs.exists(target),"choose a new file")
local rows={}
print("Enter source. Type .save on its own line to write it. Ctrl+D discards the buffer.")
require("stitch.session").session(require("stitch.adapter"),{
  language=language,prompt=language.."> ",multiline=true,
  submit=function(line) rows[#rows+1]=line;return true end,
  finish=function(line)
    if line~=".save" then return false end
    assert(not fs.exists(target),"file already exists")
    local f=assert(io.open(target,"w"));assert(f:write(table.concat(rows,"\n"),"\n"));assert(f:close());return true
  end
})
