-- Icon house textures, 12x12 texels (2 px each in the icon). Run: aseprite -b --script-param root="$PWD" --script dev/icon/house.lua
local OUT = app.params.root .. "/dev/icon/sprites/"
local C = {
  v = "3A4358",
  e = "F9DDA0", d = "EDBC70", c = "DDA659", b = "B67D40", a = "8A5629",
  P = "7A4E2C", Q = "96643A", R = "583620",
  s = "B9C3D3", t = "95A1B7", u = "6B778F",
  F = "5A3820", G = "FFF3D6", ["1"] = "F4FCFF", ["2"] = "BFEBFF", ["3"] = "86D3F6", ["4"] = "5BB0E6",
  D = "3FA79C", E = "74D0BE", H = "2C7C7C", K = "FFD75E",
  l = "F07F5A", m = "DE6146", n = "BF4838", o = "E87150", x = "97332F",
  g = "5FB65A", h = "3C8749", r = "FF7A6B", f = "FFE27A",
  Y = "FFF6C4", Z = "FFE07A", W = "FFC04A", V = "F29A35",
}
local LIT = { ["1"] = "Y", ["2"] = "Z", ["3"] = "Z", ["4"] = "W" }

local function col(k)
  local h = C[k]
  return app.pixelColor.rgba(tonumber(h:sub(1, 2), 16), tonumber(h:sub(3, 4), 16), tonumber(h:sub(5, 6), 16), 255)
end

local function save(name, g)
  local s = Sprite(#g[1], #g, ColorMode.RGB)
  local im = s.cels[1].image
  for y = 1, #g do
    for x = 1, #g[1] do im:drawPixel(x - 1, y - 1, col(g[y][x])) end
  end
  s:saveAs(OUT .. name .. ".aseprite")
  s:saveCopyAs(OUT .. name .. ".png")
  s:close()
end

local function grid(rows)
  local g = {}
  for y = 1, #rows do
    g[y] = {}
    for x = 1, #rows[y] do g[y][x] = rows[y]:sub(x, x) end
  end
  return g
end

local function stamp(g, x0, y0, rows)
  for y, r in ipairs(rows) do
    for x = 1, #r do
      local k = r:sub(x, x)
      if k ~= "." then g[y0 + y][x0 + x] = k end
    end
  end
  return g
end

local PLANKS = {
  "dddddddddddd", "cccccbcccccc", "bbbbbbbbbbbb",
  "dddddddddddd", "cbcccccccccc", "bbbbbbbbbbbb",
  "dddddddddddd", "ccccccccbccc", "bbbbbbbbbbbb",
  "dddddddddddd", "cccbcccccccc", "bbbbbbbbbbbb",
}
local BRICK = {
  "llllxlllllxl", "mmmmxmmmmmxm", "nnnnxnnnnnxn",
  "xxxxxxxxxxxx",
  "lxlllllxllll", "mxmmmmmxmmmm", "nxnnnnnxnnnn",
  "xxxxxxxxxxxx",
  "llllxlllllxl", "mmmmxmmmmmxm", "nnnnxnnnnnxn",
  "xxxxxxxxxxxx",
}
-- roof: every step is one course of tiles, 4 texels wide; rows count from the course's front edge
local ROOF_TOP = {
  "llllllllllll", "mmmnooonmmmn", "mmmnooonmmmn", "mmmnooonmmmn", "nnnxnnnxnnnx", "nnnxnnnxnnnx",
  "nnnxnnnxnnnx", "nnnxnnnxnnnx", "nnnxnnnxnnnx", "nnnxnnnxnnnx", "nnnxnnnxnnnx", "nnnxnnnxnnnx",
}
local ROOF_FRONT = {
  "ooolooolmmml", "mmmxoooxmmmx", "mmmxmmmxmmmx", "xnxxxnxxxnxx",
  "ooolooolmmml", "mmmxoooxmmmx", "mmmxmmmxmmmx", "xnxxxnxxxnxx",
  "ooolooolmmml", "mmmxoooxmmmx", "mmmxmmmxmmmx", "xnxxxnxxxnxx",
}
-- the gable end, 28 wide: boards inside a red edge that follows the steps, with a little attic window
local FRONT = { { 14, 0, 4 }, { 9, 4, 8 }, { 4, 8, 12 } }
local BACK = { { 14, 0, 4 }, { 10, 4, 8 }, { 6, 8, 12 } }
local function gable()
  local g = {}
  for y = 1, 12 do
    g[y] = {}
    local up = 12 - y
    for x = 1, 28 do
      local d = math.abs(x - 14.5) + 0.5
      local k = PLANKS[y]:sub((x - 1) % 12 + 1, (x - 1) % 12 + 1)
      local STEPS = x <= 14 and FRONT or BACK
      for i, st in ipairs(STEPS) do
        if up >= st[2] and up < st[3] then
          local inner = STEPS[i + 1] and STEPS[i + 1][1] or 0
          if d > st[1] - 2 or (up >= st[3] - 2 and d > inner - 2) then k = (up == st[3] - 1) and "m" or "n" end
        end
      end
      if up == 0 then k = d > 12 and "x" or "a" end
      g[y][x] = k
    end
  end
  local win = { "FFFFFF", "F1223F", "F2334F", "FFFFFF" }
  for y = 1, 4 do
    for x = 1, 6 do g[5 + y][11 + x] = win[y]:sub(x, x) end
  end
  return g
end
local CHIMNEY = {
  "ssssssssssss", "tttutttttutt", "tttutttttutt", "uuuuuuuuuuuu",
  "ssssssssssss", "tuttttuttttt", "tuttttuttttt", "uuuuuuuuuuuu",
  "ssssssssssss", "tttutttttutt", "tttutttttutt", "uuuuuuuuuuuu",
}
local CHIMNEY_TOP = {}
for y = 1, 12 do CHIMNEY_TOP[y] = (y >= 10 and y <= 12) and "ssssssvvvsss" or "ssssssssssss" end
-- walls are 15 texels high: four boards on a stone footing
local WALL = {}
for y = 1, 12 do WALL[y] = PLANKS[y] end
WALL[13], WALL[14], WALL[15] = "ssssssssssss", "tttutttttutt", "uuuuuuuuuuuu"
local POST = {}
for y = 1, 15 do POST[y] = "QP" end
local WINDOW = { "FFFFFF", "F1223F", "F1233F", "F2334F", "F2344F", "FFFFFF", "ggrggf", "hghhgh", "RRRRRR" }
local WINDOW_R = { "FFFFFF", "F1223F", "F1233F", "F2334F", "F2344F", "FFFFFF", "fggrgg", "hghhgh", "RRRRRR" }
local DOOR = { "FFFFFFF", "FEDDDDF", "FD12DDF", "FD23DDF", "FEDDDDF", "FEDDDDF", "FEDDKDF", "FEDDDDF", "FEDDDDF", "FEDDDDF", "FHHHHHF" }

local function wall(post, piece, px, py)
  local g = grid(WALL)
  if post == "left" then stamp(g, 0, 0, POST) end
  if post == "right" then stamp(g, 10, 0, POST) end
  if piece then stamp(g, px, py, piece) end
  return g
end

local function lit(g)
  for y = 1, #g do
    for x = 1, #g[1] do g[y][x] = LIT[g[y][x]] or g[y][x] end
  end
  return g
end

-- looking down into the unfinished house: the outer walls' tops round a dark floor
for name, side in pairs({ top_00 = { 0, 0 }, top_10 = { 1, 0 }, top_01 = { 0, 1 }, top_11 = { 1, 1 } }) do
  local g = {}
  for z = 1, 12 do
    g[z] = {}
    for x = 1, 12 do
      local dx, dz = side[1] == 0 and x or 13 - x, side[2] == 0 and z or 13 - z
      local d = math.min(dx, dz)
      g[z][x] = d <= 2 and "e" or d == 3 and "b" or (z % 3 == 0 and "R" or "F")
    end
  end
  save(name, g)
end
save("planks", grid(PLANKS))
save("brick", grid(BRICK))
save("roof_top", grid(ROOF_TOP))
save("roof_front", grid(ROOF_FRONT))
save("gable", gable())
save("gable_lit", lit(gable()))
save("chimney", grid(CHIMNEY))
save("chimney_top", grid(CHIMNEY_TOP))
local walls = {
  wall_window_l = function() return wall("left", WINDOW, 4, 3) end,
  wall_door = function() return wall("right", DOOR, 1, 4) end,
  wall_side = function() return wall("left") end,
  wall_window_r = function() return wall("right", WINDOW_R, 2, 3) end,
}
for name, make in pairs(walls) do
  save(name, make())
  save(name .. "_lit", lit(make()))
end
