local process = dofile("lua/xrime_latex.lua")
local ctx = {input = "/latex", get_option = function(self) return self.ascii end,
             clear = function(self) self.input = "" end}
local function no() return false end
local function yes() return true end
local key = {keycode=32, release=no, ctrl=no, alt=no, super=no, shift=no}
local function press() return process(key, {engine={context=ctx}}) end
rime_api = {get_user_data_dir=function() return "Rime" end}
os.rename = no
assert(press()==2 and ctx.input=="/latex")
os.rename = function(a,b)
  assert(a=="Rime/.xrime-latex-ready" and b=="Rime/.xrime-latex-open")
  return true
end
ctx.ascii=true
assert(press()==2)
ctx.ascii=false
key.release=yes
assert(press()==2)
key.release=no
assert(press()==1 and ctx.input=="")
key.ctrl=yes
key.alt=yes
key.keycode=108
assert(press()==1)
ctx.input="abc"
assert(press()==2 and ctx.input=="abc")
print("Lua tests passed")
