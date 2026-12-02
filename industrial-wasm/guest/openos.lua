local ok,err=xpcall(assert(load(files["/init.lua"],"=/init.lua")),debug.traceback)
if not ok then error(err,0) end


