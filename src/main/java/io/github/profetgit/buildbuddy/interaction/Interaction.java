package io.github.profetgit.buildbuddy.interaction;

import io.github.profetgit.buildbuddy.blueprint.Blueprint;
import io.github.profetgit.buildbuddy.ghost.GhostRenderer;
import io.github.profetgit.buildbuddy.placement.Orientation;
import io.github.profetgit.buildbuddy.placement.Placement;
import io.github.profetgit.buildbuddy.placement.PlacementStore;
import io.github.profetgit.buildbuddy.placement.Placements;
import io.github.profetgit.buildbuddy.placement.Placements.Mode;
import io.github.profetgit.buildbuddy.ui.Chips;
import io.github.profetgit.buildbuddy.ui.Settings;
import io.github.profetgit.buildbuddy.ui.Sfx;
import io.github.profetgit.buildbuddy.ui.Ui;
import io.github.profetgit.buildbuddy.verify.Counts;
import io.github.profetgit.buildbuddy.verify.Verifier;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Putting a blueprint in the world and adjusting it, with the mouse: while placing, the ghost follows the crosshair
 * (scroll turns it, shift+scroll lifts it, ctrl+scroll flips it, a click locks it); after the lock its handles appear
 * (drag an arrow to move, drag the ring to turn, click a flip arrow). Input comes in through mixins on the mouse and
 * attack/use handling; geometry is worked out once per frame from the camera, so hovering and dragging track the view
 * exactly, and everything snaps to whole blocks and quarter turns.
 */
public final class Interaction {
    private static final double PLACE_RANGE = 160;

    /** A grab in progress. */
    private static final class Drag {
        final Placement placement;
        final Handles.Handle handle;
        final BlockPos startOrigin;
        final Orientation startOrientation;
        final int startSx, startSz;
        boolean armed;
        // move
        Vec3 linePoint;
        Vec3 axis;
        double t0;
        int steps;
        // ring
        double ringY, cx, cz, prevAngle, total, startAngle;
        int turns;

        Drag(Placement p, Handles.Handle handle) {
            this.placement = p;
            this.handle = handle;
            this.startOrigin = p.origin;
            this.startOrientation = p.orientation;
            this.startSx = p.sizeX();
            this.startSz = p.sizeZ();
        }
    }

    /** Dev demo only: which modifier keys the scroll sees (1 = shift, 2 = ctrl) instead of the real ones; -1 = the real keys. */
    public static volatile int testModifiers = -1;

    /** Modifier bits of the last mouse press as the window reported them (InputConstants.MOD_SHIFT / MOD_CONTROL: SDL bits on 26.3, GLFW bits on 26.2), and when. */
    private static volatile int clickMods;
    private static volatile long clickNs;

    public static void noteClick(int modifiers) {
        clickMods = modifiers;
        clickNs = System.nanoTime();
    }

    /** Whether a modifier was held with the click that is being handled now: what the click itself carried, or the keyboard. */
    private static boolean recentClick(int mask) {
        return (clickMods & mask) != 0 && System.nanoTime() - clickNs < 250_000_000L;
    }

    /** Whether Shift is down now, by the keyboard or by what the last mouse press carried (for screens that take Shift+click). */
    public static boolean shiftDown(Minecraft mc) {
        return shift(mc);
    }

    static boolean shift(Minecraft mc) {
        return testModifiers >= 0 ? (testModifiers & 1) != 0 : mc.hasShiftDown() || recentClick(com.mojang.blaze3d.platform.InputConstants.MOD_SHIFT);
    }

    /** Whether Ctrl is down now, by the keyboard or by what the last mouse press carried (for screens that take Ctrl+click). */
    public static boolean ctrlDown(Minecraft mc) {
        return ctrl(mc);
    }

    static boolean ctrl(Minecraft mc) {
        return testModifiers >= 0 ? (testModifiers & 2) != 0 : mc.hasControlDown() || recentClick(com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL);
    }

    /** Blocks the placement has been lifted above the surface it aims at (shift+scroll). */
    public static int lift() {
        return lift;
    }

    private static int lift;
    private static double scrollAcc;
    private static boolean suppressAttack;
    private static Handles handles;
    private static Handles.Handle hover;
    private static Drag drag;

    /** Carrying the build by grabbing its body (see {@link Grab}): the placement, where it started, and the grab maths. */
    private static Grab grab;
    private static Placement grabbed;
    private static BlockPos grabOrigin;
    private static AABB grabBox;
    private static Vec3 eyePos = Vec3.ZERO, eyeLook = new Vec3(0, 0, -1);

    private Interaction() {
    }

    // ---- entry points from the mixins and the tick

    /** Shows the ghosts again if they were hidden: starting to use any tool means wanting to see them. */
    public static void reveal() {
        GhostRenderer.hidden = false;
    }

    /** Starts placing: the new placement follows the crosshair until it is locked with a click. */
    public static void startPlacing(String name, Blueprint blueprint, String ref) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        reveal();
        leaveTools();
        Placement p = new Placement(name, blueprint, ref, mc.level.dimension().identifier().toString(), mc.player.blockPosition(), Orientation.NONE);
        p.locked = false;
        p.opacity = Settings.get().opacity;
        lift = 0;
        scrollAcc = 0;
        aimReach = Double.NaN;
        before = Placements.active();
        Placements.add(p);
        Placements.setMode(Mode.PLACING);
        held = p;
    }

    /** The ghost that follows the crosshair, if any: whatever ends the placing, it does not stay behind (see {@link #tidy}). */
    private static @Nullable Placement held;
    /** The build being worked on when the placing began: it is the one again when the placing is cancelled. */
    private static @Nullable Placement before;

    /** Ends whatever tool is going on, quietly, before another one starts. */
    private static void leaveTools() {
        endDragSafely();
        Selecting.reset();
        Picking.reset();
        cancelPlacing();
    }

    /** Whether a scroll belongs to the mod (and should not change the hotbar). */
    public static boolean onScroll(double amount) {
        if (io.github.profetgit.buildbuddy.ponder.PonderRecorder.active) io.github.profetgit.buildbuddy.ponder.PonderRecorder.onScroll(amount);
        Minecraft mc = Minecraft.getInstance();
        Placement p = Placements.active();
        if (mc.gui.screen() != null || GhostRenderer.hidden) return false;
        if (Placements.mode() == Mode.SELECT) return Selecting.onScroll(amount);
        if (Placements.mode() == Mode.PICK) return Picking.onScroll(amount);
        if (Placements.mode() == Mode.LAYERS && p != null && p.locked) {
            scrollAcc += amount;
            int n = (int) scrollAcc;
            scrollAcc -= n;
            if (n != 0) layerScroll(mc, p, n);
            return true;
        }
        if (Placements.mode() == Mode.EDIT && p != null && p.locked) {
            // the wheel moves the build along the axis the player looks along; mid-drag it is not wanted, but must not change the hotbar either
            if (grab != null) {
                // while carrying the wheel lifts or lowers the build, a block a notch
                scrollAcc += amount;
                int n = (int) scrollAcc;
                scrollAcc -= n;
                if (n != 0 && grabbed != null && fits(mc, grabbed, grabbed.origin.getY() + n)) {
                    grab.lift(n);
                    Sfx.play(Sfx.SNAP, 1.0f + 0.04f * Math.min(12, Math.abs(grab.dy)));
                }
            } else if (drag == null) {
                editScroll(mc, p, amount);
            }
            return true;
        }
        if (Placements.mode() != Mode.PLACING || p == null || p.locked) return false;
        scrollAcc += amount;
        int steps = (int) scrollAcc;
        scrollAcc -= steps;
        if (steps == 0) return true;
        if (shift(mc)) {
            if (fits(mc, p, p.origin.getY() + steps)) lift += steps;
        } else if (ctrl(mc)) {
            Vec3 look = mc.player.getLookAngle();
            p.set(p.origin, p.orientation.flipped(Math.abs(look.x) > Math.abs(look.z) ? Direction.Axis.Z : Direction.Axis.X));
            Sfx.play(Sfx.PRESS, 1.2f);
        } else {
            for (int i = 0; i < Math.abs(steps); i++) p.set(p.origin, p.orientation.rotated(steps > 0 ? Rotation.CLOCKWISE_90 : Rotation.COUNTERCLOCKWISE_90));
            Sfx.play(Sfx.SNAP, 1.15f);
        }
        return true;
    }

    /** The attack button went down. @return true if the mod used it (so the game must not) */
    public static boolean onAttack() {
        // hidden ghosts and handles are not there to click
        if (GhostRenderer.hidden) return false;
        Placement p = Placements.active();
        if (Placements.mode() == Mode.SELECT) {
            Selecting.onAttack(Minecraft.getInstance());
            suppressAttack = true;
            return true;
        }
        if (Placements.mode() == Mode.PICK) {
            Picking.onAttack(Minecraft.getInstance());
            suppressAttack = true;
            return true;
        }
        if (Placements.mode() == Mode.LAYERS) {
            endLayers(Minecraft.getInstance(), false);
            suppressAttack = true;
            return true;
        }
        if (Placements.mode() == Mode.PLACING && p != null && !p.locked) {
            lock(p);
            suppressAttack = true;
            return true;
        }
        if (Placements.mode() == Mode.EDIT && p != null && hover != null && drag == null) {
            suppressAttack = true;
            Placements.remember(p);
            drag = new Drag(p, hover);
            return true;
        }
        if (Placements.mode() == Mode.EDIT && p != null && p.locked && hover == null && drag == null && grab == null && startGrab(Minecraft.getInstance(), p)) {
            suppressAttack = true;
            return true;
        }
        return false;
    }

    /** The visual box of a placement, where its body is drawn. */
    private static AABB bodyBox(Placement p) {
        double y = GhostRenderer.visualY(p);
        return new AABB(p.vx, y, p.vz, p.vx + p.sizeX(), y + p.sizeY(), p.vz + p.sizeZ());
    }

    /** Whether the crosshair is on the body of the build (its box), seen from the camera of this frame. */
    private static boolean onBody(Placement p) {
        AABB b = bodyBox(p);
        return !Double.isNaN(HandleMath.rayBox(eyePos.x, eyePos.y, eyePos.z, eyeLook.x, eyeLook.y, eyeLook.z, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ));
    }

    /** Picks the build up by the point under the crosshair: where the view enters its box, or, from inside it, the block looked at. */
    private static boolean startGrab(Minecraft mc, Placement p) {
        AABB b = bodyBox(p);
        double t = HandleMath.rayBox(eyePos.x, eyePos.y, eyePos.z, eyeLook.x, eyeLook.y, eyeLook.z, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
        if (Double.isNaN(t)) return false;
        Vec3 p0;
        if (t > 0) {
            p0 = eyePos.add(eyeLook.scale(t));
        } else {
            BlockHitResult hit = mc.level.clip(new ClipContext(eyePos, eyePos.add(eyeLook.scale(PLACE_RANGE)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
            p0 = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : eyePos.add(eyeLook.scale(6));
        }
        Placements.remember(p);
        grabbed = p;
        grabOrigin = p.origin;
        grabBox = b;
        grab = Grab.start(eyePos, eyeLook, p0, p.origin.getY());
        Sfx.play(Sfx.PRESS, 1.1f);
        return true;
    }

    private static void endGrab() {
        Grab g = grab;
        Placement p = grabbed;
        grab = null;
        grabbed = null;
        if (g == null) return;
        if (g.moved()) PlacementStore.markDirty();
        else Placements.forgetLast();
        if (p != null && g.moved()) Sfx.play(Sfx.LOCK, 1.0f);
    }

    /** Drops the carry and puts the build back where it was picked up (right click). */
    private static void cancelGrab(Minecraft mc) {
        Placement p = grabbed;
        BlockPos origin = grabOrigin;
        grab = null;
        grabbed = null;
        if (p != null && origin != null && Placements.all().contains(p)) {
            p.set(origin, p.orientation);
            PlacementStore.markDirty();
        }
        Placements.forgetLast();
        Sfx.play(Sfx.CLOSE, 1.1f);
        say(mc, "Put back where it was");
    }

    /** The spot, moved up or down as far as it takes for the whole build to be inside the world's height. */
    private static BlockPos inWorld(Minecraft mc, Placement p, BlockPos at) {
        return at.atY(Moves.clampY(at.getY(), p.sizeY(), mc.level.getMinY(), mc.level.getMaxY()));
    }

    /** Whether the build can stand at this height; says so when it cannot. */
    private static boolean fits(Minecraft mc, Placement p, int y) {
        int allowed = Moves.clampY(y, p.sizeY(), mc.level.getMinY(), mc.level.getMaxY());
        if (allowed == y) return true;
        Sfx.play(Sfx.ERROR, 0.6f);
        say(mc, y < allowed ? "That is the bottom of the world" : "That is as high as the world goes");
        return false;
    }

    /** One frame of carrying: the build follows the view, in whole blocks. */
    private static void updateGrab(Minecraft mc, Vec3 camera, Vec3 look) {
        Grab g = grab;
        Placement p = grabbed;
        // the placement went (an undo, a removal) while it was held: nothing left to carry
        if (p == null || !Placements.all().contains(p)) {
            grab = null;
            grabbed = null;
            return;
        }
        // the height changes only when the player says so (the scroll wheel): Shift is sneak and fly-down in the game, and must not lift the build
        g.update(camera, look, false);
        BlockPos target = grabOrigin.offset(g.dx, g.dy, g.dz);
        // never out of the world: the build keeps its whole height between the bottom and the top of it
        target = inWorld(mc, p, target);
        if (!target.equals(p.origin)) {
            p.set(target, p.orientation);
            Sfx.play(Sfx.SNAP, 1.0f + 0.03f * Math.min(12, Math.abs(g.dx) + Math.abs(g.dz) + Math.abs(g.dy)));
        }
        // where it was, and how far it has come
        double dist = camera.distanceTo(g.start);
        Handles.startedAt(grabBox, g.start.add(g.dx, g.dy, g.dz).add(0, 0.12 * dist + 0.9, 0), g.words(), Handles.labelScale(dist, 1.1, 0.1), 0xFFFFFFFF);
    }

    /**
     * Mirrors the build across the way the player looks (left and right as they see it): the M key, while a build is
     * being placed or edited and nothing is being dragged. The same flip as Ctrl+Shift+scroll, which is for those who prefer it.
     */
    private static void mirror(Minecraft mc) {
        Placement p = Placements.active();
        if (p == null || drag != null || grab != null) return;
        Mode mode = Placements.mode();
        boolean placing = mode == Mode.PLACING && !p.locked;
        if (!placing && !(mode == Mode.EDIT && p.locked && p.ready())) return;
        Vec3 look = mc.player.getLookAngle();
        if (!placing) Placements.remember(p);
        p.set(p.origin, p.orientation.flipped(Math.abs(look.x) > Math.abs(look.z) ? Direction.Axis.Z : Direction.Axis.X));
        if (!placing) PlacementStore.markDirty();
        Sfx.play(Sfx.PRESS, 1.2f);
        say(mc, "Mirrored");
    }

    /** The use button went down. */
    public static boolean onUse() {
        if (GhostRenderer.hidden) return false;
        // a right click while carrying puts the build back where it was picked up
        if (grab != null) {
            cancelGrab(Minecraft.getInstance());
            return true;
        }
        Placement p = Placements.active();
        if (Placements.mode() == Mode.SELECT) {
            Selecting.onUse(Minecraft.getInstance());
            return true;
        }
        if (Placements.mode() == Mode.PICK) {
            Picking.onUse(Minecraft.getInstance());
            return true;
        }
        if (Placements.mode() == Mode.LAYERS) {
            endLayers(Minecraft.getInstance(), true);
            return true;
        }
        if (Placements.mode() == Mode.PLACING && p != null && !p.locked) {
            lock(p);
            suppressAttack = true;
            return true;
        }
        if (Placements.mode() == Mode.EDIT && hover != null) return true;
        return io.github.profetgit.buildbuddy.auto.AutoBuilder.onUse(Minecraft.getInstance());
    }

    /** Whether holding the attack button should do nothing (it was used for a click or a drag, until it is let go). */
    public static boolean suppressHold() {
        return suppressAttack || drag != null || grab != null || !GhostRenderer.hidden && (Placements.mode() == Mode.PLACING || Placements.mode() == Mode.LAYERS || Placements.mode() == Mode.SELECT || Placements.mode() == Mode.PICK);
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        boolean screen = mc.gui.screen() != null;
        tidy(mc);
        // the press is read from the key's state, so that a tap and a hold can be told apart; the click count only
        // matters for a tap too short for the state to show
        boolean clicked = false;
        while (Keys.MAIN.consumeClick()) clicked = true;
        tickMainKey(mc, screen, clicked && testMainDown == null);
        while (Keys.TOGGLE.consumeClick()) {
            if (!screen) toggleGhosts(mc);
        }
        while (Keys.PASTE.consumeClick()) {
            if (!screen && !GhostRenderer.hidden) pasteKey(mc);
        }
        while (Keys.PICK.consumeClick()) {
            if (!screen && !GhostRenderer.hidden) pickKey(mc);
        }
        while (Keys.HELP.consumeClick()) {
            if (!screen) helpKey(mc);
        }
        while (Keys.MIRROR.consumeClick()) {
            if (!screen && !GhostRenderer.hidden) mirror(mc);
        }
        if (io.github.profetgit.buildbuddy.auto.AutoBuilder.on()) autoLast = io.github.profetgit.buildbuddy.auto.AutoBuilder.mode();
        while (Keys.AUTO.consumeClick()) {
            if (!screen && !GhostRenderer.hidden) autoKey(mc);
        }
        while (Keys.LAYER_UP.consumeClick()) {
            if (!screen && !GhostRenderer.hidden) layerKey(mc, true);
        }
        while (Keys.LAYER_DOWN.consumeClick()) {
            if (!screen && !GhostRenderer.hidden) layerKey(mc, false);
        }
        while (Keys.REMOVE.consumeClick()) {
            if (!screen && !GhostRenderer.hidden) askRemove(mc);
        }
        // Ctrl+Z undoes, Ctrl+Y and Ctrl+Shift+Z redo: the keys are rebindable, the Ctrl is not, so a stray tap does nothing
        while (Keys.UNDO.consumeClick()) {
            if (screen || GhostRenderer.hidden || !ctrl(mc)) continue;
            if (shift(mc)) redo(mc);
            else undo(mc);
        }
        while (Keys.REDO.consumeClick()) {
            if (screen || GhostRenderer.hidden || !ctrl(mc)) continue;
            redo(mc);
        }
        boolean down = mc.options.keyAttack.isDown();
        // a build that was removed or undone while it was held (or dragged) leaves nothing to carry
        if (grab != null && (grabbed == null || !Placements.all().contains(grabbed))) {
            grab = null;
            grabbed = null;
        }
        if (drag != null && (!down || screen)) endDrag();
        if (grab != null && (!down || screen)) endGrab();
        if (Selecting.dragging() && (!down || screen)) Selecting.endDrag();
        if (suppressAttack && !down) suppressAttack = false;
        Picking.tick(mc);
        finishedTick(mc);
        io.github.profetgit.buildbuddy.paste.Paste.tick(mc);
        io.github.profetgit.buildbuddy.auto.AutoBuilder.tick(mc);
        GhostRenderer.tickVerifiers(mc);
        PlacementStore.tick();
        io.github.profetgit.buildbuddy.ponder.PonderRecorder.tick(mc);
    }

    private static net.minecraft.client.multiplayer.@Nullable ClientLevel lastLevel;
    private static String lastDimension = "";

    private static String dimensionOf(Minecraft mc) {
        return mc.level.dimension().identifier().toString();
    }

    /** "the Nether" for minecraft:the_nether; the id's own words for a dimension of a mod. */
    public static String dimensionName(String id) {
        String path = id.substring(id.indexOf(':') + 1);
        return switch (path) {
            case "overworld" -> "the Overworld";
            case "the_nether" -> "the Nether";
            case "the_end" -> "the End";
            default -> path.replace('_', ' ').replace('/', ' ');
        };
    }

    /** Whether the placement belongs to the dimension the player is in. */
    public static boolean here(Minecraft mc, Placement p) {
        return mc.level != null && p.dimension.equals(dimensionOf(mc));
    }

    /**
     * Keeps the tools honest when something else happened to what they work on: a portal, a build hidden or taken away. A tool
     * never works on what is not there, no aimed ghost stays behind, and the only build around is the one being worked on.
     */
    private static void tidy(Minecraft mc) {
        String dimension = dimensionOf(mc);
        boolean moved = !dimension.equals(lastDimension) && !lastDimension.isEmpty(), other = mc.level != lastLevel;
        lastDimension = dimension;
        lastLevel = mc.level;
        // a box or a pick is made of the blocks of the world it began in
        if (moved && Placements.mode() == Mode.SELECT) Selecting.cancel(mc);
        if (other && Placements.mode() == Mode.PICK) Picking.cancel(mc);
        Placement p = Placements.active();
        if (Placements.mode() == Mode.PLACING && p != null && !p.locked) {
            if (!p.visible) {
                cancelPlacing();
                say(mc, "Placing cancelled");
            } else if (!p.dimension.equals(dimension)) {
                // a ghost still in the hand comes along through the portal
                p.dimension = dimension;
                aimReach = Double.NaN;
            }
        } else if ((Placements.mode() == Mode.EDIT || Placements.mode() == Mode.LAYERS) && p != null && (!p.visible || !here(mc, p))) {
            endDragSafely();
            Placements.setMode(Mode.IDLE);
            if (!here(mc, p)) say(mc, p.name + " stays in " + dimensionName(p.dimension));
        }
        if (held != null && (held.locked || Placements.mode() != Mode.PLACING || Placements.active() != held)) {
            if (!held.locked) Placements.remove(held);
            held = null;
        }
        if (Placements.active() == null && Placements.mode() == Mode.IDLE) {
            Placement only = null;
            for (Placement q : Placements.all()) {
                if (!q.locked || !q.visible || !here(mc, q)) continue;
                if (only != null) return;
                only = q;
            }
            if (only != null) Placements.select(only);
        }
    }

    /** Esc in the world. @return true when it ended a tool (or put back what was being moved), so the pause menu stays away */
    public static boolean onEscape(Minecraft mc) {
        if (mc.level == null || mc.player == null || GhostRenderer.hidden) return false;
        if (grab != null) {
            cancelGrab(mc);
            return true;
        }
        if (drag != null) {
            Drag d = drag;
            drag = null;
            d.placement.set(d.startOrigin, d.startOrientation);
            Placements.forgetLast();
            Sfx.play(Sfx.CLOSE, 1.1f);
            say(mc, "Put back where it was");
            return true;
        }
        if (Placements.mode() == Mode.SELECT) {
            Selecting.escape(mc);
            return true;
        }
        if (Placements.mode() == Mode.IDLE) return false;
        if (Placements.mode() == Mode.EDIT) Sfx.play(Sfx.CLOSE);
        onMainKey(mc);
        return true;
    }

    /** The help key: the lesson of the tool in use, and the list of all lessons when no tool is. */
    private static void helpKey(Minecraft mc) {
        String id = switch (Placements.mode()) {
            case PLACING -> "place";
            case EDIT -> "edit";
            case LAYERS -> "layers";
            case SELECT -> "box";
            case PICK -> "pick";
            case IDLE -> io.github.profetgit.buildbuddy.auto.AutoBuilder.on() ? "auto" : null;
        };
        if (id != null && io.github.profetgit.buildbuddy.ponder.Lessons.open(mc, id)) return;
        mc.gui.setScreen(new io.github.profetgit.buildbuddy.ponder.HelpScreen(null));
    }

    // ---- the tool key: tap to start or end editing, hold for the wheel

    /** Dev demo only: the tool key's state instead of the real one (null = the real key). */
    public static volatile Boolean testMainDown;
    private static boolean mainWasDown, mainOpened;
    private static long mainDownNs;

    private static boolean mainDown() {
        Boolean t = testMainDown;
        return t != null ? t : Keys.MAIN.isDown();
    }

    private static void tickMainKey(Minecraft mc, boolean screen, boolean tapped) {
        boolean down = mainDown();
        long now = System.nanoTime();
        if (tapped && !down && !mainWasDown) {
            if (!screen) onMainKey(mc);
            return;
        }
        if (down && !mainWasDown) {
            mainDownNs = now;
            mainOpened = false;
        }
        if (down && mainWasDown && !mainOpened && !screen && (now - mainDownNs) / 1_000_000L >= Settings.get().wheelHoldMs) {
            mainOpened = true;
            mc.gui.setScreen(new io.github.profetgit.buildbuddy.ui.WheelScreen());
        }
        if (!down && mainWasDown && !mainOpened && !screen) onMainKey(mc);
        mainWasDown = down;
    }

    /** Edit mode for the placement under the crosshair, or the active one. */
    public static boolean enterEdit(Minecraft mc) {
        // a ghost still in the hand is not one to edit
        if (Placements.mode() == Mode.PLACING) cancelPlacing();
        Placement p = editTarget(mc);
        return p != null && enterEdit(mc, p);
    }

    /** The placement under the crosshair, or the active one; null, with the reason said, when there is none to edit. */
    private static @Nullable Placement editTarget(Minecraft mc) {
        Placement p = aimedPlacement(mc);
        if (p == null) p = Placements.active();
        if (p != null && p.ready() && p.locked) return p;
        Sfx.play(Sfx.ERROR);
        say(mc, Placements.all().isEmpty() ? "Nothing to edit yet. Open the Library (hold V, pick Library) and click a blueprint to put it down."
            : p == null ? "Aim at the build you want to edit." : p.name + " cannot be edited: " + (p.status == Placement.Status.LOADING ? "it is still loading." : "its file cannot be read."));
        return null;
    }

    /** Edit mode for this placement: shown if it was hidden, and with word of where it is when the player is not near it. */
    public static boolean enterEdit(Minecraft mc, Placement p) {
        if (!p.ready() || !p.locked) return false;
        if (!here(mc, p)) {
            Sfx.play(Sfx.ERROR);
            say(mc, p.name + " is in " + dimensionName(p.dimension) + ". Go there to edit it.");
            return false;
        }
        reveal();
        leaveTools();
        if (!p.visible) {
            p.visible = true;
            PlacementStore.markDirty();
        }
        Placements.select(p);
        Placements.setMode(Mode.EDIT);
        Sfx.play(Sfx.OPEN);
        say(mc, "Editing " + p.name + whereabouts(mc, p));
        return true;
    }

    /** ", 240 blocks north" for a build that is a walk away, else nothing. */
    private static String whereabouts(Minecraft mc, Placement p) {
        AABB b = p.bounds();
        double x = Math.max(b.minX, Math.min(b.maxX, mc.player.getX())) - mc.player.getX(), z = Math.max(b.minZ, Math.min(b.maxZ, mc.player.getZ())) - mc.player.getZ();
        double away = Math.hypot(x, z);
        if (away < 48) return "";
        String ns = Math.abs(z) < 0.4 * away ? "" : z < 0 ? "north" : "south", ew = Math.abs(x) < 0.4 * away ? "" : x < 0 ? "west" : "east";
        return ", " + Math.round(away) + " blocks " + ns + ew + " of you";
    }

    /** The Layers tool: scroll moves a window of layers up and down the build. */
    public static boolean startLayers(Minecraft mc) {
        Placement p = Placements.active();
        if (p == null || !p.ready() || !p.locked) {
            Sfx.play(Sfx.ERROR);
            say(mc, "Place a blueprint first, then pick the Layers tool.");
            return false;
        }
        if (!p.layered()) {
            p.layerLo = p.layerHi = lowestUnfinishedLayer(p);
        }
        reveal();
        endDragSafely();
        Placements.setMode(Mode.LAYERS);
        scrollAcc = 0;
        PlacementStore.markDirty();
        Sfx.play(Sfx.OPEN);
        return true;
    }

    /** The lowest layer that still has something missing or wrong (the first one when nothing is known yet). */
    private static int lowestUnfinishedLayer(Placement p) {
        Verifier v = GhostRenderer.verifierOf(p);
        if (v != null) {
            for (int l = 0; l < v.height; l++) {
                if (v.layerCount(l, Verifier.MISSING) + v.layerCount(l, Verifier.WRONG) > 0) return l;
            }
        }
        return 0;
    }

    private static io.github.profetgit.buildbuddy.auto.AutoBuilder.Mode autoLast = io.github.profetgit.buildbuddy.auto.AutoBuilder.Mode.ASSIST;

    /** The auto-place key: off when on; when off, back on in the mode used last (the server rules still apply). */
    private static void autoKey(Minecraft mc) {
        if (io.github.profetgit.buildbuddy.auto.AutoBuilder.on()) io.github.profetgit.buildbuddy.auto.AutoBuilder.request(mc, io.github.profetgit.buildbuddy.auto.AutoBuilder.Mode.OFF);
        else io.github.profetgit.buildbuddy.auto.AutoBuilder.request(mc, autoLast);
    }

    /** Page Up and Page Down: the layer window moves one layer, the same state the Layers tool and /buildbuddy layer set. */
    private static void layerKey(Minecraft mc, boolean up) {
        Placement p = Placements.active();
        if (p == null || !p.ready() || !p.locked) {
            Sfx.play(Sfx.ERROR);
            say(mc, "Place a blueprint first");
            return;
        }
        int h = p.sizeY();
        int lo, hi;
        if (!p.layered()) {
            lo = hi = lowestUnfinishedLayer(p);
        } else {
            lo = Math.max(0, p.layerLo);
            hi = p.layerHi < 0 ? h - 1 : Math.min(h - 1, p.layerHi);
            if (up) {
                if (hi >= h - 1) {
                    lo = hi = -1;
                } else {
                    lo++;
                    hi++;
                }
            } else if (lo > 0) {
                lo--;
                hi--;
            }
        }
        if (lo != p.layerLo || hi != p.layerHi) {
            p.layerLo = lo;
            p.layerHi = hi;
            PlacementStore.markDirty();
            Sfx.play(Sfx.SNAP, 0.9f + 0.5f * Math.max(0, lo) / Math.max(1, h));
        }
        if (lo < 0) say(mc, "All " + h + " layers shown");
        else say(mc, (lo == hi ? "Layer " + (lo + 1) : "Layers " + (lo + 1) + "-" + (hi + 1)) + " of " + h);
    }

    static void endDragSafely() {
        endDrag();
        endGrab();
    }

    private static void endLayers(Minecraft mc, boolean showAll) {
        Placement p = Placements.active();
        if (showAll && p != null) {
            p.layerLo = p.layerHi = -1;
            PlacementStore.markDirty();
        }
        Placements.setMode(Mode.IDLE);
        Sfx.play(Sfx.CLOSE);
    }

    private static void layerScroll(Minecraft mc, Placement p, int steps) {
        int h = p.sizeY();
        int lo = Math.max(0, p.layerLo), hi = p.layerHi < 0 ? h - 1 : Math.min(h - 1, p.layerHi);
        if (shift(mc)) {
            hi = Math.max(lo, Math.min(h - 1, hi + steps));
        } else {
            int thick = hi - lo;
            lo = Math.max(0, Math.min(h - 1 - thick, lo + steps));
            hi = lo + thick;
        }
        if (lo != p.layerLo || hi != p.layerHi) {
            p.layerLo = lo;
            p.layerHi = hi;
            PlacementStore.markDirty();
            Sfx.play(Sfx.SNAP, 0.9f + 0.5f * lo / Math.max(1, h));
        }
    }

    /** Reverts the last change (a move, turn, flip or removal) and says what it was. */
    public static void undo(Minecraft mc) {
        if (Placements.mode() == Mode.SELECT && Selecting.ownsUndo()) {
            Selecting.undo(mc);
            return;
        }
        if (busyHands()) return;
        // the last thing the player did is taking this ghost in hand
        if (Placements.mode() == Mode.PLACING) {
            onMainKey(mc);
            return;
        }
        Placements.Change c = Placements.undo();
        report(mc, c, "undo", "Undid");
    }

    /** Something is held with the mouse button: history waits until it is let go. */
    private static boolean busyHands() {
        return drag != null || grab != null || Selecting.dragging();
    }

    /** Does again what the last undo reverted. */
    public static void redo(Minecraft mc) {
        if (Placements.mode() == Mode.SELECT && Selecting.ownsUndo()) {
            Selecting.redo(mc);
            return;
        }
        if (busyHands() || Placements.mode() == Mode.PLACING) return;
        Placements.Change c = Placements.redo();
        report(mc, c, "redo", "Redid");
    }

    private static void report(Minecraft mc, Placements.@Nullable Change c, String verb, String past) {
        if (c == null) {
            Sfx.play(Sfx.ERROR);
            say(mc, "Nothing to " + verb);
            return;
        }
        String what = switch (c.kind()) {
            case MOVE -> past + " the last move of " + c.placement().name;
            case RESTORE -> past.equals("Undid") ? "Brought back " + c.placement().name : "Put " + c.placement().name + " back";
            case DELETE -> "Removed " + c.placement().name + " again";
            case PASTE -> "Taking the paste of " + c.placement().name + " out of the world";
        };
        Sfx.play(Sfx.RELEASE, past.equals("Undid") ? 0.8f : 1.2f);
        say(mc, what);
    }

    /** The placement Delete or P is about: the one being edited, or the one the crosshair is on when nothing is being edited. */
    private static Placement targetOfKey(Minecraft mc) {
        return Placements.mode() == Mode.EDIT ? Placements.active() : Placements.mode() == Mode.IDLE ? aimedPlacement(mc) : null;
    }

    /** The Delete key: removes the placement it is about at once; Ctrl+Z brings it back. */
    private static void askRemove(Minecraft mc) {
        if (Placements.mode() == Mode.PLACING) {
            onMainKey(mc);
            return;
        }
        Placement p = targetOfKey(mc);
        if (p == null) return;
        endDragSafely();
        String name = p.name;
        Placements.removeUndoable(p);
        Sfx.play(Sfx.CLOSE, 0.8f);
        say(mc, "Removed " + name + ". Ctrl+Z brings it back.");
    }

    /**
     * The paste key (creative, in a world you host): while a ghost follows the crosshair it is put down where it is and pasted;
     * a placed ghost, the one being edited or the one the crosshair is on, is pasted. No menu and no question: the ghost goes once
     * the build is in the world, and Ctrl+Z takes the build out again and brings the ghost back.
     */
    private static void pasteKey(Minecraft mc) {
        Mode mode = Placements.mode();
        Placement p = Placements.active();
        if (mode == Mode.IDLE) {
            Placement aimed = aimedPlacement(mc);
            if (aimed != null) p = aimed;
        }
        if (p == null || !p.ready() || mode == Mode.SELECT || mode == Mode.PICK || mode == Mode.LAYERS) {
            say(mc, "Nothing to paste: pick a build in the Library and put it down first.");
            Sfx.play(Sfx.ERROR);
            return;
        }
        String why = io.github.profetgit.buildbuddy.paste.Paste.unavailable(mc);
        if (why.isEmpty() && !here(mc, p)) why = p.name + " is in " + dimensionName(p.dimension) + ". Go there to paste it.";
        if (why.isEmpty() && !p.visible) why = p.name + " is hidden. Show it first (hold V, Library, Placed).";
        if (!why.isEmpty()) {
            say(mc, why);
            Sfx.play(Sfx.ERROR);
            return;
        }
        if (mode == Mode.PLACING && !p.locked) lock(p);
        if (!p.locked) {
            say(mc, "Click to put the blueprint down first.");
            Sfx.play(Sfx.ERROR);
            return;
        }
        endDragSafely();
        Placements.select(p);
        Placement target = p;
        io.github.profetgit.buildbuddy.ponder.Lessons.firstUse(mc, "paste", () -> io.github.profetgit.buildbuddy.paste.Paste.pasteWhenReady(mc, target));
    }

    /** Whether the paste key does something now, for the hints: creative in a world you host. */
    private static boolean canPasteHere(Minecraft mc) {
        return io.github.profetgit.buildbuddy.paste.Paste.unavailable(mc).isEmpty();
    }

    /** Toggles the show-or-hide of every ghost. */
    public static void toggleGhosts(Minecraft mc) {
        GhostRenderer.hidden = !GhostRenderer.hidden;
        Sfx.play(GhostRenderer.hidden ? Sfx.CLOSE : Sfx.OPEN);
        say(mc, GhostRenderer.hidden ? "Ghosts hidden" : "Ghosts shown");
    }

    /** Forgets everything in progress (the world changed). */
    public static void reset() {
        Handles.forget();
        editSinceNs = 0;
        held = null;
        before = null;
        lastLevel = null;
        lastDimension = "";
        io.github.profetgit.buildbuddy.paste.Paste.reset();
        drag = null;
        grab = null;
        grabbed = null;
        hover = null;
        handles = null;
        suppressAttack = false;
        lift = 0;
        Selecting.reset();
        Picking.reset();
        io.github.profetgit.buildbuddy.auto.AutoBuilder.reset();
    }

    // ---- per frame

    /** Runs once per frame before the scene's features are submitted: aims, hovers, drags, and draws outlines and handles. */
    public static void frame(Minecraft mc, CameraRenderState cam) {
        if (mc.level == null || mc.player == null) return;
        Vec3 pos = cam.pos;
        Handles.camera.set(cam.orientation);
        Handles.cameraPos = cam.pos;
        Vector3f f = new Vector3f(0, 0, -1).rotate(cam.orientation);
        Vec3 look = new Vec3(f.x, f.y, f.z);
        eyePos = pos;
        eyeLook = look;
        Placement p = Placements.active();
        Mode mode = Placements.mode();
        hover = null;
        handles = null;
        // with the ghosts hidden nothing of the tools shows or answers: no handles, hints, outlines or markers
        if (GhostRenderer.hidden) return;

        if (mode == Mode.PLACING && (p == null || p.locked || !p.ready())) {
            if (p == null || p.locked) Placements.setMode(Mode.IDLE);
        } else if (mode == Mode.PLACING) {
            follow(mc, p, pos, look);
            if (canPasteHere(mc)) {
                chips(mc, new Chips.Chip("Scroll", "Turn"), new Chips.Chip("Shift+Scroll", "Up / down"), new Chips.Chip(Ui.keyName(Keys.MIRROR), "Mirror"),
                    new Chips.Chip("Click", "Lock in place"), new Chips.Chip(Ui.keyName(Keys.PASTE), "Paste it here"), new Chips.Chip(Ui.keyName(Keys.MAIN), "Cancel"), helpChip());
            } else {
                chips(mc, new Chips.Chip("Scroll", "Turn"), new Chips.Chip("Shift+Scroll", "Up / down"), new Chips.Chip(Ui.keyName(Keys.MIRROR), "Mirror"),
                    new Chips.Chip("Click", "Lock in place"), new Chips.Chip(Ui.keyName(Keys.MAIN), "Cancel"), helpChip());
            }
        } else if (mode == Mode.LAYERS) {
            if (p == null || !p.locked || !p.ready()) {
                Placements.setMode(Mode.IDLE);
            } else {
                chips(mc, new Chips.Chip("Scroll", "Move up / down"), new Chips.Chip("Shift+Scroll", "Thicker / thinner"), new Chips.Chip("Click", "Done"),
                    new Chips.Chip("Right click", "Show all layers"), layerKeysChip(), helpChip());
            }
        } else if (mode == Mode.SELECT) {
            Selecting.frame(mc, pos, look);
        } else if (mode == Mode.PICK) {
            Picking.frame(mc, pos, look);
        } else if (mode == Mode.EDIT) {
            if (p == null || !p.locked || !p.ready() || !GhostRenderer.drawn(p)) {
                if (p == null || !p.locked) Placements.setMode(Mode.IDLE);
            } else {
                edit(mc, p, pos, look);
            }
        }
        io.github.profetgit.buildbuddy.auto.AutoBuilder.frame(mc, mode == Mode.IDLE);
        if (mode == Mode.IDLE) GhostAim.frame(mc);
        outlines(mc, pos);
    }

    /** How far ahead (sideways) the ghost was last on ground the player looked at, and at which height; NaN = not yet. */
    private static double aimReach = Double.NaN;
    private static int aimY;

    /**
     * The ghost stands where the player looks. Grass, flowers and other things without a body do not catch the view, or the
     * build would jump to the player's feet. With nothing under the crosshair (the sky, land past the range) it keeps its
     * distance and stands on the ground over there: it never comes to the player by itself.
     */
    private static void follow(Minecraft mc, Placement p, Vec3 camera, Vec3 look) {
        BlockHitResult hit = solid(mc, camera, camera.add(look.scale(PLACE_RANGE)));
        BlockPos target;
        if (hit.getType() == HitResult.Type.BLOCK) {
            target = hit.getBlockPos().relative(hit.getDirection());
            aimReach = Math.hypot(target.getX() + 0.5 - camera.x, target.getZ() + 0.5 - camera.z);
            aimY = target.getY();
        } else {
            // never closer than where all of the build can be seen
            double reach = Math.max(Double.isNaN(aimReach) ? 0 : aimReach, 12 + Math.max(p.sizeX(), p.sizeZ()));
            double flat = Math.hypot(look.x, look.z);
            Vec3 ahead = flat > 1e-3 ? new Vec3(look.x / flat, 0, look.z / flat) : Vec3.directionFromRotation(0, mc.player.getYRot());
            double x = camera.x + ahead.x * reach, z = camera.z + ahead.z * reach;
            // the view passes over this spot through open air, so the ground is what is straight below it
            double y = flat > 1e-3 ? Math.min(mc.level.getMaxY() + 1, camera.y + look.y / flat * reach) : mc.level.getMaxY() + 1;
            BlockPos ground = groundBelow(mc, new Vec3(x, y, z));
            if (ground != null) aimY = ground.getY();
            else if (Double.isNaN(aimReach)) aimY = mc.player.blockPosition().getY();
            target = BlockPos.containing(x, aimY, z);
        }
        int[] xz = Moves.centerOn(target.getX(), target.getZ(), p.sizeX(), p.sizeZ());
        p.set(inWorld(mc, p, new BlockPos(xz[0], target.getY() + lift, xz[1])), p.orientation);
    }

    /** The first block with a body on the way. */
    private static BlockHitResult solid(Minecraft mc, Vec3 from, Vec3 to) {
        return mc.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
    }

    /** The cell on top of the ground under a point, through the crowns and trunks of trees; null where there is none. */
    private static BlockPos groundBelow(Minecraft mc, Vec3 from) {
        Vec3 at = from;
        for (int i = 0; i < 64 && at.y > mc.level.getMinY(); i++) {
            BlockHitResult hit = solid(mc, at, new Vec3(at.x, mc.level.getMinY(), at.z));
            if (hit.getType() != HitResult.Type.BLOCK) return null;
            BlockPos b = hit.getBlockPos();
            var state = mc.level.getBlockState(b);
            if (!state.is(net.minecraft.tags.BlockTags.LEAVES) && !state.is(net.minecraft.tags.BlockTags.LOGS)) return b.above();
            at = new Vec3(at.x, b.getY() - 0.001, at.z);
        }
        return null;
    }

    static Chips.Chip layerKeysChip() {
        return new Chips.Chip(Ui.keyName(Keys.LAYER_UP) + " / " + Ui.keyName(Keys.LAYER_DOWN), "Change layer", true);
    }

    /** The last row of every tool's hints: where the lesson for the tool is. */
    static Chips.Chip helpChip() {
        return new Chips.Chip(Ui.keyName(Keys.HELP), "How it works");
    }

    private static void edit(Minecraft mc, Placement p, Vec3 camera, Vec3 look) {
        double y = GhostRenderer.visualY(p);
        handles = new Handles(p.vx, y, p.vz, p.sizeX(), p.sizeY(), p.sizeZ(), camera, look);
        if (grab != null) {
            // carrying it: the mouse is busy, so no arrows and no ring; only where it came from and how far it has come
            handles = null;
            updateGrab(mc, camera, look);
            chips(mc, new Chips.Chip("Release", "Drop it here"), new Chips.Chip("Scroll", "Lift it up / down"), new Chips.Chip("Right click", "Put it back"));
            return;
        }
        if (drag != null) {
            updateDrag(mc, camera, look);
            hover = drag.handle;
            lastActionNs = System.nanoTime();
            chips(mc, new Chips.Chip("Release", "Drop it here"));
        } else {
            hover = handles.pick(camera, look);
            nudgeDir = scrollDirection(look);
            // one set of rows for the whole of Edit mode, so the chips do not rebuild as the crosshair moves: only the words of the
            // first two follow what is aimed at
            String first = hover == null ? (onBody(p) ? "Carry the build" : "Carry (aim at the build)")
                : hover.kind == Handles.Kind.MOVE ? (endOn(hover.to.subtract(hover.from).normalize(), look) ? "Step to the side to drag it" : "Move " + axisWords(hover.axis))
                : "Turn in quarter turns";
            // three rows to begin with; the rest of the keys come in when the player has been here a while without doing anything,
            // and tuck away again as soon as they act
            long now = System.nanoTime();
            if (editSinceNs == 0 || now - editFrameNs > 1_000_000_000L) editSinceNs = now;
            editFrameNs = now;
            if (now - gestureNs < GESTURE_NS || grab != null) lastActionNs = now;
            boolean all = now - Math.max(editSinceNs, lastActionNs) > REVEAL_NS;
            Chips.Chip dragChip = new Chips.Chip("Drag", first), turn = new Chips.Chip("Ctrl+Scroll", "Turn"), done = new Chips.Chip(Ui.keyName(Keys.MAIN), "Done");
            if (!all) {
                chips(mc, dragChip, turn, done, new Chips.Chip(Ui.keyName(Keys.HELP), "More help", true));
            } else {
                Chips.Chip push = new Chips.Chip("Scroll", "Push " + word(nudgeDir), true), mirror = new Chips.Chip(Ui.keyName(Keys.MIRROR), "Mirror", true),
                    undo = new Chips.Chip("Ctrl+" + Ui.keyName(Keys.UNDO) + " / " + Ui.keyName(Keys.REDO), "Undo / Redo", true),
                    remove = new Chips.Chip(Ui.keyName(Keys.REMOVE), "Remove", true), layers = layerKeysChip(), help = new Chips.Chip(Ui.keyName(Keys.HELP), "How it works", true);
                if (canPasteHere(mc)) chips(mc, dragChip, turn, push, mirror, new Chips.Chip(Ui.keyName(Keys.PASTE), "Paste it into the world", true), undo, remove, layers, done, help);
                else chips(mc, dragChip, turn, push, mirror, undo, remove, layers, done, help);
            }
        }
        handles.animate(hover, drag == null ? null : drag.handle, dt(), drag == null ? nudgeDir.getAxis() : null);
        handles.emit();
        if (drag != null && drag.armed) dragGuides(handles, p);
        if (drag == null) nudgeGuide(p, handles);
    }

    // ---- the scroll wheel in Edit mode: push along the axis the player looks along

    /** Blocks a scroll step moves with Shift held. */
    static final int NUDGE_FAST = 5;
    private static final long GESTURE_NS = 700_000_000L, SHOW_NS = 1_800_000_000L;
    private static Direction nudgeDir = Direction.NORTH;
    /** When Edit mode began, and when the player last did something in it (a grab or a scroll). */
    private static long editSinceNs, lastActionNs, editFrameNs;
    private static final long REVEAL_NS = 6_000_000_000L;
    private static Direction.Axis viewAxis = Direction.Axis.Z;
    private static Vec3 editLook = new Vec3(0, 0, -1);
    private static Placement gesturePlacement;
    private static int gestureKind;
    private static Direction gestureDir = Direction.NORTH;
    private static int gestureTotal;
    private static long gestureNs;
    private static AABB gestureStart;

    /**
     * Which way one scroll step pushes: along the axis the player looks along the most (never the arrow the mouse is on:
     * the arrows are for dragging), away from them (so looking north, scrolling up pushes the build north). The axis only changes when another one
     * clearly takes over, so it does not flicker at 45 degrees.
     */
    private static Direction scrollDirection(Vec3 look) {
        editLook = look;
        double[] c = {look.x, look.y, look.z};
        int cur = HandleMath.dominantAxis(look.x, look.y, look.z, viewAxis.ordinal());
        viewAxis = Direction.Axis.values()[cur];
        return Direction.fromAxisAndDirection(viewAxis, c[cur] >= 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
    }

    static String word(Direction d) {
        return switch (d) {
            case NORTH -> "north";
            case SOUTH -> "south";
            case EAST -> "east";
            case WEST -> "west";
            case UP -> "up";
            case DOWN -> "down";
        };
    }

    private static AABB boundsOf(Placement p) {
        return new AABB(p.origin.getX(), p.origin.getY(), p.origin.getZ(), p.origin.getX() + p.sizeX(), p.origin.getY() + p.sizeY(), p.origin.getZ() + p.sizeZ());
    }

    /**
     * Starts a new undo step, unless this is the same kind of scroll as a moment ago on the same placement: a run of
     * scroll steps is one thing to undo.
     * @return true when it is a new gesture
     */
    private static boolean gesture(Placement p, int kind, Direction.Axis axis) {
        long now = System.nanoTime();
        boolean fresh = gesturePlacement != p || gestureKind != kind || now - gestureNs > GESTURE_NS || kind == 1 && gestureDir.getAxis() != axis || kind == 3;
        gestureNs = now;
        if (fresh) {
            Placements.remember(p);
            gesturePlacement = p;
            gestureKind = kind;
        }
        return fresh;
    }

    private static void editScroll(Minecraft mc, Placement p, double amount) {
        scrollAcc += amount;
        int n = (int) scrollAcc;
        scrollAcc -= n;
        if (n == 0) return;
        boolean ctrl = ctrl(mc), shift = shift(mc);
        if (ctrl && shift) flipByScroll(mc, p);
        else if (ctrl) turnByScroll(mc, p, n);
        else nudge(mc, p, n * (shift ? NUDGE_FAST : 1));
    }

    /** Moves the placement {@code n} blocks along the scroll direction (negative n goes the other way). */
    private static void nudge(Minecraft mc, Placement p, int n) {
        Direction d = nudgeDir;
        if (d.getAxis() == Direction.Axis.Y) {
            int y = p.origin.getY(), to = y + d.getStepY() * n, allowed = Moves.clampY(to, p.sizeY(), mc.level.getMinY(), mc.level.getMaxY());
            if (allowed == y || Integer.signum(allowed - y) != Integer.signum(to - y)) {
                fits(mc, p, to);
                return;
            }
            n = (allowed - y) * d.getStepY();
        }
        if (gesture(p, 1, d.getAxis())) {
            gestureStart = boundsOf(p);
            gestureTotal = 0;
            gestureDir = d;
        }
        gestureTotal += d == gestureDir ? n : -n;
        p.set(p.origin.offset(d.getStepX() * n, d.getStepY() * n, d.getStepZ() * n), p.orientation);
        PlacementStore.markDirty();
        Sfx.play(Sfx.SNAP, 1.0f + 0.04f * Math.min(12, Math.abs(gestureTotal)));
        String where = "   now at " + p.origin.getX() + " " + p.origin.getY() + " " + p.origin.getZ();
        say(mc, gestureTotal == 0 ? "Back where it was" + where : "Moved " + Math.abs(gestureTotal) + " " + word(gestureTotal > 0 ? gestureDir : gestureDir.getOpposite()) + where);
    }

    private static void turnByScroll(Minecraft mc, Placement p, int n) {
        gesture(p, 2, null);
        Orientation o = p.orientation;
        for (int i = 0; i < Math.abs(n); i++) o = o.rotated(n > 0 ? Rotation.CLOCKWISE_90 : Rotation.COUNTERCLOCKWISE_90);
        Blueprint bp = p.blueprint;
        if (bp == null) return;
        int[] xz = Moves.keepCenter(p.origin.getX(), p.origin.getZ(), p.sizeX(), p.sizeZ(), o.sizeX(bp.sizeX, bp.sizeZ), o.sizeZ(bp.sizeX, bp.sizeZ));
        p.set(new BlockPos(xz[0], p.origin.getY(), xz[1]), o);
        PlacementStore.markDirty();
        Sfx.play(Sfx.SNAP, 1.25f);
        say(mc, "Turned " + (n > 0 ? "clockwise" : "anticlockwise") + " about its middle");
    }

    private static void flipByScroll(Minecraft mc, Placement p) {
        gesture(p, 3, null);
        p.set(p.origin, p.orientation.flipped(Math.abs(editLook.x) > Math.abs(editLook.z) ? Direction.Axis.Z : Direction.Axis.X));
        PlacementStore.markDirty();
        Sfx.play(Sfx.PRESS, 1.2f);
        say(mc, "Flipped");
    }

    /** For a moment after a scroll push: where the build was, and how far it has gone, by the arrow it went toward. */
    private static void nudgeGuide(Placement p, Handles h) {
        if (gesturePlacement != p || gestureKind != 1 || gestureStart == null || gestureTotal == 0) return;
        long since = System.nanoTime() - gestureNs;
        if (since > SHOW_NS) return;
        Direction shown = gestureTotal > 0 ? gestureDir : gestureDir.getOpposite();
        for (Handles.Handle a : h.handles) {
            if (a.kind != Handles.Kind.MOVE || a.dir != shown) continue;
            Vec3 tip = a.to;
            Handles.startedAt(gestureStart, tip.add(0, 0.12 * h.distance + 0.9, 0), (gestureTotal > 0 ? "+" : "") + gestureTotal + "  " + word(gestureDir), Handles.labelScale(h.distance, 1.1, 0.1), 0xFFFFFFFF);
            break;
        }
    }

    private static long lastFrameNs;

    /** Seconds since the previous frame, for the eased hover. */
    static double dt() {
        long now = System.nanoTime();
        double d = lastFrameNs == 0 ? 0.016 : Math.min(0.1, (now - lastFrameNs) / 1e9);
        lastFrameNs = now;
        return d;
    }

    /** What the drag in progress shows besides the handle itself: the travel line with block ticks, or the swept angle. */
    private static void dragGuides(Handles h, Placement p) {
        Drag d = drag;
        if (d.handle.kind == Handles.Kind.MOVE) {
            // the ticks run along the line the arrow is dragged on, by the arrow, where the player is looking
            Vec3 center = d.linePoint;
            AABB start = new AABB(d.startOrigin.getX(), d.startOrigin.getY(), d.startOrigin.getZ(), d.startOrigin.getX() + d.startSx, d.startOrigin.getY() + p.sizeY(), d.startOrigin.getZ() + d.startSz);
            Vec3 tip = d.handle.from.add(d.handle.to).scale(0.5);
            Handles.moveGuide(center, d.handle.axis, d.steps, d.handle.color, start, tip, h.distance);
        } else if (d.handle.kind == Handles.Kind.RING) {
            Handles.turnGuide(d.cx, d.ringY, d.cz, h.ring.radius(), d.startAngle, d.turns, h.distance);
        }
    }

    private static void updateDrag(Minecraft mc, Vec3 camera, Vec3 look) {
        Drag d = drag;
        Placement p = d.placement;
        if (d.handle.kind == Handles.Kind.MOVE) {
            if (!d.armed) {
                Direction dir = Direction.fromAxisAndDirection(d.handle.axis, Direction.AxisDirection.POSITIVE);
                d.axis = new Vec3(dir.getStepX(), dir.getStepY(), dir.getStepZ());
                // the line is the one through the arrow itself, not through the middle of the build: the arrow stands where the player
                // is, and a line a hundred blocks away would turn every pixel of mouse movement into blocks
                d.linePoint = d.handle.from;
            }
            // an arrow seen end-on cannot be dragged (the view runs along its line, so where it points is anyone's guess): the
            // grab waits, and the arrow says to step to the side
            if (endOn(d.axis, look)) return;
            double t = HandleMath.closestOnLine(camera.x, camera.y, camera.z, look.x, look.y, look.z,
                d.linePoint.x, d.linePoint.y, d.linePoint.z, d.axis.x, d.axis.y, d.axis.z);
            if (Double.isNaN(t)) return;
            if (!d.armed) {
                d.t0 = t;
                d.armed = true;
            }
            int steps = HandleMath.snap(t - d.t0);
            if (steps != d.steps) {
                d.steps = steps;
                p.set(inWorld(mc, p, d.startOrigin.offset((int) (d.axis.x * steps), (int) (d.axis.y * steps), (int) (d.axis.z * steps))), p.orientation);
                Sfx.play(Sfx.SNAP, 1.0f + 0.04f * Math.min(12, Math.abs(steps)));
            }
        } else {
            if (!d.armed) {
                // the angle is taken about the ring's own centre, fixed for the whole drag: the build's middle for a ring round
                // the build, the dial's centre for the dial of a build too big to ring
                Handles.Ring r = handles.ring;
                d.ringY = r.y();
                d.cx = r.cx();
                d.cz = r.cz();
            }
            double t = HandleMath.rayPlaneY(camera.y, look.y, d.ringY);
            if (Double.isNaN(t)) return;
            double angle = HandleMath.angle(camera.x + look.x * t, camera.z + look.z * t, d.cx, d.cz);
            if (!d.armed) {
                d.prevAngle = angle;
                d.startAngle = angle;
                d.armed = true;
            }
            d.total += HandleMath.angleDelta(d.prevAngle, angle);
            d.prevAngle = angle;
            int turns = HandleMath.quarterTurns(d.total);
            if (turns != d.turns) {
                d.turns = turns;
                Orientation o = d.startOrientation;
                for (int i = 0; i < Math.abs(turns); i++) o = o.rotated(turns > 0 ? Rotation.CLOCKWISE_90 : Rotation.COUNTERCLOCKWISE_90);
                Blueprint bp = p.blueprint;
                int nsx = o.sizeX(bp.sizeX, bp.sizeZ), nsz = o.sizeZ(bp.sizeX, bp.sizeZ);
                int[] xz = Moves.keepCenter(d.startOrigin.getX(), d.startOrigin.getZ(), d.startSx, d.startSz, nsx, nsz);
                p.set(new BlockPos(xz[0], d.startOrigin.getY(), xz[1]), o);
                Sfx.play(Sfx.SNAP, 1.25f);
            }
        }
    }

    /** Whether the view runs nearly along an axis (the angle between them under about 10 degrees). */
    static boolean endOn(Vec3 axis, Vec3 look) {
        return Math.abs(axis.x * look.x + axis.y * look.y + axis.z * look.z) > 0.985;
    }

    private static void endDrag() {
        Drag d = drag;
        drag = null;
        if (d != null && (d.steps != 0 || d.turns != 0)) PlacementStore.markDirty();
        else if (d != null) Placements.forgetLast();   // nothing moved: drop the snapshot taken at the grab
    }

    // ---- actions

    private static void lock(Placement p) {
        p.locked = true;
        p.settleStartNs = System.nanoTime();
        Placements.setMode(Mode.EDIT);
        PlacementStore.markDirty();
        Sfx.play(Sfx.LOCK);
        Minecraft mc = Minecraft.getInstance();
        say(mc, p.name + " placed. Drag the arrows to adjust it, V when done.");
    }

    static void cancelPlacing() {
        Placement p = Placements.active();
        if (Placements.mode() == Mode.PLACING && p != null && !p.locked) {
            Placements.remove(p);
            if (before != null && Placements.all().contains(before)) Placements.select(before);
        }
        before = null;
        Placements.setMode(Mode.IDLE);
    }

    private static final int FINISHED_TICKS = 40;
    /** Dev demo only: scenes that look at a finished build afterwards keep its ghost. */
    public static boolean keepFinished;
    private static @Nullable Placement finishing;
    private static int finishingTicks;

    /** A finished build's ghost goes away two seconds after the DONE moment, the undoable way (Ctrl+Z brings it back); a build that never had anything to do stays. */
    private static void finishedTick(Minecraft mc) {
        Placement p = Placements.active();
        io.github.profetgit.buildbuddy.verify.Verifier v = keepFinished || p == null || !p.locked || !p.ready() ? null : GhostRenderer.verifierOf(p);
        // blocks still to be removed keep the ghost: its marks say where they are
        if (v == null || !v.hadWork() || v.phase() != io.github.profetgit.buildbuddy.verify.Verifier.Phase.DONE || v.counts().extra() > 0) {
            finishing = null;
            return;
        }
        if (finishing != p) {
            finishing = p;
            finishingTicks = 0;
            return;
        }
        if (++finishingTicks < FINISHED_TICKS) return;
        finishing = null;
        endDragSafely();
        io.github.profetgit.buildbuddy.auto.AutoBuilder.stop(mc, "Build finished");
        Placements.removeUndoable(p);
        say(mc, "Finished " + p.name + ". Ctrl+Z brings the ghost back.");
    }

    /** The Smart Pick key: starts it as the Save panel's "Pick a build" does, and cancels it when it is already going. */
    private static void pickKey(Minecraft mc) {
        switch (Placements.mode()) {
            case PICK -> Picking.cancel(mc);
            case IDLE, EDIT, SELECT -> io.github.profetgit.buildbuddy.ponder.Lessons.firstUse(mc, "pick", () -> Picking.start(mc));
            default -> {
            }
        }
    }

    private static void onMainKey(Minecraft mc) {
        switch (Placements.mode()) {
            case PLACING -> {
                cancelPlacing();
                Sfx.play(Sfx.CLOSE);
                say(mc, "Placing cancelled");
            }
            case EDIT -> {
                endDragSafely();
                Placements.setMode(Mode.IDLE);
                say(mc, "Done editing");
            }
            case LAYERS -> endLayers(mc, false);
            case SELECT -> Selecting.cancel(mc);
            case PICK -> Picking.cancel(mc);
            case IDLE -> {
                Placement target = editTarget(mc);
                if (target != null) io.github.profetgit.buildbuddy.ponder.Lessons.firstUse(mc, "edit", () -> enterEdit(mc, target));
            }
        }
    }

    /** The drawn placement the crosshair points into, nearest first. */
    public static @Nullable Placement aimedPlacement(Minecraft mc) {
        Vec3 eye = mc.player.getEyePosition();
        Vec3 look = mc.player.getLookAngle();
        Placement best = null;
        double bestT = Double.POSITIVE_INFINITY;
        for (Placement p : Placements.all()) {
            if (!p.ready() || !p.locked || !p.visible || !GhostRenderer.drawn(p)) continue;
            AABB b = p.bounds();
            double t = HandleMath.rayBox(eye.x, eye.y, eye.z, look.x, look.y, look.z, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
            if (!Double.isNaN(t) && t < bestT) {
                bestT = t;
                best = p;
            }
        }
        return best;
    }

    // ---- drawing the outlines

    /** Whether the "next block" guide is on (see /buildbuddy next). */
    public static volatile boolean guide;
    private static long guideTarget = Verifier.NO_TARGET;
    private static long guideChanges = -1;
    private static Verifier guideFor;
    private static int guideFrames;

    private static void outlines(Minecraft mc, Vec3 camera) {
        Placement active = Placements.active();
        for (Placement p : Placements.all()) {
            if (!p.visible || !p.ready() || !GhostRenderer.drawn(p) || GhostRenderer.hidden) continue;
            boolean strong = p == active && (Placements.mode() != Mode.IDLE || p.locked);
            double y = GhostRenderer.visualY(p);
            AABB box = new AABB(p.vx, y, p.vz, p.vx + p.sizeX(), y + p.sizeY(), p.vz + p.sizeZ());
            Handles.outline(box, p.accent, strong, camera);
            if (p.layered()) {
                int lo = Math.max(0, p.layerLo), hi = p.layerHi < 0 ? p.sizeY() - 1 : Math.min(p.sizeY() - 1, p.layerHi);
                Handles.layerBorder(box, y + lo, y + hi + 1, p.accent, camera);
            }
            Vec3 c = box.getCenter();
            if (camera.distanceToSqr(c) < 96 * 96) {
                double dist = camera.distanceTo(c);
                double lift = 0.7 + 0.05 * dist;
                float nameScale = Handles.labelScale(dist, 0.8, 0.055);
                Handles.LabelSpot at = Handles.labelSpot(box, camera, nameScale, lift, strong && Placements.mode() == Mode.EDIT);
                nameScale *= at.k();
                Vec3 spot = at.pos();
                // the one being placed keeps its name in the picture; later the panel at the top says it
                if (strong && GhostRenderer.verifierOf(p) == null) spot = Handles.inView(spot, camera, box, p.name, nameScale);
                // while a material is lit up in it, that one's label has the place to itself
                boolean lit = p == active && CellHighlight.shown() > 0;
                if (Settings.get().showNames && !lit && !(mc.gui.screen() instanceof io.github.profetgit.buildbuddy.ui.WheelScreen)) Handles.label(spot, p.name, nameScale, 0xFFFFFFFF, p.accent);
                // the size, while nothing else says it: once the build is compared with the world the panel at the top does
                Verifier v = GhostRenderer.verifierOf(p);
                if (strong && v == null && !lit) {
                    float dimScale = Handles.labelScale(dist, 0.55, 0.036) * at.k();
                    String sizeText = p.sizeX() + " x " + p.sizeY() + " x " + p.sizeZ();
                    Handles.label(spot.add(0, -0.85 * nameScale, 0), sizeText, dimScale, 0xFFB8D8FF, 0x66FFFFFF);
                }
            }
        }
        if (guide) nextBlock(mc, camera, active);
        CellHighlight.emit(camera);
        ExtraHighlight.emit(camera);
    }


    /** Marks the nearest block still to do in the lowest unfinished layer, and says where it is. */
    private static void nextBlock(Minecraft mc, Vec3 camera, Placement active) {
        if (active == null || !active.locked) return;
        Verifier v = GhostRenderer.verifierOf(active);
        if (v == null) return;
        // looking for it costs a scan of one layer, so only when the build changed or after some frames
        if (v != guideFor || v.changes() != guideChanges || ++guideFrames > 30) {
            guideFor = v;
            guideChanges = v.changes();
            guideFrames = 0;
            guideTarget = v.nextTarget(camera.x, camera.y, camera.z, active.layerLo, active.layerHi);
        }
        if (guideTarget == Verifier.NO_TARGET) {
            int extra = v.counts().extra();
            hint(mc, extra > 0 ? String.format(java.util.Locale.ROOT, "Nothing left to build here. %,d to remove (magenta).", extra) : "Nothing left to build here.");
            return;
        }
        int x = BlockPos.getX(guideTarget), y = BlockPos.getY(guideTarget), z = BlockPos.getZ(guideTarget);
        net.minecraft.world.level.block.state.BlockState want = v.expectedAt(x, y, z);
        String name = want.getBlock().getName().getString();
        byte st = v.statusAt(x, y, z);
        double dist = camera.distanceTo(new Vec3(x + 0.5, y + 0.5, z + 0.5));
        Handles.nextMarker(new Vec3(x, y, z), (st == Verifier.WRONG ? "Replace with " : "Place ") + name, dist, System.nanoTime() / 1e9);
        net.minecraft.core.Vec3i d = new net.minecraft.core.Vec3i(x - mc.player.getBlockX(), y - mc.player.getBlockY(), z - mc.player.getBlockZ());
        hint(mc, "Next: " + name + ", " + offsetWords(d));
    }

    /** "6 east, 2 up, 3 north". */
    static String offsetWords(net.minecraft.core.Vec3i d) {
        StringBuilder sb = new StringBuilder();
        if (d.getX() != 0) sb.append(Math.abs(d.getX())).append(d.getX() > 0 ? " east" : " west");
        if (d.getY() != 0) sb.append(sb.length() > 0 ? ", " : "").append(Math.abs(d.getY())).append(d.getY() > 0 ? " up" : " down");
        if (d.getZ() != 0) sb.append(sb.length() > 0 ? ", " : "").append(Math.abs(d.getZ())).append(d.getZ() > 0 ? " south" : " north");
        return sb.length() == 0 ? "right here" : sb.toString();
    }

    public static long guideTarget() {
        return guideTarget;
    }

    // ---- small helpers

    public static void say(Minecraft mc, String text) {
        mc.gui.hud.setOverlayMessage(Component.literal(text), false);
    }

    private static void hint(Minecraft mc, String text) {
        say(mc, text);
    }

    private static String axisWords(Direction.Axis a) {
        return switch (a) {
            case X -> "east or west";
            case Y -> "up or down";
            case Z -> "north or south";
        };
    }

    private static String wordFor(Direction.Axis a, int steps) {
        return switch (a) {
            case X -> steps > 0 ? "east" : "west";
            case Y -> steps > 0 ? "up" : "down";
            case Z -> steps > 0 ? "south" : "north";
        };
    }

    /** Shows cursor chips; nothing at all when they are switched off. */
    static void chips(Minecraft mc, Chips.Chip... chips) {
        if (Settings.get().chips) Chips.show(chips);
    }

    /** Where a handle's tip is drawn this frame, for the demo to aim at ("move+x", "move-z", "ring", "flipx", "flipz"). */
    public static @Nullable Vec3 handleAnchor(String id) {
        Handles h = handles;
        if (h == null) return null;
        for (Handles.Handle handle : h.handles) {
            String name = switch (handle.kind) {
                case MOVE -> "move" + (handle.dir.getAxisDirection() == Direction.AxisDirection.POSITIVE ? "+" : "-") + handle.axis.getName();
                case RING -> "ring";
            };
            if (!name.equals(id)) continue;
            if (handle.kind == Handles.Kind.RING) {
                return new Vec3(h.ring.cx() + h.ring.radius(), h.ring.y(), h.ring.cz());
            }
            return handle.from.add(handle.to).scale(0.5);
        }
        return null;
    }

    /** Ring centre and radius as drawn, for the demo. */
    public static double @Nullable [] ringGeometry() {
        Handles h = handles;
        return h == null ? null : new double[]{h.ring.cx(), h.ring.y(), h.ring.cz(), h.ring.radius()};
    }

    public static boolean dragging() {
        return drag != null;
    }

    /** Whether the build is being carried (grabbed by its body), for the demo. */
    public static boolean grabbing() {
        return grab != null;
    }

    public static String hoverName() {
        Handles.Handle h = hover;
        return h == null ? "" : h.kind.name().toLowerCase(Locale.ROOT) + (h.axis != null ? h.axis.getName() : "");
    }
}
