"""The houses and the garden of the lessons, written as code (a box of block states) and handed to a lesson as a group.

Every house fits a square footprint (so a turn keeps it on its spot), has its door in the south wall and something lopsided (a
chimney, a tower), so a turn or a mirror shows. Only blocks that exist in 1.20.1: the lessons run on every version."""
import string

CHARS = string.ascii_letters + string.digits + "!#$%&*+-/:;<=>?@^_~"


class Blocks:
    """A box of block states: set cells, then `group(L, ...)` writes it into a lesson with one palette letter for each state."""

    def __init__(self, w, h, d):
        self.w, self.h, self.d = w, h, d
        self.at = {}

    def set(self, x, y, z, spec):
        assert 0 <= x < self.w and 0 <= y < self.h and 0 <= z < self.d, (x, y, z)
        if spec is None:
            self.at.pop((x, y, z), None)
        else:
            self.at[(x, y, z)] = "minecraft:" + spec
        return self

    def fill(self, x0, x1, y0, y1, z0, z1, spec):
        for y in range(y0, y1 + 1):
            for z in range(z0, z1 + 1):
                for x in range(x0, x1 + 1):
                    self.set(x, y, z, spec)
        return self

    def layers(self, L):
        """The rows of letters a lesson's group wants; new states get new letters in the lesson's palette."""
        letters = {spec: ch for ch, spec in L.palette.items()}
        out = []
        for y in range(self.h):
            rows = []
            for z in range(self.d):
                row = ""
                for x in range(self.w):
                    spec = self.at.get((x, y, z))
                    if spec is None:
                        row += "."
                        continue
                    if spec not in letters:
                        ch = next(c for c in CHARS if c not in L.palette)
                        L.key(ch, spec)
                        letters[spec] = ch
                    row += letters[spec]
                rows.append(row)
            out.append(rows)
        return out

    def cells(self, pred=lambda x, y, z, spec: True):
        """Every cell in the order the mod builds: bottom up, north to south, west to east."""
        return [[x, y, z] for (y, z, x) in sorted((y, z, x) for (x, y, z) in self.at) if pred(x, y, z, self.at[(x, y, z)])]

    def count(self, *names):
        return sum(1 for s in self.at.values() if s.split("[")[0].removeprefix("minecraft:") in names)


def stairs(kind, facing, half="bottom", shape="straight"):
    return f"{kind}_stairs[facing={facing},half={half},shape={shape}]"


def door(b, x, y, z, kind, facing="north", hinge="right"):
    """A shut door, flush with the outside of a south wall (a door faces the way its builder looked)."""
    b.set(x, y, z, f"{kind}_door[facing={facing},half=lower,hinge={hinge}]")
    b.set(x, y + 1, z, f"{kind}_door[facing={facing},half=upper,hinge={hinge}]")


def pane(axis):
    return "glass_pane[east=true,west=true]" if axis == "x" else "glass_pane[north=true,south=true]"


def cottage(walls="calcite", frame="stripped_spruce_log", roof="mangrove", base="stone_bricks", front="warped"):
    """The house every lesson builds or moves (7 wide, 8 high, 7 deep with its eaves): one room in a timber frame on a stone foot, a
    steep tiled roof with a deep eave, a brick chimney on its east side, a coloured door with a lantern, bushes at the wall."""
    b = Blocks(7, 8, 7)
    post, beam = frame + "[axis=y]", frame + "[axis=x]"
    b.fill(1, 5, 0, 0, 1, 5, base)
    b.fill(1, 5, 1, 2, 1, 5, walls)
    b.fill(2, 4, 1, 2, 2, 4, None)
    b.fill(1, 5, 3, 3, 1, 5, walls)
    for z in (1, 5):
        b.fill(1, 5, 3, 3, z, z, beam)
        for x in (1, 5):
            b.fill(x, x, 0, 2, z, z, post)
        b.fill(2, 4, 4, 4, z, z, walls)
        b.set(3, 5, z, walls)
    door(b, 3, 1, 5, front)
    b.set(3, 4, 5, pane("x"))
    b.set(2, 2, 5, pane("x"))
    for y in (1, 2):
        b.set(5, y, 3, pane("z"))
        b.set(1, y, 3, pane("z"))
    b.set(3, 2, 1, pane("x"))
    # flush with the front wall, so the gable and its window stay in the light
    for z in range(6):
        for k in range(3):
            b.set(k, 3 + k, z, stairs(roof, "east"))
            b.set(6 - k, 3 + k, z, stairs(roof, "west"))
        b.set(3, 6, z, f"{roof}_slab[type=bottom]")
    b.fill(5, 5, 4, 6, 2, 2, "bricks")
    b.set(5, 7, 2, "brick_wall[up=true]")
    b.set(3, 0, 6, stairs("stone_brick", "north"))
    b.set(4, 2, 6, "wall_torch[facing=south]")
    b.set(1, 0, 6, "flowering_azalea_leaves[persistent=true]")
    b.set(5, 0, 6, "azalea_leaves[persistent=true]")
    b.set(6, 0, 1, "azalea_leaves[persistent=true]")
    return b


def barn():
    """A red barn with white corners under a grey roof: a card of the mock Library."""
    b = Blocks(7, 7, 7)
    b.fill(1, 5, 0, 2, 1, 5, "mangrove_planks")
    for z in (1, 5):
        for x in (1, 5):
            b.fill(x, x, 0, 2, z, z, "quartz_block")
        b.fill(2, 4, 3, 3, z, z, "mangrove_planks")
        b.set(3, 4, z, "mangrove_planks")
    b.fill(1, 5, 3, 3, 5, 5, "mangrove_planks")
    b.fill(2, 4, 0, 1, 5, 5, "stripped_oak_log[axis=y]")
    for z in range(6):
        for k in range(3):
            b.set(k, 3 + k, z, stairs("stone_brick", "east"))
            b.set(6 - k, 3 + k, z, stairs("stone_brick", "west"))
        b.set(3, 6, z, "stone_brick_slab[type=bottom]")
    return b


def tower():
    """A stone watchtower with a pointed roof: a card of the mock Library."""
    b = Blocks(5, 8, 5)
    b.fill(1, 3, 0, 4, 1, 3, "stone_bricks")
    b.fill(1, 3, 3, 3, 1, 3, "oak_planks")
    b.set(2, 4, 3, "glass_pane[east=true,west=true]").set(3, 4, 2, "glass_pane[north=true,south=true]")
    door(b, 2, 0, 3, "oak")
    for i in range(5):
        b.set(i, 5, 0, stairs("dark_prismarine", "south")).set(i, 5, 4, stairs("dark_prismarine", "north"))
        if 0 < i < 4:
            b.set(0, 5, i, stairs("dark_prismarine", "east")).set(4, 5, i, stairs("dark_prismarine", "west"))
    b.fill(1, 3, 5, 5, 1, 3, "dark_prismarine")
    for i in (1, 2, 3):
        b.set(i, 6, 1, stairs("dark_prismarine", "south")).set(i, 6, 3, stairs("dark_prismarine", "north"))
    b.set(1, 6, 2, stairs("dark_prismarine", "east")).set(3, 6, 2, stairs("dark_prismarine", "west"))
    b.set(2, 6, 2, "dark_prismarine").set(2, 7, 2, "dark_prismarine_slab[type=bottom]")
    return b


def garden(L, w=11, d=11, path=(), keep=()):
    """The ground a lesson stands on: one layer of lawn, its top at y = 2, a path of trodden earth and plants
    along the edges (never in `keep`, boxes x0, z0, x1, z1 where something stands or a house moves through)."""
    g = Blocks(w, 1, d)
    g.fill(0, w - 1, 0, 0, 0, d - 1, "grass_block")
    for x, z in path:
        g.set(x, 0, z, "dirt_path")
    L.group("ground", g.layers(L), pos=[0, 1, 0])
    p = Blocks(w, 1, d)
    wild = [(1, 0, "short_grass"), (0, 1, "poppy"), (0, 4, "short_grass"), (0, d - 2, "cornflower"), (1, d - 1, "short_grass"), (w - 2, 0, "oxeye_daisy"), (w - 1, 2, "short_grass"),
            (w - 1, 5, "dandelion"), (w - 1, d - 2, "azure_bluet"), (w - 2, d - 1, "poppy"), (w - 4, d - 1, "short_grass")]
    for x, z, what in wild:
        if (x, z) in path or any(k[0] <= x < k[2] and k[1] <= z < k[3] for k in keep):
            continue
        p.set(x, 0, z, what)
    L.group("plants", p.layers(L), pos=[0, 2, 0])
