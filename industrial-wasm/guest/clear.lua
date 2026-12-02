local tty=require("tty")
local gpu=tty.gpu()
if gpu then
  local w,h,dx,dy=tty.getViewport()
  gpu.fill(dx+1,dy+1,w,h," ")
  tty.setCursor(1,1)
end
