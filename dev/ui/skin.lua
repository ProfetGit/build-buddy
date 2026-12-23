-- Build Buddy's panels, buttons, tabs, boxes and bars, drawn in Aseprite. One pixel of art is one GUI unit, the same as the pixel
-- icons and the game's own font, so every line lands on whole screen pixels at every GUI scale. Light from above, corners stepped by a
-- pixel, one ink outline round everything that stands on the world.
--
--   ~/.local/share/Steam/steamapps/common/Aseprite/aseprite -b --script-param root="$PWD" --script dev/ui/skin.lua
--
-- writes dev/ui/skin.aseprite (the master, one slice per piece), src/main/resources/assets/buildbuddy/ui/atlas.png + atlas.json,
-- the hatch tile of the bars (hatch.png) and dev/ui/out/skin_preview.png.

local ROOT = app.params.root or "."
local INK = { 8, 18, 32 }
local PANEL, PANEL_HI, PANEL_LO = { 14, 42, 71 }, { 34, 74, 112 }, { 10, 32, 55 }
local DEEP, DEEP_LO = { 9, 24, 43 }, { 5, 14, 27 }
local EDGE, EDGE_DIM = { 78, 152, 196 }, { 44, 88, 126 }
local LINE, CYAN = { 232, 246, 255 }, { 127, 227, 255 }

local P, ORDER = {}, {}

-- a piece: w x h pixels and the border kept as it is when it is stretched (its slice); draw(c) paints it
local function piece(name, w, h, slice, draw)
  local c = { w = w, h = h, slice = slice, px = {} }
  function c.p(x, y, col, a) if x >= 0 and y >= 0 and x < w and y < h then c.px[y * w + x] = col and { col[1], col[2], col[3], a or 255 } or nil end end
  function c.rect(x, y, rw, rh, col, a) for j = y, y + rh - 1 do for i = x, x + rw - 1 do c.p(i, j, col, a) end end end
  function c.ring(k, col, a)
    c.rect(k, k, w - 2 * k, 1, col, a); c.rect(k, h - 1 - k, w - 2 * k, 1, col, a)
    c.rect(k, k, 1, h - 2 * k, col, a); c.rect(w - 1 - k, k, 1, h - 2 * k, col, a)
  end
  -- takes the four corner pixels off: the stepped corner
  function c.cut() for _, q in ipairs({ { 0, 0 }, { w - 1, 0 }, { 0, h - 1 }, { w - 1, h - 1 } }) do c.p(q[1], q[2], nil) end end
  draw(c)
  P[name] = c
  ORDER[#ORDER + 1] = name
end

-- the sheet of paper everything stands on: ink outline, a blue line, white crop marks at the corners (the blueprint), a lit top edge
piece("panel", 24, 24, 7, function(c)
  c.rect(0, 0, 24, 24, PANEL)
  c.ring(0, INK)
  c.ring(1, EDGE)
  c.rect(2, 2, 20, 1, PANEL_HI)
  c.rect(2, 21, 20, 1, PANEL_LO)
  for _, q in ipairs({ { 1, 1, 1, 1 }, { 22, 1, -1, 1 }, { 1, 22, 1, -1 }, { 22, 22, -1, -1 } }) do
    for k = 0, 4 do c.p(q[1] + q[3] * k, q[2], LINE); c.p(q[1], q[2] + q[4] * k, LINE) end
  end
  c.cut()
end)

-- a hole in the panel: text fields, cards, pictures
local function inset(ring, lit)
  return function(c)
    c.rect(0, 0, 16, 16, lit and { 15, 38, 66 } or DEEP)
    c.rect(1, 1, 14, 1, lit and { 11, 29, 52 } or DEEP_LO)
    c.ring(0, ring)
  end
end
piece("inset", 16, 16, 3, inset(EDGE_DIM))
piece("inset_on", 16, 16, 3, inset(CYAN, true))

-- buttons: outline, lit top edge, face, a two pixel foot. Pressed, the foot is gone and the light is under the top edge
local function button(outline, top, side, face, foot)
  return function(c)
    c.rect(0, 0, 16, 16, face)
    c.ring(1, side)
    c.rect(1, 1, 14, 1, top)
    c.rect(1, 13, 14, 2, foot)
    c.ring(0, outline)
    c.cut()
  end
end
piece("button_0", 16, 16, 4, button(INK, { 84, 144, 190 }, { 38, 86, 130 }, { 28, 70, 111 }, { 17, 46, 78 }))
piece("button_1", 16, 16, 4, button(LINE, { 128, 180, 250 }, { 60, 122, 222 }, { 44, 102, 201 }, { 28, 70, 150 }))
piece("button_2", 16, 16, 4, function(c)
  c.rect(0, 0, 16, 16, CYAN)
  c.rect(1, 1, 14, 2, { 86, 180, 218 })
  c.ring(0, INK)
  c.cut()
end)
-- the one thing a screen is for (Save, Try it)
piece("button_main", 16, 16, 4, button(INK, { 116, 178, 250 }, { 46, 104, 196 }, { 35, 88, 176 }, { 21, 58, 124 }))
-- not now
piece("button_off", 16, 16, 4, function(c)
  c.rect(0, 0, 16, 16, { 15, 40, 67 })
  c.ring(1, { 24, 55, 86 })
  c.ring(0, INK, 150)
  c.cut()
end)

piece("tab_on", 16, 13, 3, function(c)
  c.rect(0, 0, 16, 13, { 44, 102, 201 })
  c.rect(1, 1, 14, 1, { 128, 180, 250 })
  c.rect(1, 11, 14, 1, { 28, 70, 150 })
  c.ring(0, LINE)
  c.cut()
end)
piece("tab_off", 16, 13, 3, function(c)
  c.rect(0, 0, 16, 13, { 11, 31, 54 })
  c.ring(0, EDGE_DIM)
  c.cut()
end)

-- the hint beside the crosshair
piece("tooltip", 16, 16, 3, function(c)
  c.rect(0, 0, 16, 16, { 11, 31, 54 }, 236)
  c.ring(1, { 52, 104, 144 })
  c.ring(0, INK, 236)
  c.cut()
end)

-- the hint whose key is being used right now (the lessons)
piece("chip_on", 16, 16, 3, function(c)
  c.rect(0, 0, 16, 16, { 24, 62, 124 })
  c.ring(1, CYAN)
  c.ring(0, INK)
  c.cut()
end)

piece("bar_track", 12, 8, 2, function(c)
  c.rect(0, 0, 12, 8, DEEP_LO)
  c.ring(0, { 88, 150, 192 })
  c.cut()
end)

local CHECK = {
  "..........", "..........", ".......WW.", "......WWW.", ".W...WWW..", ".WW.WWW...", ".WWWWW....", "..WWW.....", "...W......", "..........",
}
local function checkbox(on)
  return function(c)
    c.rect(0, 0, 10, 10, on and { 35, 88, 176 } or DEEP)
    if on then c.rect(1, 1, 8, 1, { 92, 154, 236 }) else c.rect(1, 1, 8, 1, DEEP_LO) end
    c.ring(0, on and CYAN or EDGE)
    c.cut()
    if on then
      for y, r in ipairs(CHECK) do for x = 1, 10 do if r:sub(x, x) == "W" then c.p(x - 1, y - 1, LINE) end end end
    end
  end
end
piece("checkbox_off", 10, 10, 0, checkbox(false))
piece("checkbox_on", 10, 10, 0, checkbox(true))
piece("checkbox_hover", 12, 12, 0, function(c)
  c.ring(0, LINE)
  c.cut()
end)

piece("knob", 7, 12, 3, function(c)
  c.rect(0, 0, 7, 12, { 250, 252, 255 })
  c.rect(1, 9, 5, 2, { 160, 180, 202 })
  c.rect(3, 3, 1, 5, { 120, 160, 196 })
  c.ring(0, INK)
  c.cut()
end)

piece("scroll_track", 4, 8, 1, function(c)
  c.rect(0, 0, 4, 8, DEEP_LO)
  c.cut()
end)
piece("scroll_thumb", 4, 8, 1, function(c)
  c.rect(0, 0, 4, 8, EDGE)
  c.rect(0, 0, 1, 8, CYAN)
  c.rect(1, 0, 2, 1, CYAN)
  c.rect(3, 1, 1, 6, { 48, 108, 150 })
  c.cut()
end)

-- ---- the atlas
local W, x, y, rowh = 128, 1, 1, 0
local place = {}
for _, n in ipairs(ORDER) do
  local c = P[n]
  if x + c.w + 1 > W then x, y, rowh = 1, y + rowh + 1, 0 end
  place[n] = { x, y }
  x = x + c.w + 1
  rowh = math.max(rowh, c.h)
end
local H = 64
while H < y + rowh + 1 do H = H * 2 end

local function rgba(q) return app.pixelColor.rgba(q[1], q[2], q[3], q[4] or 255) end
local function paint(img, c, ox, oy, k)
  for j = 0, c.h - 1 do for i = 0, c.w - 1 do
    local q = c.px[j * c.w + i]
    if q then for b = 0, k - 1 do for a = 0, k - 1 do img:drawPixel(ox + i * k + a, oy + j * k + b, rgba(q)) end end end
  end end
end

local spr = Sprite(W, H, ColorMode.RGB)
spr.layers[1].name = "skin"
local img = Image(W, H, ColorMode.RGB)
local json = {}
for _, n in ipairs(ORDER) do
  local c, at = P[n], place[n]
  paint(img, c, at[1], at[2], 1)
  local s = spr:newSlice(Rectangle(at[1], at[2], c.w, c.h))
  s.name = n
  if c.slice > 0 then s.center = Rectangle(c.slice, c.slice, c.w - 2 * c.slice, c.h - 2 * c.slice) end
  json[#json + 1] = ('  "%s": {"x": %d, "y": %d, "w": %d, "h": %d, "lw": %d, "lh": %d, "slice": %d}'):format(n, at[1], at[2], c.w, c.h, c.w, c.h, c.slice)
end
spr:newCel(spr.layers[1], 1, img, Point(0, 0))
spr:saveAs(ROOT .. "/dev/ui/skin.aseprite")
local ship = ROOT .. "/src/main/resources/assets/buildbuddy/"
spr:saveCopyAs(ship .. "ui/atlas.png")
local f = io.open(ship .. "ui/atlas.json", "w")
f:write('{\n "r": 1,\n "size": [' .. W .. ", " .. H .. '],\n "sprites": {\n' .. table.concat(json, ",\n") .. "\n }\n}\n")
f:close()

-- the fill of the bars: diagonal stripes 4 pixels wide that repeat every 8, so the tile joins up on every side
local hatch = Image(8, 8, ColorMode.RGB)
for j = 0, 7 do for i = 0, 7 do hatch:drawPixel(i, j, rgba((i + j) % 8 < 4 and { 58, 150, 232 } or { 92, 186, 246 })) end end
hatch:saveAs(ship .. "ui/hatch.png")

-- ---- a preview on grass green and on the panel, enlarged
local k = 5
local pv = Image(W * k, H * k, ColorMode.RGB)
pv:clear(rgba({ 74, 110, 52 }))
for _, n in ipairs(ORDER) do paint(pv, P[n], place[n][1] * k, place[n][2] * k, k) end
pv:saveAs(ROOT .. "/dev/ui/out/skin_preview.png")
print(#ORDER .. " pieces, " .. W .. " x " .. H)
