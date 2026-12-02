-- Pixel coordinates are zero-based; OpenOS GPU character coordinates stay one-based.
local bus=rawget(_G,"console")
local function call(op,a,b)
  if type(bus)~="function" then return 0 end
  return bus(64+op,a or 0,b or 0)
end
local M={}
function M.available() return call(0)>0 end
function M.resolution() local v=call(16);return math.floor(v/65536),v%65536 end
function M.begin() return call(1,0,0)==1 end
function M.pixel(x,y,rgb)
  local w,h=M.resolution()
  if x%1~=0 or y%1~=0 or x<0 or y<0 or x>=w or y>=h then return false end
  local r,g,b=math.floor(rgb/65536)%256,math.floor(rgb/256)%256,rgb%256
  return call(8,y*w+x,math.floor(r/8)*2048+math.floor(g/4)*32+math.floor(b/8))==1
end
function M.present() return call(5)==1 end
function M.terminal() return bus and bus(18,1)==1 or false end
return M
