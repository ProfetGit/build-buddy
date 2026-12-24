"""The lessons. Run make.py to write them into src/main/resources/assets/buildbuddy/ponders/."""
import math

import houses
from houses import garden
from pondlib import Lesson, Builder, add, follow_cursor
from recording import Recording, Take

HOUSE = houses.cottage()
W, H, D = HOUSE.w, HOUSE.h, HOUSE.d      # 7 x 8 x 7: the box every lesson moves, fits and measures
MID = (W / 2, 0, D / 2)
SIZE = f"{W} x {H} x {D}"
TOP = 2.0                                # the top of the lawn
FRONT = math.pi / 4                      # the camera that sees the south wall (the door) on the left and the east wall on the right
DRIFT = 0.13                             # how far the camera drifts and comes back over a lesson
FIT = 3.0                                # more zoom than any stage has room for: the picture is as large as the frame allows


def orbit(L, dur, base=FRONT, focus=None, pitch=0.5):
    """The camera of a lesson: the whole stage as large as it fits, drifting slowly to one side and back so it reads as a solid thing."""
    f = focus or [L.size[0] / 2, 4.6, L.size[2] / 2]
    L.cam(0, yaw=base, pitch=pitch, zoom=FIT, close=0, focus=f)
    L.cam(dur / 2, ease="inOut", yaw=base + DRIFT)
    L.cam(dur, ease="inOut", yaw=base, zoom=FIT, close=0, focus=f, pitch=pitch)


def close_up(L, t0, t1, at, zoom, dur=0.9):
    """The camera goes in to a place, stays while something small happens there, and comes back. Zoom is samples of the stage's own fit (1.5 to 3)."""
    f = L.camera_keys[0]["focus"]
    L.cam(t0, zoom=FIT, close=0, focus=f)
    L.cam(t0 + dur, ease="inOut", zoom=zoom, close=1, focus=list(at))
    L.cam(t1 - dur, zoom=zoom, close=1, focus=list(at))
    L.cam(t1, ease="inOut", zoom=FIT, close=0, focus=f)


def house(L, id, pos, blocks=HOUSE, **kw):
    L.group(id, blocks.layers(L), pos=list(pos), **kw)


def yard(L, w, d, c, keep=()):
    """A lawn with the house's plot at `c` and a path from its door to the edge."""
    path = [(c[0] + 3, z) for z in range(c[2] + D, d)]
    garden(L, w, d, path=path, keep=[(c[0], c[2], c[0] + W, c[2] + D), *keep])


def place():
    """The place lesson, built on a take recorded in the real client (rec/place.rec.json, made by `TAKE=place dev/demo/run.sh <out> ponder-take`):
    where the ghost goes, how it turns, what a lift and a mirror do and where the crosshair was are what the mod really did.
    The words, the camera, the Library card and the little pictures are written here and hang on the take's marks.
    Seen from behind at first: two turns bring the door round to the path, which is why one turns a build at all."""
    take = Take(Recording.load("place"), 0.0)
    lead = 1.3                                       # the Library stays on screen a little longer: a first-time reader needs it
    take.offset = 1.9 + lead - take.rec.t("appear")  # the ghost appears at 3.2 s of the lesson
    T = take.T
    dur = 18.0 + lead
    L = Lesson("place", "Place a blueprint", "Pick a blueprint, turn it, lift it, mirror it and click to put it down.", action="place",
               tags=["library", "ghost", "turn", "lift", "mirror", "lock", "place"], duration=dur, size=(11, 10, 11))
    garden(L, 11, 11, path=[(6, 0), (6, 1)], keep=[(0, 4, 7, 11), (3, 2, 10, 9)])
    house(L, "ghost", [0, TOP, 0], mode="ghost")
    for k, other in enumerate((houses.barn(), houses.tower()), 1):
        L.group(f"card{k}", other.layers(L), pos=[2, TOP, 2])
        L.move(f"card{k}", 0, visible=0)
    orbit(L, dur, FRONT + math.pi)

    # the ghost: the recorded transform, between its appearing and the end of the take, then it fades so the lesson loops
    appear = T("appear")
    L.move("ghost", 0, visible=0, alpha=0, turn=0, mirror=0)
    L.move("ghost", appear, ease="step", visible=1)
    L.move("ghost", appear + 0.4, ease="out", alpha=1)
    pos, turn = take.apply_ghost(L, "ghost", "Cottage")
    L.move("ghost", dur - 1.0, alpha=1)
    L.move("ghost", dur - 0.4, ease="inOut", alpha=0)
    L.move("ghost", dur - 0.3, ease="step", visible=0, turn=0)
    L.move("ghost", dur - 0.3, mirror=0)

    # the cursor: the card of the Library, then the crosshair of the take
    L.cursor(0, screen=[0.62, 0.62], alpha=0)
    L.cursor(0.4, ease="out", alpha=1)
    L.cursor(1.5, ease="inOut", panel=["library", 0])
    L.click(1.9)
    first = take.rec.aim()[0]
    L.cursor(appear, ease="inOut", at=[first["x"], first["y"], first["z"]])
    take.cursor(L, until=T("done") + 0.5, after=appear + 0.05)
    L.cursor(dur - 1.0, ease="inOut", alpha=0)
    L.cursor(dur, ease="inOut", screen=[0.62, 0.62], alpha=0)
    L.panel("library", 0.0, appear, cards=["Cottage", "Barn", "Watchtower"], rect=[0.03, 0.06, 0.34, 0.88], keys=[{"t": 0, "hot": -1}, {"t": 1.5, "hot": 0}])

    for m in ("turn1", "turn2", "lift_up", "lift_down"):
        L.sound(T(m), "wheel_tick", 0.8)
    L.sound(T("mirror"), "ui_press", 0.8)
    L.sound(T("lock"), "lock")
    s2, s3, s4 = T("turn1") - 0.5, T("lift_up") - 0.6, T("lock") - 0.8
    L.caption(0.0, s2, "Pick a blueprint in the Library. It follows where you look.", "1  Pick it")
    L.caption(s2, s3, "Scroll to turn it a quarter at a time, until the door is where you want it.", "2  Turn it")
    L.caption(s3, s4, "Shift and scroll lifts it, M mirrors it.", "3  Lift or mirror it")
    L.caption(s4, dur, "Click to put it down. It settles and stays where you left it.", "4  Lock it")
    L.chips(appear + 0.3, s2, [["Click", "Lock in place"], ["V", "Cancel"]])
    L.chips(s2, s3, [["Scroll", "Turn"]], lit=[(0, T(m), T(m) + 0.7) for m in ("turn1", "turn2")])
    L.chips(s3, s4, [["Shift+Scroll", "Up / down"], ["M", "Mirror"]],
            lit=[(0, T("lift_up"), T("lift_up") + 0.6), (0, T("lift_down"), T("lift_down") + 0.6), (1, T("mirror"), T("mirror") + 0.6)])
    L.chips(s4, dur, [["Click", "Lock in place"]], lit=[(0, T("lock"), T("lock") + 0.6)])

    # how far it is lifted: a line from the ground to the ghost at the corner nearest the camera, while it is up
    up0, up1 = T("lift_up"), T("lift_down") + 0.9
    foot = lambda v: [v[0] - 0.4, TOP, v[2] - 0.4]
    keys = []
    for t, v, e in pos.ks:
        if up0 - 0.3 <= t <= up1 + 0.3:
            keys.append({"t": t, "a": foot(v), "b": [v[0] - 0.4, v[1], v[2] - 0.4], **({"ease": e} if e else {})})
    L.overlay("dim", up0 - 0.05, up1, a=foot(pos.ks[0][1]), b=foot(pos.ks[0][1]), text="+1", color="gold", keys=keys)
    L.overlay("label", T("lock") + 0.6, dur - 1.0, at=add(pos.ks[-1][1], (W / 2, H + 2.4, D / 2)), text="Locked", color="green")
    return L


def handles(L, pos, turn, t0, t1, hot=None, fade=0.4):
    """The six arrows and the ring round the house whose corner follows `pos`, between two times; `hot` is an arrow name that is grabbed (a list of hot keys)."""
    x, y, z = W / 2, H / 2, D / 2
    spots = {"east": ((W, y, z), "+x"), "west": ((0, y, z), "-x"), "north": ((x, y, 0), "-z"), "south": ((x, y, D), "+z"), "up": ((x, H, z), "+y")}
    for name, (off, d) in spots.items():
        keys = pos.derive("at", lambda v, o=off: add(v, o), t0, t1)
        if hot and name in hot:
            keys = sorted(keys + [{"t": t, "hot": h} for (t, h) in hot[name]], key=lambda k: k["t"])
        L.overlay("arrow", t0, t1, at=add(pos.ks[0][1], off), dir=d, len=1.9, keys=keys, fade=fade)
    ring_keys = pos.derive("center", lambda v: add(v, MID), t0, t1)
    ring_keys += turn.derive("angle", lambda v: v, t0, t1)
    if hot and "ring" in hot:
        ring_keys += [{"t": t, "hot": h} for (t, h) in hot["ring"]]
    L.overlay("ring", t0, t1, center=add(pos.ks[0][1], MID), radius=RING, angle=0, keys=sorted(ring_keys, key=lambda k: k["t"]), fade=fade)


RING = 4.95


def edit():
    """The edit lesson, built on a recorded take: the east arrow dragged, the ring dragged, the build carried by its body and three undos
    (rec/edit.rec.json). Where the build goes, and when, is what the mod did; the pictures round it follow. Seen from the south-west,
    so the door is in view before and after the turn."""
    lead = 1.5                                       # time to read the first step before anything moves
    take = Take(Recording.load("edit"), lead)
    T = take.T
    dur = math.ceil((lead + take.rec.duration + 1.2) * 2) / 2
    L = Lesson("edit", "Move and turn a build", "Drag arrows or the ring, or carry the whole build, and undo anything.", action="edit",
               tags=["edit", "move", "turn", "carry", "arrows", "ring", "undo", "mirror", "delete"], duration=dur, size=(12, 10, 12), frame=[0.0, 0.09, 1.0, 1.0])
    garden(L, 12, 12, keep=[(2, 2, 11, 9), (0, 4, 7, 11)])
    house(L, "ghost", [2, TOP, 2], mode="ghost")
    orbit(L, dur, FRONT - math.pi / 2)
    pos, turn = take.apply_ghost(L, "ghost", "Cottage")

    # the handles are there from the start, go while the build is carried (the game hides them then), and come back
    hot = {"east": [(0, 0), (T("grab_east"), 1), (T("drop_east") + 0.2, 0)], "ring": [(0, 0), (T("grab_ring"), 1), (T("drop_ring") + 0.2, 0)]}
    carry0, carry1 = T("grab_body") - 0.15, T("drop_body") + 0.3
    handles(L, pos, turn, 0.6, carry0, hot=hot)
    handles(L, pos, turn, carry1, dur - 0.5)

    # the cursor rides on the thing it moves
    tip = (W + 0.8, H / 2, D / 2)
    L.cursor(0, screen=[0.76, 0.55], alpha=0)
    for m in ("drag_east", "drag_ring", "carry"):
        L.sound(T(m) - 0.15, "ui_press", 0.8)
    for m in ("drop_east", "drop_ring", "drop_body"):
        L.sound(T(m), "snap")
    L.cursor(T("grab_east") - 0.9, ease="out", alpha=1)
    L.cursor(T("grab_east"), ease="inOut", at=add(pos.value_at(T("grab_east")), tip))
    L.cursor(T("drag_east") - 0.2, down=True)
    follow_cursor(L, pos, tip, T("drag_east") - 0.15, T("drop_east"))
    L.cursor(T("drop_east"), down=False)
    # the ring is taken on its west side, nearest the camera: the take turned it from the east, the angle is the same
    rc = add(pos.value_at(T("grab_ring")), (W / 2, 0.05, D / 2))
    on_ring = lambda a: [rc[0] + RING * math.cos(math.radians(a)), rc[1], rc[2] + RING * math.sin(math.radians(a))]
    L.cursor(T("grab_ring"), ease="inOut", at=on_ring(90))
    L.cursor(T("drag_ring") - 0.1, down=True)
    for i in range(9):
        L.cursor(T("drag_ring") + (T("drop_ring") - T("drag_ring") - 0.2) * i / 8, ease="linear", at=on_ring(90 + 90 * i / 8))
    L.cursor(T("drop_ring"), down=False)
    body = (1.0, 1.5, D)
    L.cursor(T("grab_body"), ease="inOut", at=add(pos.value_at(T("grab_body")), body))
    L.cursor(T("carry") - 0.2, down=True)
    follow_cursor(L, pos, body, T("carry") - 0.15, T("drop_body"))
    L.cursor(T("drop_body"), down=False)
    L.cursor(T("drop_body") + 0.9, ease="inOut", alpha=0)
    L.cursor(dur, alpha=0)

    # words in the picture: how far, counting, the angle, the carry; beside the thing that is dragged
    over = lambda v: add(v, (W / 2, H + 0.9, D / 2))
    beside = lambda v: add(v, (W + 3.2, H / 2 + 1.6, D / 2))
    under = lambda v: add(v, (W / 2 - 5.6, 0, D / 2 + 5.6))
    crossing = [next(t for t, v, _ in pos.ks if v[0] >= 2 + n - 0.05) for n in (1, 2)]
    for n, (a0, a1) in enumerate(zip(crossing, crossing[1:] + [T("drop_east") + 1.0]), 1):
        L.overlay("label", a0, a1 - 0.01, at=beside(pos.value_at(a0)), text=f"+{n} east", color="x", keys=pos.derive("at", beside, a0, a1), fade=0)
    t_turn = next(t for t, v, _ in turn.ks if v >= 1)
    L.overlay("label", t_turn, T("drop_ring") + 0.9, at=under(pos.value_at(t_turn)), text="90 degrees", color="ring", fade=0.2)
    before, after = pos.value_at(T("carry") - 0.1), pos.value_at(T("drop_body"))
    dx, dz = round(after[0] - before[0]), round(after[2] - before[2])
    words = [f"{abs(dx)} {'east' if dx > 0 else 'west'}"] if dx else []
    words += [f"{abs(dz)} {'south' if dz > 0 else 'north'}"] if dz else []
    L.overlay("label", T("carry") + 0.2, T("drop_body") + 0.5, at=over(pos.value_at(T("carry") + 0.2)), text=", ".join(words), color="gold",
              keys=pos.derive("at", over, T("carry") + 0.2, T("drop_body") + 0.5), fade=0.2)

    cuts = [0.0, T("grab_east") - 0.6, T("grab_ring") - 0.6, T("grab_body") - 0.6, T("undo1") - 0.6, dur]
    L.caption(cuts[0], cuts[1], "Tap V to edit. Arrows and a ring appear round the build.", "1  Handles")
    L.caption(cuts[1], cuts[2], "Drag an arrow to move the build along that line, a whole block at a time.", "2  Drag an arrow")
    L.caption(cuts[2], cuts[3], "Drag the ring for quarter turns. Ctrl and scroll turns from anywhere.", "3  Turn it")
    L.caption(cuts[3], cuts[4], "Or press on the build itself and look where it should go. Let go to drop it.", "4  Carry it")
    L.caption(cuts[4], cuts[5], "Ctrl and Z undoes your last move, Ctrl and Y does it again. Delete removes the build.", "5  Undo")
    held = lambda *rows: [["Release", "Drop it here"], *rows]
    L.chips(0.0, cuts[1], [["V", "Edit"]], lit=[(0, 0.3, 1.0)])
    L.chips(cuts[1], T("drag_east") - 0.2, [["Drag", "Move east or west"]])
    L.chips(T("drag_east") - 0.2, cuts[2], held(), lit=[(0, T("drop_east") - 0.2, T("drop_east") + 0.3)])
    L.chips(cuts[2], T("drag_ring") - 0.1, [["Drag", "Turn in quarter turns"], ["Ctrl+Scroll", "Turn"]])
    L.chips(T("drag_ring") - 0.1, cuts[3], held(), lit=[(0, T("drop_ring") - 0.2, T("drop_ring") + 0.3)])
    L.chips(cuts[3], T("carry") - 0.2, [["Drag", "Carry the build"]])
    L.chips(T("carry") - 0.2, cuts[4], held(["Scroll", "Lift it up / down"]), lit=[(0, T("drop_body") - 0.2, T("drop_body") + 0.3)])
    L.chips(cuts[4], dur, [["Ctrl+Z / Y", "Undo / Redo"], ["Delete", "Remove"]], lit=[(0, T(f"undo{i}"), T(f"undo{i}") + 0.6) for i in (1, 2, 3)])
    return L


def layers():
    """The layers lesson, built on a recorded take: the window of layers the mod really shows at every moment (rec/layers.rec.json)."""
    take = Take(Recording.load("layers"), 0.0)
    T = take.T
    dur = 18.0
    L = Lesson("layers", "Show a few layers", "Scroll a window of layers up and down the build, make it thicker, show it all again.", action="layers",
               tags=["layers", "slice", "window", "scroll", "floor", "level"], duration=dur, size=(9, 10, 9))
    C = [1, 2, 1]
    yard(L, 9, 9, C)
    house(L, "ghost", C, mode="ghost")
    orbit(L, dur)
    windows = take.window_keys("Cottage", H)
    for t, (lo, hi) in windows:
        L.move("ghost", t, ease="step", window=[lo, hi])
    # the border of the window and its name, while the tool is on: from its start to the click, and again from the second start to the right click
    on = [(T("tool"), T("click") + 0.2), (T("again"), T("right") + 0.3)]
    for i, (a0, a1) in enumerate(on):
        inside = [(t, w) for t, w in windows if a0 <= t < a1]
        # the window as it is when the tool starts (the one before its first change)
        start = [w for t, w in windows if t <= a0][-1] if i else windows[1][1]
        seq = [(a0, start)] + [(t, w) for t, w in inside if t > a0]
        keys = [{"t": seq[0][0], "from": [C[0], C[1] + seq[0][1][0], C[2]], "to": [C[0] + W, C[1] + seq[0][1][1] + 1, C[2] + D]}]
        for (_, was), (t, w) in zip(seq, seq[1:]):
            keys += [{"t": t, "from": [C[0], C[1] + was[0], C[2]], "to": [C[0] + W, C[1] + was[1] + 1, C[2] + D]},
                     {"t": t + 0.16, "ease": "out", "from": [C[0], C[1] + w[0], C[2]], "to": [C[0] + W, C[1] + w[1] + 1, C[2] + D]}]
        L.overlay("box", a0, a1, from_=keys[0]["from"], to=keys[0]["to"], keys=keys, fade=0.2)
        ends = [t for t, _ in seq[1:]] + [a1]
        for (t, w), end in zip(seq, ends):
            text = f"Layer {w[0] + 1} of {H}" if w[0] == w[1] else f"Layers {w[0] + 1} to {w[1] + 1} of {H}"
            L.overlay("label", t, end - 0.01, at=[C[0] + W, C[1] + (w[0] + w[1] + 1) / 2, C[2]], anchor="right", text=text, color="cyan", fade=0)

    for m in ("up1", "up2", "up3", "up4", "down1", "down2", "thick1", "thick2", "thin1"):
        L.sound(T(m), "wheel_tick", 0.8)
    L.sound(T("click"), "ui_press", 0.8)
    L.sound(T("right"), "ui_press", 0.8)
    s2, s3, s4 = T("up1") - 0.6, T("thick1") - 0.6, T("click") - 0.7
    L.caption(0.0, s2, "Layers shows a few layers of the build at a time. It starts at the lowest one that is not finished.", "1  A window")
    L.caption(s2, s3, "Scroll moves the window up and down the build.", "2  Move it")
    L.caption(s3, s4, "Shift and scroll makes the window thicker or thinner.", "3  Thicker, thinner")
    L.caption(s4, dur, "Click ends the tool and keeps what you see. In the tool, right click shows every layer again.", "4  Done")
    pulse = lambda row, *marks: [(row, T(m), T(m) + 0.45) for m in marks]
    move, thick = ["Scroll", "Move up / down"], ["Shift+Scroll", "Thicker / thinner"]
    L.chips(T("tool"), s3, [move], lit=pulse(0, "up1", "up2", "up3", "up4", "down1"))
    L.chips(s3, s4, [thick, move], lit=pulse(0, "thick1", "thick2", "thin1") + pulse(1, "down2"))
    L.chips(s4, T("right") + 0.9, [["Click", "Done"], ["Right click", "Show all layers"]], lit=pulse(0, "click") + pulse(1, "right"))
    return L


def near_first(cells):
    """Cells of a layer in the order that shows: the row nearest the camera first."""
    return sorted(cells, key=lambda c: (c[1], -c[2], c[0]))


def build():
    dur = 22.0
    L = Lesson("build", "Build and check", "The ghost lets go of every block you get right and turns red over a wrong one; the bar counts, a marker shows what is next.", action="build",
               tags=["build", "verify", "check", "progress", "wrong", "red", "next block", "marker"], duration=dur, size=(9, 10, 9))
    C = [1, 2, 1]
    yard(L, 9, 9, C)
    wrong = [2, 1, 5]                        # in the front wall beside the door, where it can be seen
    right = HOUSE.at[tuple(wrong)]
    mistaken = houses.cottage()
    mistaken.set(*wrong, "cobblestone")
    house(L, "ghost", C, mode="ghost", match=["real", "fix"])
    house(L, "real", C, mistaken, start="empty")
    patch = houses.Blocks(1, 1, 1).set(0, 0, 0, right.removeprefix("minecraft:"))
    L.group("fix", patch.layers(L), pos=add(C, wrong), start="empty")
    orbit(L, dur)

    B = Builder(L, "real")
    layer = lambda n: near_first(HOUSE.cells(lambda x, y, z, s: y == n))
    foot = layer(0)
    B.go(3.9, foot[:7], 0.3)
    B.go(6.3, foot, 0.045)
    B.go(8.7, layer(1), 0.06)
    spot = add(add(C, wrong), (0.5, 0.5, 1))
    close_up(L, 9.2, 13.3, spot, 1.9)
    L.clear("real", 11.4, anim="fade", dur=0.25, cells=[wrong])
    L.reveal("fix", 11.9, anim="drop", dur=0.36, all=True)
    L.sound(11.4, "ui_press", 0.7)
    L.sound(12.1, "snap", 0.8)
    L.overlay("label", 10.1, 11.4, at=add(spot, (-0.9, 0, 0.3)), anchor="left", text="Wrong block", color="red", fade=0.2)
    # the next block: the marker walks along the front of layer 3 as the blocks go down
    nxt = layer(2)[:4]
    times = [14.6, 15.2, 15.8, 16.4]
    cell = lambda c: add(C, c)
    marks = [{"t": 13.5, "at": cell(nxt[0])}]
    for i, c in enumerate(nxt):
        B.go(times[i], [c], 0.0)
        if i + 1 < len(nxt):
            marks += [{"t": times[i] + 0.1, "at": cell(c)}, {"t": times[i] + 0.35, "ease": "inOut", "at": cell(nxt[i + 1])}]
    L.overlay("marker", 13.5, 16.6, at=cell(nxt[0]), keys=marks, fade=0.3)
    L.overlay("label", 13.7, 14.6, at=add(cell(nxt[0]), (-0.1, 0.5, 1.2)), anchor="left", text="Next block", color="gold", fade=0.2)
    # the rest, bottom up, then the finished house stands for a moment and the lesson starts over
    rest = near_first(HOUSE.cells(lambda x, y, z, s: y >= 2))
    left = [c for c in rest if tuple(c) not in B.done]
    B.go(17.0, left, 2.2 / len(left))
    done = 19.6
    L.clear("real", 21.4, anim="fade", dur=0.45, all=True)
    L.clear("fix", 21.4, anim="fade", dur=0.45, all=True)
    L.panel("bar", 0.4, 21.4, label="Cottage", value=0, done=True, keys=B.progress(len(HOUSE.at)), fade=0.4)
    L.panel("stamp", done, 21.3, text="DONE", color="green", rect=[0.72, 0.36, 0.2, 0.16], fade=0.1)
    L.sound(done, "complete")

    L.caption(0.0, 3.6, "The ghost shows what is still missing. The bar counts what you have built.", "1  Check")
    L.caption(3.6, 8.5, "Place a block where the ghost is and the ghost lets go of it.", "2  Build")
    L.caption(8.5, 13.2, "A block that does not match shows the ghost in red. Swap it for the right one.", "3  Wrong blocks go red")
    L.caption(13.2, 16.8, "In Build, turn on Mark the next block to build: a marker shows where to build next.", "4  The next block")
    L.caption(16.8, dur, "When everything matches the bar is full and a chime plays.", "5  Done")
    return L


def auto():
    dur = 21.0
    L = Lesson("auto", "Let the mod place blocks", "Assist places what you look at, Sweep builds what is in reach while you walk, and a server is asked about first.", action="auto",
               tags=["auto", "assist", "sweep", "place", "server", "warning", "printer", "build"], duration=dur, size=(11, 10, 11))
    C = [2, 2, 2]
    yard(L, 11, 11, C)
    house(L, "ghost", C, mode="ghost", match=["real"])
    house(L, "real", C, start="empty")
    orbit(L, dur)
    B = Builder(L, "real")

    # Assist: the crosshair goes over the foundation, a row after a row, and each ghost block under it goes down at once
    order = []
    for k, z in enumerate((5, 4, 3)):
        order += [[x, 0, z] for x in (range(1, 6) if k % 2 == 0 else range(5, 0, -1))]
    t0, gap = 1.5, 0.19
    on = lambda c: [C[0] + c[0] + 0.5, C[1] + 1, C[2] + c[2] + 0.5]
    L.cursor(0, screen=[0.72, 0.6], alpha=0)
    L.cursor(0.5, ease="out", alpha=1)
    L.cursor(t0, ease="inOut", at=on(order[0]), down=True)
    for k, c in enumerate(order[1:], 1):
        L.cursor(t0 + gap * k, ease="linear", at=on(c), down=True, alpha=1)
    B.go(t0, order, gap, anim="pop", dur=0.2)
    end = t0 + gap * len(order)
    L.cursor(end, down=False)
    L.cursor(end + 0.5, ease="inOut", alpha=0)

    # Sweep: the player walks round the house and whatever is in reach goes down, lowest layer first, as the mod picks it
    reach, s0, s1 = 5.0, 5.4, 13.6
    walk = [(s0, 9.9, 1.1), (s0 + 3.0, 9.9, 9.9), (s0 + 6.0, 1.1, 9.9), (s0 + 7.6, 1.1, 4.6)]

    def stands(t):
        for (a, ax, az), (b, bx, bz) in zip(walk, walk[1:]):
            if t <= b:
                k = max(0, (t - a) / (b - a))
                return ax + (bx - ax) * k, az + (bz - az) * k
        return walk[-1][1:]

    todo = [c for c in HOUSE.cells() if tuple(c) not in B.done]
    t, step = s0 + 0.5, 6.7 / len(todo)
    while todo and t < s1:
        px, pz = stands(t)
        near = [(c[1], (C[0] + c[0] + 0.5 - px) ** 2 + (C[2] + c[2] + 0.5 - pz) ** 2, c) for c in todo]
        near = [n for n in near if n[1] <= reach ** 2]
        if near:
            pick = min(near)[2]
            todo.remove(pick)
            B.go(t, [pick], 0.0, dur=0.3)
        t += step
    # what the walk could not get in time goes down where it ends
    B.go(t, near_first(todo), 0.02)
    yaw = {0: 0, 1: 1, 2: 2}                 # quarter turns: it looks where it walks (0 = south, 1 = west, 2 = north, 3 = east)
    keys = []
    for i, ((a, ax, az), (b, bx, bz)) in enumerate(zip(walk, walk[1:])):
        keys += [{"t": a + (0.22 if i else 0), "yaw": yaw[i], **({"ease": "inOut"} if i else {})}, {"t": b, "yaw": yaw[i]}]
        keys += [{"t": a, "at": [ax, 2, az]}, {"t": b, "ease": "linear", "at": [bx, 2, bz]}]
    keys += [{"t": s0, "walk": 1}, {"t": walk[-1][0] - 0.1, "walk": 1}, {"t": walk[-1][0] + 0.15, "walk": 0}]
    L.overlay("disc", s0, s1, center=[walk[0][1], 2, walk[0][2]], radius=reach, keys=[{"t": w[0], "ease": "linear", "center": [w[1], 2, w[2]]} for w in walk], fade=0.3)
    L.overlay("avatar", s0, s1, at=[walk[0][1], 2, walk[0][2]], yaw=0, keys=keys, fade=0.3)
    badge = dict(title="AUTO: ON", color="cyan", rect=[0.72, 0.03, 0.26, 0.085], fade=0.3)
    L.panel("badge", 1.2, s0 - 0.2, right="Assist  20/s", status="Placed #", count=0,
            keys=[{"t": 1.2, "count": 0}] + [{"t": round(t0 + gap * k + 0.12, 2), "ease": "step", "count": k + 1} for k in range(len(order))], **badge)
    L.panel("badge", s0 - 0.2, s1, right="Sweep  4/s", status="Building what is in reach", **badge)

    # the server warning
    L.panel("warning", 14.4, 19.4, title="Auto-placing on a server",
            text="Auto-placing may break this server's rules and can get you banned. Build Buddy can't know what this server allows. Check the rules or ask the staff first. You're responsible for how you use it.",
            buttons=["Keep it off", "Enable on this server"], focus=0, wait=3, lit=-1, states=[{"t": 18.2, "lit": 1}], rect=[0.14, 0.06, 0.72, 0.88], fade=0.35)
    L.cursor(16.9, ease="inOut", screen=[0.85, 0.85], alpha=0)
    L.cursor(17.3, ease="out", alpha=1)
    L.cursor(18.0, ease="inOut", panel=["warning", 1])
    L.click(18.2, hold=0.25)
    L.cursor(19.0, ease="inOut", alpha=0)
    L.clear("real", 20.2, anim="fade", dur=0.5, all=True)

    L.caption(0.0, s0 - 0.2, "In Build choose Place what I look at, then hold use on a ghost block: it goes down at once. Nothing else can be placed.", "1  Assist")
    L.caption(s0 - 0.2, 14.3, "Place everything in reach builds what is near you, lowest layer first, while you walk. Sped up here: four blocks a second in the game.", "2  Sweep")
    L.caption(14.3, dur, "On a server it asks first, and gives you three seconds to read the warning.", "3  Servers")
    L.chips(1.0, s0 - 0.2, [["Hold use", "Place what I look at"]], lit=[(0, t0, end)])
    return L


NAMES = {"calcite": "Calcite", "mangrove_stairs": "Mangrove stairs", "mangrove_slab": "Mangrove slab", "stripped_spruce_log": "Stripped spruce log", "stone_bricks": "Stone bricks",
         "bricks": "Bricks", "glass_pane": "Glass pane", "warped_door": "Warped door"}


def materials():
    dur = 16.5
    L = Lesson("materials", "What you still need", "Materials lists what the build needs, what you carry and what is left to get; click a row to see where it goes.", action="materials",
               tags=["materials", "list", "shopping", "inventory", "need", "have", "gold", "copy"], duration=dur, size=(9, 10, 9), frame=[0.0, 0.0, 0.39, 1.0])
    C = [1, 2, 1]
    yard(L, 9, 9, C)
    house(L, "ghost", C, mode="ghost")
    orbit(L, dur)
    need = {name: HOUSE.count(block) // (2 if block.endswith("_door") else 1) for block, name in NAMES.items()}
    order = sorted((n for n in need if n != "Glass pane"), key=lambda n: -need[n])[:5]   # the pane's item icon is an empty frame at this size
    rows = [[n, str(need[n]), "0", str(need[n])] for n in order]
    ix = {n: k for k, n in enumerate(order)}
    states = [{"t": 5.0, "hot": ix["Mangrove stairs"]}, {"t": 7.4, "hot": ix["Calcite"]}, {"t": 9.4, "hot": -1}]
    have = [list(r) for r in rows]
    for t, n in ((10.4, "Mangrove stairs"), (11.3, "Calcite"), (12.0, order[2]), (12.6, order[3])):
        have = [list(r) for r in have]
        have[ix[n]][2:] = [str(need[n]), "enough"]
        states.append({"t": t, "rows": have})
        L.sound(t, "wheel_tick", 0.6)
    states += [{"t": 14.6, "lit": 0}, {"t": 15.2, "lit": -1}, {"t": 16.2, "rows": rows}]
    L.panel("list", 0.5, 16.1, title="Materials  Cottage", header=["Material", "Need", "Have", "To get"], rows=rows, hot=-1, rect=[0.39, 0.04, 0.59, 0.92], buttons=["Copy list", "Save file"], lit=-1,
            states=states, fade=0.4)

    def glow(block, t0, t1):
        for ch, spec in L.palette.items():
            if spec.split("[")[0] == "minecraft:" + block:
                L.overlay("tint", t0, t1, group="ghost", key=ch, color="gold", alpha=0.62, pulse=True, fade=0.2)

    glow("mangrove_stairs", 5.1, 7.4)
    glow("calcite", 7.5, 9.4)
    L.cursor(0, screen=[0.36, 0.8], alpha=0)
    L.cursor(4.0, ease="out", alpha=1)
    L.cursor(4.8, ease="inOut", panel=["list", ix["Mangrove stairs"]])
    L.click(5.0)
    L.cursor(7.2, ease="inOut", panel=["list", ix["Calcite"]])
    L.click(7.4)
    L.cursor(13.6, ease="inOut", screen=[0.62, 0.8])
    L.cursor(14.4, ease="inOut", panel=["list", 100])
    L.click(14.6, hold=0.5)
    L.cursor(15.6, ease="inOut", alpha=0)

    L.caption(0.0, 4.4, "Materials counts what the build still needs and what you carry. The biggest shortage comes first.", "1  The list")
    L.caption(4.4, 9.8, "Click a row and the blocks that use it light up gold in the world.", "2  Where it goes")
    L.caption(9.8, 13.9, "As you gather blocks the list follows. Enough means you have them all.", "3  Gather")
    L.caption(13.9, dur, "Copy list or Save file takes the shopping list with you.", "4  Take it along")
    return L


def arrow_drag(L, dir, start, by, t0, grab, t1, end):
    """One arrow of a box: it appears at t0, is grabbed, moves by `by` until t1 and goes at `end`; the cursor holds its tip."""
    to = add(start, by)
    L.overlay("arrow", t0, end, at=start, dir=dir, len=1.9, fade=0.2,
              keys=[{"t": t0, "at": start, "hot": 0}, {"t": grab, "at": start, "hot": 1}, {"t": t1, "ease": "inOut", "at": to, "hot": 1}, {"t": min(end, t1 + 0.25), "hot": 0}])
    axis = "xyz".index(dir[1])
    tip = [0, 0, 0]
    tip[axis] = 1.0 if dir[0] == "+" else -1.0
    L.cursor(grab - 0.15, ease="inOut", at=add(start, tip))
    L.click(grab, hold=t1 - grab)
    L.cursor(t1, ease="inOut", at=add(to, tip))


def pick():
    dur = 21.0
    L = Lesson("pick", "Pick a build to save", "Click a build and a box fits itself round it; drag or scroll to change it, then save.", action="pick",
               tags=["save", "pick", "smart pick", "select", "box", "build", "name"], duration=dur, size=(12, 10, 11))
    C = [1, 2, 2]
    yard(L, 12, 11, C, keep=[(9, 1, 12, 5), (0, 10, 12, 11)])
    house(L, "cottage", C)
    tree = houses.Blocks(5, 7, 5)
    tree.fill(0, 4, 3, 4, 0, 4, "oak_leaves[persistent=false]")
    for x in (0, 4):
        for z in (0, 4):
            tree.set(x, 4, z, None)
    tree.fill(1, 3, 5, 5, 1, 3, "oak_leaves[persistent=false]")
    for x, z in ((1, 1), (3, 1), (1, 3), (3, 3)):
        tree.set(x, 5, z, None)
    tree.set(2, 6, 2, "oak_leaves[persistent=false]")
    tree.fill(2, 2, 0, 4, 2, 2, "oak_log[axis=y]")
    small = houses.Blocks(3, 7, 5)
    for (x, y, z), spec in tree.at.items():     # the west half of the crown would grow into the house
        if x >= 2:
            small.at[(x - 2, y, z)] = spec
    L.group("tree", small.layers(L), pos=[9, 2, 0])
    fence = houses.Blocks(3, 1, 1)
    for x in range(3):
        fence.set(x, 0, 0, f"spruce_fence[east={'true' if x < 2 else 'false'},west={'true' if x else 'false'}]")
    L.group("fence", fence.layers(L), pos=[7, 2, 10])
    orbit(L, dur, focus=[6, 4.6, 5.5])
    wall = [C[0] + 4.6, C[1] + 1.6, C[2] + 6.0]
    lo, hi = C, add(C, (W, H, D))
    L.cursor(0, screen=[0.80, 0.7], alpha=0)
    L.cursor(0.6, ease="out", alpha=1)
    L.cursor(2.3, ease="inOut", at=wall)
    L.click(2.7, hold=0.2)
    wide = add(hi, (1, 0, 0))
    L.overlay("box", 2.8, 14.6, from_=wall, to=wall, fade=0.15, keys=[
        {"t": 2.8, "from": add(wall, (-0.3, -0.3, -0.3)), "to": add(wall, (0.3, 0.3, 0.3))}, {"t": 3.7, "ease": "out", "from": lo, "to": hi},
        {"t": 9.6, "from": lo, "to": hi}, {"t": 10.6, "ease": "inOut", "from": lo, "to": wide}, {"t": 12.4, "from": lo, "to": wide}, {"t": 12.6, "ease": "out", "from": lo, "to": hi}])
    L.sound(3.6, "snap", 0.8)
    L.overlay("label", 3.9, 8.4, at=[C[0] + W / 2, C[1] + H + 0.9, C[2] + D / 2], text=SIZE, color="cyan", fade=0.3)
    # the east side of the box, dragged one block out; a notch of the wheel brings it back
    arrow_drag(L, "+x", [hi[0], C[1] + 4, C[2] + D / 2], (1, 0, 0), 9.0, 9.6, 10.6, 11.6)
    L.overlay("label", 10.1, 11.6, at=[C[0] + W / 2, C[1] + H + 0.9, C[2] + D / 2], text="+1 east", color="x", fade=0.15)
    L.cursor(12.2, ease="inOut", at=[C[0] + W, C[1] + 3, C[2] + 4])
    L.sound(12.4, "wheel_tick", 0.8)
    L.cursor(13.6, ease="inOut", screen=[0.85, 0.75])
    # saving
    L.panel("save", 14.4, 20.3, name="My cottage", typed=0, hot=0, tags="house, wood", rect=[0.38, 0.08, 0.58, 0.84],
            keys=[{"t": 15.2, "typed": 0}, {"t": 16.8, "ease": "linear", "typed": 10}, {"t": 18.1, "hot": 0}, {"t": 18.15, "hot": 1}, {"t": 18.6, "hot": 0}], fade=0.35)
    L.cursor(14.4, ease="inOut", screen=[0.85, 0.85])
    L.cursor(17.8, ease="inOut", panel=["save", 0])
    L.click(18.1, hold=0.3)
    L.cursor(19.0, ease="inOut", alpha=0)
    L.panel("badge", 18.5, 20.3, title="Saved", status="My cottage is in your Library", color="green", icon="check", rect=[0.02, 0.03, 0.26, 0.085], fade=0.2)

    L.caption(0.0, 3.9, "Open Save and choose Pick a build. Aim at the build and click once.", "1  Click it")
    L.caption(3.9, 8.8, "A box fits itself round the build, leaving out the tree, the fence and the lawn.", "2  The box")
    L.caption(8.8, 14.0, "Drag a side to change it, or scroll to grow the side you face.", "3  Adjust")
    L.caption(14.0, dur, "Right click to save. Give it a name and it goes into your Library.", "4  Save it")
    L.chips(0.4, 3.9, [["Click", "Fit a box round this build"], ["V", "Cancel"]], lit=[(0, 2.7, 3.2)])
    L.chips(8.8, 14.0, [["Drag", "Move the east side"], ["Scroll", "Grow / shrink the box"]], lit=[(0, 9.6, 10.8), (1, 12.3, 12.8)])
    L.chips(14.0, 15.4, [["Right click", "Save it..."]], lit=[(0, 14.1, 14.6)])
    return L


def box():
    dur = 17.0
    L = Lesson("box", "Select a box", "Click two corners, then drag the sides until the box holds your build; right click to save.", action="box",
               tags=["save", "box", "select", "corner", "area", "size"], duration=dur, size=(11, 10, 11), frame=[0.0, 0.12, 1.0, 1.0])
    C = [2, 2, 2]
    yard(L, 11, 11, C)
    house(L, "cottage", C)
    orbit(L, dur)
    c1, c2 = [1, 2, 9], [9, 2, 1]             # two corners the camera sees: the near left one and the far right one
    L.cursor(0, screen=[0.80, 0.7], alpha=0)
    L.cursor(0.5, ease="out", alpha=1)
    L.cursor(1.6, ease="inOut", at=add(c1, (0.5, 0, 0.5)))
    L.click(1.9)
    L.cursor(4.2, ease="inOut", at=add(c2, (0.5, 0, 0.5)))
    L.click(4.5)
    # after the first click the box follows the crosshair to the other corner; scroll raises its top, two sides are dragged in and scroll draws in the others
    steps = [(1.95, [1, 2, 9], [2, 3, 10], None), (2.4, [1, 2, 9], [2, 3, 10], None), (4.2, [1, 2, 1], [10, 3, 10], "inOut")]
    for k in range(7):
        t = 5.4 + 0.27 * k
        steps += [(t, [1, 2, 1], [10, 3 + k, 10], None), (t + 0.14, [1, 2, 1], [10, 4 + k, 10], "out")]
        L.sound(t, "wheel_tick", 0.7)
    steps += [(9.1, [1, 2, 1], [10, 10, 10], None), (9.9, [2, 2, 1], [10, 10, 10], "inOut"), (10.8, [2, 2, 1], [10, 10, 10], None), (11.6, [2, 2, 1], [10, 10, 9], "inOut"),
              (12.3, [2, 2, 1], [10, 10, 9], None), (12.45, [2, 2, 1], [9, 10, 9], "out"), (12.8, [2, 2, 1], [9, 10, 9], None), (12.95, [2, 2, 2], [9, 10, 9], "out")]
    for t in (12.3, 12.8):
        L.sound(t, "wheel_tick", 0.7)
    L.overlay("box", 1.95, 14.6, from_=[1, 2, 9], to=[2, 3, 10], fade=0.15, keys=[{"t": t, "from": f, "to": to, **({"ease": e} if e else {})} for t, f, to, e in steps])
    over = [C[0] + W / 2, C[1] + H + 0.9, C[2] + D / 2]
    L.overlay("label", 7.4, 8.6, at=over, text=f"{H} layers tall", color="cyan", fade=0.2)
    arrow_drag(L, "-x", [1, 6, 5.5], (1, 0, 0), 8.6, 9.1, 9.9, 10.3)
    arrow_drag(L, "+z", [5.5, 6, 10], (0, 0, -1), 10.3, 10.8, 11.6, 12.1)
    L.cursor(12.4, ease="inOut", alpha=0)
    L.overlay("label", 13.1, 14.6, at=over, text=SIZE, color="cyan", fade=0.2)
    L.panel("save", 14.7, 16.7, name="My cottage", typed=10, hot=0, tags="house, wood", rect=[0.38, 0.08, 0.58, 0.84], fade=0.3)

    L.caption(0.0, 2.9, "Open Save and choose Select a box. Click one corner.", "1  First corner")
    L.caption(2.9, 8.4, "Click the opposite corner. Scroll raises or lowers the box.", "2  Second corner")
    L.caption(8.4, 14.2, "Drag a side in, or scroll to shrink the side you face, until the box holds just your build.", "3  Fit it")
    L.caption(14.2, dur, "Right click to save it.", "4  Save")
    L.chips(0.4, 2.9, [["Click", "First corner"], ["V", "Cancel"]], lit=[(0, 1.9, 2.3)])
    L.chips(2.9, 8.4, [["Click", "Second corner"], ["Scroll", "Raise / lower it"]], lit=[(0, 4.5, 4.9), (1, 5.4, 7.2)])
    L.chips(8.4, 14.2, [["Drag", "Move this side"], ["Scroll", "Grow / shrink the box"]], lit=[(0, 9.1, 10.0), (0, 10.8, 11.7), (1, 12.3, 13.1)])
    L.chips(14.2, dur, [["Right click", "Save it..."]], lit=[(0, 14.4, 15.0)])
    return L


def paste():
    dur = 12.0
    L = Lesson("paste", "Paste into the world", "In creative, in a world you host, P puts the whole build in at once and Ctrl+Z takes it back.", action="paste",
               tags=["paste", "creative", "instant", "undo", "world"], duration=dur, size=(9, 10, 9))
    C = [1, 2, 1]
    yard(L, 9, 9, C)
    house(L, "ghost", C, mode="ghost", match=["real"])
    house(L, "real", C, start="empty")
    orbit(L, dur)
    cells = near_first(HOUSE.cells())
    B = Builder(L, "real")
    B.go(3.4, cells, 1.7 / len(cells))
    L.sound(3.4, "ui_press", 0.8)
    L.sound(5.5, "snap", 0.9)
    L.panel("bar", 3.2, 6.2, label="Pasting into the world", value=0, rect=[0.24, 0.03, 0.52, 0.12], keys=B.progress(len(cells), 0.1), fade=0.2)
    L.clear("real", 8.8, anim="fade", dur=0.3, stagger=0.9 / len(cells), order="given", cells=list(reversed(cells)))
    L.sound(8.8, "wheel_tick", 0.8)
    L.caption(0.0, 3.2, "In creative, in a world you host, aim the ghost where it should go and press P.", "1  Press P")
    L.caption(3.2, 7.9, "The whole build goes into the world at once, and the ghost steps aside.", "2  It is there")
    L.caption(7.9, dur, "Ctrl and Z puts everything back, the old blocks and chests too, and the ghost returns.", "3  Undo")
    L.chips(0.4, 4.2, [["P", "Paste it here"]], lit=[(0, 3.2, 3.8)])
    L.chips(7.9, dur, [["Ctrl+Z / Y", "Undo / Redo"]], lit=[(0, 8.7, 9.3)])
    return L


LESSONS = [place, edit, layers, build, auto, materials, pick, box, paste]
