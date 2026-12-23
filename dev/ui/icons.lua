-- Build Buddy's pixel icons, drawn pixel by pixel in Aseprite (one row of text = one row of pixels).
-- One look: a white body, one pixel of ink round it, blue where it matters, a flat shade plane along the bottom; light from above.
-- Icons of symmetrical things are exactly symmetrical (checked below: the script stops when one is not).
--
--   ~/.local/share/Steam/steamapps/common/Aseprite/aseprite -b --script-param root="$PWD" --script dev/ui/icons.lua
--
-- writes dev/ui/icons.aseprite (the master, one slice per icon), src/main/resources/assets/buildbuddy/ui/pixel.png + pixel.json
-- (drawn crisp in the game) and dev/ui/out/icons_preview.png (every icon at 1x and 6x, on the wheel's dark and on its lit blue).

local ROOT = app.params.root or "."
local PAL = {
  K = { 28, 34, 46 },    -- ink: the outline
  W = { 250, 252, 255 }, -- white body
  S = { 200, 208, 218 }, -- shade
  E = { 160, 170, 184 }, -- darker shade
  B = { 30, 122, 222 },  -- blue: the accent
  L = { 110, 176, 245 }, -- light blue
  D = { 20, 92, 178 },   -- dark blue: the shade of a blue thing
  G = { 66, 190, 108 },  -- green
  g = { 150, 232, 170 }, -- the one glint of the check
  R = { 226, 78, 78 },   -- red
  C = { 127, 227, 255 }, -- cyan: marks drawn straight on the dark chips
  M = { 139, 182, 216 }, -- dim blue: marks in a text box
}

local I, ORDER, SYM = {}, {}, {}
local function icon(name, rows, sym)
  I[name] = rows
  ORDER[#ORDER + 1] = name
  SYM[name] = sym
end

icon("folder", {
  "................",
  ".KKKKKK.........",
  "KWWWWWWK........",
  "KWWWWWWWKKKKKK..",
  "KWWWWWWWWWWWWWK.",
  "KSSSSSSSSSSSSSK.",
  "KKKKKKKKKKKKKKK.",
  "KLLLLLLLLLLLLLLK",
  "KBBBBBBBBBBBBBBK",
  "KBBBBBBBBBBBBBBK",
  "KBBBBBBBBBBBBBBK",
  "KBBBBBBBBBBBBBBK",
  "KBBBBBBBBBBBBBBK",
  "KDDDDDDDDDDDDDDK",
  ".KKKKKKKKKKKKKK.",
  "................",
})

icon("move", {
  ".......KK.......",
  "......KWWK......",
  ".....KWWWWK.....",
  "....KWWWWWWK....",
  "...KKKKWWKKKK...",
  "..KWK.KWWK.KWK..",
  ".KWWKKKWWKKKWWK.",
  "KWWWWWWBBWWWWWWK",
  "KWWWWWWBBWWWWWWK",
  ".KWWKKKWWKKKWWK.",
  "..KWK.KWWK.KWK..",
  "...KKKKWWKKKK...",
  "....KWWWWWWK....",
  ".....KWWWWK.....",
  "......KWWK......",
  ".......KK.......",
}, "xy")

icon("layers", {
  ".......KK.......",
  ".....KKWWKK.....",
  "...KKWWWWWWKK...",
  ".KKWWWWWWWWWWKK.",
  "KWWWWWWWWWWWWWWK",
  ".KKWWWWWWWWWWKK.",
  "KLLKKWWWWWWKKLLK",
  "KLLLLKKWWKKLLLLK",
  ".KKLLLLKKLLLLKK.",
  "KBBKKLLLLLLKKBBK",
  "KBBBBKKLLKKBBBBK",
  ".KKBBBBKKBBBBKK.",
  "...KKBBBBBBKK...",
  ".....KKBBKK.....",
  ".......KK.......",
  "................",
}, "x")

icon("hammer", {
  "......KKK.......",
  ".....KLLLK......",
  "....KLBBBBK.....",
  "....KBBBBBBK....",
  "....KBBBBBBBK...",
  ".....KBBBBBBBK..",
  "......KBBBBBBBK.",
  ".....KWKBBBBBBBK",
  "....KWWWKBBBBBDK",
  "...KWWWSKKBBBBDK",
  "..KWWWSK..KBBDK.",
  ".KWWWSK....KKK..",
  "KWWWSK..........",
  "KWWSK...........",
  ".KSK............",
  "..K.............",
})

icon("list", {
  ".....KKKKKK.....",
  ".KKKKSSSSSSKKKK.",
  ".KWWKSEEEESKWWK.",
  ".KWWKKKKKKKKWWK.",
  ".KWWWWWWWWWWWWK.",
  ".KWBBWEEEEEEWWK.",
  ".KWBBWEEEEEEWWK.",
  ".KWWWWWWWWWWWWK.",
  ".KWBBWEEEEWWWWK.",
  ".KWBBWEEEEWWWWK.",
  ".KWWWWWWWWWWWWK.",
  ".KWBBWEEEEEEWWK.",
  ".KWBBWEEEEEEWWK.",
  ".KWWWWWWWWWWWWK.",
  ".KSSSSSSSSSSSSK.",
  "..KKKKKKKKKKKK..",
})

icon("save", {
  "................",
  ".KKKKKKKKKKKKK..",
  "KLLKWWWWWWWKLLK.",
  "KBBKWWWWKKWKBBBK",
  "KBBKWWWWKKWKBBBK",
  "KBBKSSSSSSSKBBBK",
  "KBBBKKKKKKKBBBBK",
  "KBBBBBBBBBBBBBBK",
  "KBBKKKKKKKKKKBBK",
  "KBKWWWWWWWWWWKBK",
  "KBKWEEEEEEEEWKBK",
  "KBKWWWWWWWWWWKBK",
  "KBKWEEEEEWWWWKBK",
  "KDKSSSSSSSSSSKDK",
  ".KKKKKKKKKKKKKK.",
  "................",
})

icon("gear", {
  "......KKKK......",
  "..KK.KWWWWK.KK..",
  ".KWWKKWWWWKKWWK.",
  ".KWWWWWWWWWWWWK.",
  "..KWWWWWWWWWWK..",
  ".KKWWWWWWWWWWKK.",
  "KWWWWWKKKKWWWWWK",
  "KWWWWWKBBKWWWWWK",
  "KWWWWWKBBKWWWWWK",
  "KWWWWWKKKKWWWWWK",
  ".KKWWWWWWWWWWKK.",
  "..KWWWWWWWWWWK..",
  ".KWWWWWWWWWWWWK.",
  ".KSSKKWWWWKKSSK.",
  "..KK.KSSSSK.KK..",
  "......KKKK......",
}, "x")

icon("eye", {
  "................",
  "................",
  "................",
  ".....KKKKKK.....",
  "...KKWWWWWWKK...",
  ".KKWWWBBBBWWWKK.",
  "KWWWWBLBBBBWWWWK",
  "KWWWWBBKKBBWWWWK",
  "KWWWWBBKKBBWWWWK",
  "KWWWWBBBBBBWWWWK",
  ".KKSWWBBBBWWSKK.",
  "...KKSSSSSSKK...",
  ".....KKKKKK.....",
  "................",
  "................",
  "................",
})

icon("eye_off", {
  "................",
  ".............KK.",
  "............KWWK",
  ".....KKKKKKKWWWK",
  "...KKSSSSSKWWWK.",
  ".KKSSSEEEKWWWKK.",
  "KSSSSEEEKWWWKSSK",
  "KSSSSEEKWWWKSSSK",
  "KSSSSEKWWWKSSSSK",
  "KSSSSKWWWKSSSSSK",
  ".KKSKWWWKSSSSKK.",
  "...KWWWKSSSKK...",
  "..KWWWKKKKK.....",
  ".KWWWK..........",
  ".KWWK...........",
  "..KK............",
})

icon("trash", {
  "......KKKK......",
  ".....KSSSSK.....",
  ".KKKKKKKKKKKKKK.",
  "KWWWWWWWWWWWWWWK",
  "KSSSSSSSSSSSSSSK",
  ".KKKKKKKKKKKKKK.",
  "..KWWWWWWWWWWK..",
  "..KWWEWWWWEWWK..",
  "..KWWEWWWWEWWK..",
  "..KWWEWWWWEWWK..",
  "..KWWEWWWWEWWK..",
  "..KWWEWWWWEWWK..",
  "..KWWWWWWWWWWK..",
  "..KSSSSSSSSSSK..",
  "...KKKKKKKKKK...",
  "................",
}, "x")

local UNDO = {
  "................",
  ".....KK.........",
  "....KWK.........",
  "...KWWKKKKKK....",
  "..KWWWWWWWWWK...",
  ".KWWWWWWWWWWWK..",
  "..KWWWWWWWWWWWK.",
  "...KWWKKKKWWWWK.",
  "....KWK...KWWWK.",
  ".....KK...KWWWK.",
  "..KKKKKKKKWWWWK.",
  ".KWWWWWWWWWWWWK.",
  ".KWWWWWWWWWWWK..",
  ".KSSSSSSSSSSK...",
  "..KKKKKKKKKK....",
  "................",
}
icon("undo", UNDO)
local REDO = {}
for i, r in ipairs(UNDO) do REDO[i] = r:reverse() end
icon("redo", REDO)

icon("wand", {
  "...........K....",
  "..........KBK...",
  "...K.....KKBKK..",
  "..KBK...KKLLLKK.",
  ".KBLBK.KBBLWLBBK",
  "..KBK...KKLLLKK.",
  "...K.....KKBKK..",
  "........KKKBK...",
  ".......KWWKK....",
  "......KWWSK.....",
  ".....KWWSK......",
  "....KWWSK..K....",
  "...KWWSK..KBK...",
  "..KBBSK....K....",
  ".KBBDK..........",
  "..KKK...........",
})

icon("cube", {
  ".......KK.......",
  ".....KKWWKK.....",
  "...KKWWWWWWKK...",
  ".KKWWWWWWWWWWKK.",
  "KSKKWWWWWWWWKKBK",
  "KSSSKKWWWWKKBBBK",
  "KSSSSSKKKKBBBBBK",
  "KSSSSSSKKBBBBBBK",
  "KSSSSSSKKBBBBBBK",
  "KSSSSSSKKBBBBBBK",
  "KSSSSSSKKBBBBBBK",
  "KSSSSSSKKBBBBBBK",
  ".KKSSSSKKBBBBKK.",
  "...KKSSKKBBKK...",
  ".....KKKKKK.....",
  ".......KK.......",
})

icon("sweep", {
  "................",
  "....KKKKKKKK....",
  "....KLLLLLLK....",
  "....KBBBBBBK....",
  "....KBBBBBBK....",
  "....KBBBBBBK....",
  "....KBBBBBBK....",
  "....KDDDDDDK....",
  ".KKKKKKKKKKKKKK.",
  "KWWWWWWKKWWWWWWK",
  "KWWWWWWKKWWWWWWK",
  "KWWWWWWKKWWWWWWK",
  "KWWWWWWKKWWWWWWK",
  "KWWWWWWKKWWWWWWK",
  "KSSSSSSKKSSSSSSK",
  ".KKKKKK..KKKKKK.",
}, "x")

icon("select", {
  ".KKKKK....KKKKK.",
  "KWWWWWK..KWWWWWK",
  "KWWWWWK..KWWWWWK",
  "KWWKKK....KKKWWK",
  "KWWK..KKKK..KWWK",
  "KWWK.KLLLLK.KWWK",
  ".KK.KBBBBBBK.KK.",
  "....KBBBBBBK....",
  "....KBBBBBBK....",
  ".KK.KBBBBBBK.KK.",
  "KWWK.KDDDDK.KWWK",
  "KWWK..KKKK..KWWK",
  "KWWKKK....KKKWWK",
  "KWWWWWK..KWWWWWK",
  "KSSSSSK..KSSSSSK",
  ".KKKKK....KKKKK.",
}, "x")

icon("check", {
  "................",
  "............KKK.",
  "...........KGGGK",
  "..........KGgGGK",
  ".........KGgGGGK",
  "........KGGGGGK.",
  ".KKK...KGGGGGK..",
  "KGGGK.KGGGGGK...",
  "KGGGGKGGGGGK....",
  "KGGGGGGGGGK.....",
  ".KGGGGGGGK......",
  "..KGGGGGK.......",
  "...KGGGK........",
  "....KKK.........",
  "................",
  "................",
})

icon("cross", {
  "................",
  "..KKK......KKK..",
  ".KRRRK....KRRRK.",
  ".KRRRRK..KRRRRK.",
  ".KRRRRRKKRRRRRK.",
  "..KRRRRRRRRRRK..",
  "...KRRRRRRRRK...",
  "....KRRRRRRK....",
  "....KRRRRRRK....",
  "...KRRRRRRRRK...",
  "..KRRRRRRRRRRK..",
  ".KRRRRRKKRRRRRK.",
  ".KRRRRK..KRRRRK.",
  ".KRRRK....KRRRK.",
  "..KKK......KKK..",
  "................",
}, "xy")

-- the approved stubby mouse (2026-10-05); the button in use is blue
local function mouse(l, m, r)
  local function row(a, n) return a:rep(n) end
  local top = "...K" .. row(l, 2) .. "K" .. row(m, 2) .. "K" .. row(r, 2) .. "K..."
  local mid = "..K" .. row(l, 3) .. "K" .. row(m, 2) .. "K" .. row(r, 3) .. "K.."
  return {
    "................",
    "....KKKKKKKK....",
    top, mid, mid, mid, mid,
    "..KKKKKKKKKKKK..",
    "..KWWWWWWWWWWK..",
    "..KWWWWWWWWWWK..",
    "..KWWWWWWWWWWK..",
    "..KWWWWWWWWWWK..",
    "..KSSSSSSSSSSK..",
    "...KSSSSSSSSK...",
    "....KKKKKKKK....",
    "................",
  }
end
icon("mouse_left", mouse("B", "W", "W"))
icon("mouse_right", mouse("W", "W", "B"))
icon("mouse_wheel", mouse("W", "B", "W"), "x")
icon("mouse_none", mouse("W", "W", "W"), "x")

-- the approved key (2026-10-05) without its letter: the game writes it. Nine-sliced at 5 pixels, so the corners stay as drawn
icon("keycap", {
  "................",
  "..KKKKKKKKKKKK..",
  ".KWWWWWWWWWWWWK.",
  ".KWWWWWWWWWWWWK.",
  ".KWWWWWWWWWWWWK.",
  ".KWWWWWWWWWWWWK.",
  ".KWWWWWWWWWWWWK.",
  ".KWWWWWWWWWWWWK.",
  ".KWWWWWWWWWWWWK.",
  ".KWWWWWWWWWWWWK.",
  ".KWWWWWWWWWWWWK.",
  ".KSSSSSSSSSSSSK.",
  ".KEEEEEEEEEEEEK.",
  ".KEEEEEEEEEEEEK.",
  "..KKKKKKKKKKKK..",
  "................",
}, "x")

icon("mark_drag", {
  "..........",
  "......C...",
  "......CC..",
  "......CCC.",
  "C.C.CCCCCC",
  "......CCC.",
  "......CC..",
  "......C...",
})

icon("mark_scroll", {
  "..C..",
  ".CCC.",
  "CCCCC",
  ".....",
  ".....",
  ".....",
  ".....",
  ".....",
  "CCCCC",
  ".CCC.",
  "..C..",
}, "xy")

icon("paste", {
  ".....KKKKKK.....",
  ".....KLLLLK.....",
  ".....KBBBBK.....",
  ".....KBBBBK.....",
  "..KKKKBBBBKKKK..",
  "..KBBBBBBBBBBK..",
  "...KBBBBBBBBK...",
  "....KBBBBBBK....",
  ".....KBBBBK.....",
  "......KBBK......",
  ".KKKKKKKKKKKKKK.",
  "KWWWWWWWWWWWWWWK",
  "KWWWWWWWWWWWWWWK",
  "KSSSSSSSSSSSSSSK",
  ".KKKKKKKKKKKKKK.",
  "................",
}, "x")

icon("cursor", {
  "................",
  "...K............",
  "..KWKK..........",
  "..KWWWK.........",
  "..KWWWWK........",
  "..KWWWWWK.......",
  "..KWWWWWWK......",
  "..KWWWWWWWK.....",
  "..KWWWWWWWWK....",
  "..KWWWWWKKK.....",
  "..KWWKWWWK......",
  "..KWK.KWWK......",
  "...K..KWWWK.....",
  ".......KWWK.....",
  "........KK......",
  "................",
})

icon("play", {
  "................",
  "..KKK...........",
  "..KWWKK.........",
  "..KWWWWKK.......",
  "..KWWWWWWKK.....",
  "..KWWWWWWWWKK...",
  "..KWWWWWWWWWWKK.",
  "..KWWWWWWWWWWWWK",
  "..KWWWWWWWWWWWWK",
  "..KWWWWWWWWWWKK.",
  "..KWWWWWWWWKK...",
  "..KWWWWWWKK.....",
  "..KWWWWKK.......",
  "..KSSKK.........",
  "..KKK...........",
  "................",
}, "y")

icon("pause", {
  "................",
  "..KKKK....KKKK..",
  ".KWWWWK..KWWWWK.",
  ".KWWWWK..KWWWWK.",
  ".KWWWWK..KWWWWK.",
  ".KWWWWK..KWWWWK.",
  ".KWWWWK..KWWWWK.",
  ".KWWWWK..KWWWWK.",
  ".KWWWWK..KWWWWK.",
  ".KWWWWK..KWWWWK.",
  ".KWWWWK..KWWWWK.",
  ".KWWWWK..KWWWWK.",
  ".KWWWWK..KWWWWK.",
  ".KSSSSK..KSSSSK.",
  "..KKKK....KKKK..",
  "................",
}, "x")

local NEXT = {
  "................",
  "................",
  "KKK........KKKK.",
  "KWWKK.....KWWWWK",
  "KWWWWKK...KWWWWK",
  "KWWWWWWKK.KWWWWK",
  "KWWWWWWWWKKWWWWK",
  "KWWWWWWWWKKWWWWK",
  "KWWWWWWWWKKWWWWK",
  "KWWWWWWWWKKWWWWK",
  "KWWWWWWKK.KWWWWK",
  "KWWWWKK...KWWWWK",
  "KSSKK.....KSSSSK",
  "KKK........KKKK.",
  "................",
  "................",
}
icon("step_next", NEXT, "y")
local PREV = {}
for i, r in ipairs(NEXT) do PREV[i] = r:reverse() end
icon("step_prev", PREV, "y")

icon("restart", {
  "................",
  "......KK........",
  ".....KWWKK......",
  ".....KWWWWKK....",
  "....KWWWWWWWK...",
  "...KWWWWWWWWK...",
  "..KWWKWWWWKK....",
  ".KWWWKWWKK......",
  ".KWWK.KK....KK..",
  ".KWWK......KWWK.",
  ".KWWK......KWWK.",
  ".KWWWK....KWWWK.",
  "..KWWKKKKKKWWK..",
  "...KWWWWWWWWK...",
  "....KSSSSSSK....",
  ".....KKKKKK.....",
})

icon("help", {
  "......KKKK......",
  "....KKWWWWKK....",
  "...KWWBBBBWWK...",
  "..KWWBBWWBBWWK..",
  ".KWWWBBWWBBWWWK.",
  ".KWWWWWWWBBWWWK.",
  "KWWWWWWWBBWWWWWK",
  "KWWWWWWBBWWWWWWK",
  "KWWWWWWBBWWWWWWK",
  "KWWWWWWWWWWWWWWK",
  ".KWWWWWBBWWWWWK.",
  ".KWWWWWBBWWWWWK.",
  "..KSSSSSSSSSSK..",
  "...KSSSSSSSSK...",
  "....KKSSSSKK....",
  "......KKKK......",
})

icon("house", {
  ".......KK.......",
  "......KLLK.KKK..",
  ".....KLBBLKKSK..",
  "....KLBBBBLKSK..",
  "...KLBBBBBBLKK..",
  "..KLBBBBBBBBLK..",
  ".KLBBBBBBBBBBLK.",
  "KDDDDDDDDDDDDDDK",
  ".KKKKKKKKKKKKKK.",
  "..KWWWWWWWWWWK..",
  "..KWLLWKKWLLWK..",
  "..KWLLKBBKLLWK..",
  "..KWWWKBBKWWWK..",
  "..KSSSKBBKSSSK..",
  "...KKKKKKKKKK...",
  "................",
})

-- in a text box: a small magnifier, no outline
icon("mark_search", {
  ".MMM....",
  "M...M...",
  "M...M...",
  "M...M...",
  ".MMM....",
  "....M...",
  ".....M..",
  "........",
})

-- a servers' or a warning's mark
icon("warn", {
  ".......KK.......",
  "......KYYK......",
  "......KYYK......",
  ".....KYYYYK.....",
  ".....KYKKYK.....",
  "....KYYKKYYK....",
  "....KYYKKYYK....",
  "...KYYYKKYYYK...",
  "...KYYYKKYYYK...",
  "..KYYYYYYYYYYK..",
  "..KYYYYKKYYYYK..",
  ".KYYYYYKKYYYYYK.",
  ".KOOOOOOOOOOOOK.",
  "..KKKKKKKKKKKK..",
  "................",
  "................",
}, "x")
PAL.Y = { 255, 200, 87 }
PAL.O = { 224, 150, 44 }

-- ---- checks: every row as wide as the first, symmetrical things exactly symmetrical (shade planes left out) ------------------
local function shape(ch) return ch == "." and "." or ch == "K" and "K" or "x" end
local bad = 0
for _, name in ipairs(ORDER) do
  local rows = I[name]
  for i, r in ipairs(rows) do
    if #r ~= #rows[1] then print("WIDTH " .. name .. " row " .. (i - 1) .. ": " .. #r); bad = bad + 1 end
  end
  local s = SYM[name]
  if s then
    local w, h = #rows[1], #rows
    for y = 1, h do for x = 1, w do
      local c = rows[y]:sub(x, x)
      if s:find("x") and c ~= rows[y]:sub(w + 1 - x, w + 1 - x) then print("NOT SYMMETRICAL left-right " .. name .. " " .. (x - 1) .. "," .. (y - 1)); bad = bad + 1 end
      if s:find("y") and shape(c) ~= shape(rows[h + 1 - y]:sub(x, x)) then print("NOT SYMMETRICAL top-bottom " .. name .. " " .. (x - 1) .. "," .. (y - 1)); bad = bad + 1 end
    end end
  end
end
if bad > 0 then print(bad .. " problems, nothing written") return end

-- ---- the master, the shipped sheet, the preview ----------------------------------------------------------------------------
local COLS = 8
local ROWS = math.ceil(#ORDER / COLS)
local function px(c, a) return app.pixelColor.rgba(c[1], c[2], c[3], a or 255) end
local function stamp(img, name, ox, oy, k)
  for y, r in ipairs(I[name]) do for x = 1, #r do
    local ch = r:sub(x, x)
    if ch ~= "." then
      for j = 0, k - 1 do for i = 0, k - 1 do img:drawPixel(ox + (x - 1) * k + i, oy + (y - 1) * k + j, px(PAL[ch])) end end
    end
  end end
end

local spr = Sprite(COLS * 16, ROWS * 16, ColorMode.RGB)
spr.gridBounds = Rectangle(0, 0, 16, 16)
spr.layers[1].name = "icons"
local img = Image(spr.width, spr.height, ColorMode.RGB)
local json = {}
for n, name in ipairs(ORDER) do
  local x, y = ((n - 1) % COLS) * 16, ((n - 1) // COLS) * 16
  stamp(img, name, x, y, 1)
  local w, h = #I[name][1], #I[name]
  local s = spr:newSlice(Rectangle(x, y, w, h))
  s.name = name
  json[#json + 1] = ('  "%s": {"x": %d, "y": %d, "w": %d, "h": %d}'):format(name, x, y, w, h)
end
spr:newCel(spr.layers[1], 1, img, Point(0, 0))
spr:saveAs(ROOT .. "/dev/ui/icons.aseprite")
local ship = ROOT .. "/src/main/resources/assets/buildbuddy/ui/"
spr:saveCopyAs(ship .. "pixel.png")
local f = io.open(ship .. "pixel.json", "w")
f:write('{\n "cell": 16,\n "size": [' .. spr.width .. ", " .. spr.height .. '],\n "sprites": {\n' .. table.concat(json, ",\n") .. "\n }\n}\n")
f:close()

local K, PAD = 6, 6
local cell = 16 * K + PAD
local pv = Image(COLS * cell + PAD, ROWS * cell + PAD + 28, ColorMode.RGB)
pv:clear(px({ 14, 42, 71 }))
for n, name in ipairs(ORDER) do
  local ox, oy = PAD + ((n - 1) % COLS) * cell, PAD + ((n - 1) // COLS) * cell
  local bg = (n + (n - 1) // COLS) % 2 == 0 and { 10, 27, 48 } or { 44, 102, 201 }
  for y = 0, 16 * K - 1 do for x = 0, 16 * K - 1 do pv:drawPixel(ox + x, oy + y, px(bg)) end end
  stamp(pv, name, ox, oy, K)
  stamp(pv, name, PAD + (n - 1) * 20, ROWS * cell + PAD + 6, 1)
end
pv:saveAs(ROOT .. "/dev/ui/out/icons_preview.png")
print(#ORDER .. " icons, " .. spr.width .. " x " .. spr.height)
