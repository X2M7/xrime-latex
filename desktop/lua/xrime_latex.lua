-- Only rename the marker for the editor or the optional systemd path unit. Never execute a shell or pass input to it.
local function wake()
  local dir = rime_api.get_user_data_dir() .. "/"
  return os.rename(dir .. ".xrime-latex-ready", dir .. ".xrime-latex-open")
end

return function(key, env)
  if key:release() or key:shift() or key:super() then return 2 end
  local ctx = env.engine.context
  local shortcut = key:ctrl() and key:alt() and key.keycode == 108 and ctx.input == ""
  local command = not key:ctrl() and not key:alt() and key.keycode == 32
      and ctx.input == "/latex" and not ctx:get_option("ascii_mode")
  if shortcut or command then
    local ok, sent = pcall(wake)
    if ok and sent then
      if command then ctx:clear() end
      return 1
    end
  end
  return 2
end
