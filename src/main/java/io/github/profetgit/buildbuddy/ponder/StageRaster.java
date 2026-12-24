package io.github.profetgit.buildbuddy.ponder;

import io.github.profetgit.buildbuddy.ui.BlockLook;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Draws a {@link Snapshot} of a lesson, in software, into an ARGB picture: the lesson's blocks (real textures through
 * {@link BlockLook}, so the player's resource pack shows), a ghost group translucent and tinted as the mod's ghost is, cells that
 * drop, swell or fade as they come and go, and the overlays (boxes, arrows, rings, markers, dimension lines, a player figure),
 * which are drawn into the same buffer so they hide behind blocks (or not) and are smoothed with the rest. The camera is
 * orthographic like the Save preview's. Text, the cursor and the mock panels are not here: the screen draws those over the
 * picture with the positions {@link #labels} and {@link Camera#project} give.
 *
 * <p>One instance draws one picture at a time and keeps its arrays between pictures, so a worker thread owns one.
 */
public final class StageRaster {
    /** Block states by their string, for the palette of a lesson: the game's looks in play, flat colours in tests. */
    public interface Looks {
        BlockLook.Look of(String spec);

        /** The 64 x 64 skin the little player wears, or null for flat colours (tests, no game). */
        default BlockLook.@Nullable Tex skin() {
            return null;
        }
    }

    /** The orthographic camera of a picture: the point of the world at the middle of the picture, and how large a block is. */
    public static final class Camera {
        private final double yaw, pitch, scale, ox, oy, fx, fy, fz, cy, sy, cp, sp;

        public Camera(double yaw, double pitch, double scale, double ox, double oy, double fx, double fy, double fz) {
            this.yaw = yaw;
            this.pitch = pitch;
            this.scale = scale;
            this.ox = ox;
            this.oy = oy;
            this.fx = fx;
            this.fy = fy;
            this.fz = fz;
            this.cy = Math.cos(yaw);
            this.sy = Math.sin(yaw);
            this.cp = Math.cos(pitch);
            this.sp = Math.sin(pitch);
        }

        public double yaw() {
            return yaw;
        }

        public double pitch() {
            return pitch;
        }

        /** Samples a block is across (the picture of a block's width in the screen is this times the cosine of its angle). */
        public double scale() {
            return scale;
        }

        /** Writes screen x, screen y (in samples from the top left) and depth (bigger is nearer). */
        public void project(double x, double y, double z, double[] out) {
            double qx = x - fx, qy = y - fy, qz = z - fz;
            double rx = qx * cy - qz * sy, rz = qx * sy + qz * cy;
            out[0] = ox + rx * scale;
            out[1] = oy - (qy * cp - rz * sp) * scale;
            out[2] = qy * sp + rz * cp;
        }

        public double[] project(double x, double y, double z) {
            double[] out = new double[3];
            project(x, y, z, out);
            return out;
        }

        /** Whether a surface with this normal (in the world) faces the camera. */
        public boolean faces(double nx, double ny, double nz) {
            return ny * sp + (nx * sy + nz * cy) * cp > 1e-9;
        }
    }

    /** A piece of text to put over the picture: where (samples), what, which colour (ARGB), how it hangs (0 centred, -1 to the left of the point, 1 to the right), and how visible. */
    public record TextMark(double x, double y, String text, int color, int anchor, double alpha, boolean boxed) {
    }

    // modes of a triangle
    private static final int BLEND = 1, OVER = 2, NOTEST = 4, FLAT = 16, LIT = 32, GHOST = 64, CAST = 128, GLOW = 256, UNSEEN = 512;
    // per triangle: 3 x (x, y, depth), 3 x (u, v), light, alpha, tint amount, 3 corner shades, 3 lamp lights, how much it faces the sun, how much it faces up
    private static final int STRIDE = 26;
    private static final int[][] N = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private static final int[][][] CORNERS = {
        {{1, 0, 0}, {1, 1, 0}, {1, 1, 1}, {1, 0, 1}},
        {{0, 0, 1}, {0, 1, 1}, {0, 1, 0}, {0, 0, 0}},
        {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}},
        {{0, 0, 1}, {0, 0, 0}, {1, 0, 0}, {1, 0, 1}},
        {{1, 0, 1}, {1, 1, 1}, {0, 1, 1}, {0, 0, 1}},
        {{0, 0, 0}, {0, 1, 0}, {1, 1, 0}, {1, 0, 0}},
    };
    /**
     * The sun, from the left and in front of the lesson's first view, whichever side of the stage that looks from: roofs are bright, the
     * left wall warm, the right wall in the cool shade. It stands still while the camera drifts.
     */
    private double[] sun = unit(-0.46, 0.68, 0.60), sunU = unit(0.60, 0, 0.46), sunV = cross(sun, sunU);
    private static final double[] SUN_RGB = {0.86, 0.72, 0.50}, SKY_RGB = {0.50, 0.57, 0.71}, EARTH_RGB = {0.40, 0.42, 0.50}, LAMP_RGB = {0.50, 0.30, 0.11};
    private static final int SHADOW = 1024;
    /** How dark a corner gets with none to four of the half blocks round it filled. */
    private static final float[] CORNER = {1f, 0.80f, 0.64f, 0.52f, 0.46f};

    private static double[] unit(double x, double y, double z) {
        double l = Math.sqrt(x * x + y * y + z * z);
        return new double[]{x / l, y / l, z / l};
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }
    /** Blocks drawn smaller than this many samples across are flat colour: the texture would only shimmer. */
    private static final double TEXTURE_FROM = 5.0;
    private static final int GHOST_MUL = 0xFFD8F0FF, GHOST_TINT = 0xFF4FB4F0, WHITE = 0xFFFFFFFF;

    public static final int BACKGROUND_TOP = 0xFF12355A, BACKGROUND_BOTTOM = 0xFF0A1F39, GRID = 0xFF3B7DB4;

    // triangle storage, reused between pictures
    private double[] tri = new double[STRIDE * 4096];
    private BlockLook.Tex[] tex = new BlockLook.Tex[4096];
    private int[] flat = new int[4096], tint = new int[4096], mul = new int[4096], mode = new int[4096];
    private int tris;

    private int w, h;
    private int[] px;
    private float[] depth;
    // the see-through layer (the ghost, or blocks that are fading): only its nearest face shows, so its inside never muddles it
    private int[] layer;
    private float[] layerDepth, layerAlpha;
    private final float[][] shadow = new float[2][];
    private final boolean[] casts = new boolean[2];
    private double shadowU, shadowV, shadowScale;
    private boolean hasGhost, hasFading;
    private final List<double[]> lamps = new ArrayList<>();
    private int[] octants = new int[0];
    private @Nullable Filled world;
    private final List<TextMark> marks = new ArrayList<>();
    private Camera cam;
    private double unit = 1;
    private Looks looks;
    private Scene scene;
    private BlockLook.Look[] lookCache = new BlockLook.Look[0];

    /**
     * The camera of a picture: the lesson's own framing (yaw, pitch, zoom, focus), kept honest: when a lesson stands on a slab
     * called "ground", the slab and the other groups at their places stay inside the picture (or the lesson's {@code frame}),
     * first by moving the picture a little and only if that is not enough by drawing it smaller. Nothing is ever zoomed in, except where a lesson asks for a close-up.
     */
    public static Camera camera(Scene s, Snapshot snap, int w, int h) {
        double radius = 0.5 * Math.sqrt((double) s.size[0] * s.size[0] + (double) s.size[1] * s.size[1] + (double) s.size[2] * s.size[2]);
        double scale = Math.min(w, h) * 0.92 / (2 * Math.max(1.0, radius)) * snap.zoom;
        double ox = w / 2.0, oy = h / 2.0;
        if (s.groups.stream().anyMatch(g -> g.id.equals("ground"))) {
            Camera base = new Camera(snap.yaw, snap.pitch, scale, ox, oy, snap.focus[0], snap.focus[1], snap.focus[2]);
            double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
            double[] p = new double[3];
            for (Scene.Group g : s.groups) {
                // everywhere the group stands during the lesson, so nothing it is moved to is cut off and the picture never breathes
                Track moves = g.keys.get("pos");
                for (int i = 0; i < (moves == null ? 1 : moves.keys()); i++) {
                    double[] at = moves == null ? g.pos : moves.values[i];
                    for (int k = 0; k < 8; k++) {
                        base.project(at[0] + (k & 1) * g.sx, at[1] + (k >> 1 & 1) * g.sy, at[2] + (k >> 2 & 1) * g.sz, p);
                        minX = Math.min(minX, p[0]);
                        maxX = Math.max(maxX, p[0]);
                        minY = Math.min(minY, p[1]);
                        maxY = Math.max(maxY, p[1]);
                    }
                }
            }
            double margin = 0.03;
            double rx0 = w * (s.frame[0] + margin), rx1 = w * (s.frame[2] - margin);
            double ry0 = h * (s.frame[1] + margin), ry1 = h * (s.frame[3] - margin);
            double k = Math.min(1.0, Math.min((rx1 - rx0) / Math.max(1e-6, maxX - minX), (ry1 - ry0) / Math.max(1e-6, maxY - minY)));
            // the bounds after drawing smaller about the picture's middle
            double bx0 = ox + (minX - ox) * k, bx1 = ox + (maxX - ox) * k, by0 = oy + (minY - oy) * k, by1 = oy + (maxY - oy) * k;
            double dx = bx0 < rx0 ? rx0 - bx0 : bx1 > rx1 ? rx1 - bx1 : 0, dy = by0 < ry0 ? ry0 - by0 : by1 > ry1 ? ry1 - by1 : 0;
            // a close-up leaves the fit behind: `close` goes from the whole stage (0) to the lesson's own zoom and focus (1)
            double far = 1 - Math.max(0, Math.min(1, snap.close));
            scale *= Math.pow(k, far);
            ox += dx * far;
            oy += dy * far;
        }
        return new Camera(snap.yaw, snap.pitch, scale, ox, oy, snap.focus[0], snap.focus[1], snap.focus[2]);
    }

    /** The text overlays (labels, dimension numbers) of the last picture, in samples. */
    public List<TextMark> labels() {
        return marks;
    }

    public Camera lastCamera() {
        return cam;
    }

    /**
     * Draws a snapshot.
     *
     * @param unit how many samples make one GUI unit: line widths and ticks follow it so they look the same at any resolution
     * @return the picture, {@code w * h} ARGB pixels
     */
    public int[] render(Scene scene, Snapshot snap, Looks looks, int w, int h, double unit) {
        this.scene = scene;
        this.looks = looks;
        this.w = w;
        this.h = h;
        this.unit = unit;
        if (px == null || px.length != w * h) {
            px = new int[w * h];
            depth = new float[w * h];
            layer = new int[w * h];
            layerDepth = new float[w * h];
            layerAlpha = new float[w * h];
        }
        marks.clear();
        tris = 0;
        cam = camera(scene, snap, w, h);
        int side = (int) Math.round((scene.camera.num("yaw", 0, Evaluator.DEFAULT_YAW) - Evaluator.DEFAULT_YAW) / (Math.PI / 2));
        double sc = Math.cos(side * Math.PI / 2), ss = Math.sin(side * Math.PI / 2);
        sun = unit(-0.46 * sc + 0.60 * ss, 0.68, 0.46 * ss + 0.60 * sc);
        sunU = unit(sun[2], 0, -sun[0]);
        sunV = cross(sun, sunU);
        if (lookCache.length != scene.palette.size() + 1) lookCache = new BlockLook.Look[scene.palette.size() + 1];
        else Arrays.fill(lookCache, null);
        octants = new int[scene.palette.size() + 1];
        for (int i = 1; i < octants.length; i++) octants[i] = look(i).cube() ? 0xFF : octants(scene.palette.get(i - 1));
        lamps.clear();
        for (Snapshot.GroupView gv : snap.groups) findLamps(gv);
        world = filledWorld(snap);
        int[][] tints = tintMasks(snap);
        for (int i = 0; i < snap.groups.size(); i++) emitGroup(snap.groups.get(i), snap, tints[i]);
        for (Snapshot.ItemView it : snap.overlays) emitOverlay(it, snap);
        if (!bare) for (double[] l : lamps) halo(l);
        hasGhost = hasFading = false;
        for (int i = 0; i < tris; i++) {
            if ((mode[i] & (BLEND | OVER)) != BLEND) continue;
            if ((mode[i] & GHOST) != 0) hasGhost = true;
            else hasFading = true;
        }
        shadows(snap);
        rasterAll();
        return px;
    }

    /**
     * A little picture of one group of a lesson, whole and solid whatever the lesson does with it, on nothing (alpha 0): the picture on
     * a card of the mock Library. {@code size * size} ARGB samples.
     */
    public int[] portrait(Scene from, Scene.Group g, Looks looks, int size) {
        Scene.Group whole = new Scene.Group("ground", Scene.Mode.SOLID, true, List.of(), g.sx, g.sy, g.sz, g.cell, new double[3], Scene.Keyed.EMPTY, new Scene.Ev[g.volume()][]);
        double[] mid = {g.sx / 2.0, g.sy / 2.0, g.sz / 2.0};
        Scene one = new Scene(from.id, "", "", "none", List.of(), 1, new int[]{g.sx, g.sy, g.sz}, mid, new double[]{0, 0, 1, 1}, from.palette, from.paletteKeys, List.of(whole), Scene.Keyed.EMPTY, List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
        Snapshot s = Evaluator.at(one, 0);
        bare = true;
        try {
            return render(one, new Snapshot(0, s.yaw, 0.48, 9, 0, mid, s.groups, s.overlays, s.panels, null, 0, 1, null, List.of()), looks, size, size, 1);
        } finally {
            bare = false;
        }
    }

    private boolean bare;

    // ---- the paper

    /** The ground slab's footprint and the height it stands at: minX, minZ, maxX, maxZ, y (the whole stage when a lesson has no group called "ground"). */
    private double[] footprint() {
        for (Scene.Group g : scene.groups) {
            if (g.id.equals("ground")) return new double[]{g.pos[0], g.pos[2], g.pos[0] + g.sx, g.pos[2] + g.sz, g.pos[1]};
        }
        return new double[]{0, 0, scene.size[0], scene.size[2], 0};
    }

    /**
     * Blueprint paper: a soft pool of light under the stage, the grid of the ground plane going on past the slab and fading out, and
     * the slab's shadow, soft and away from the sun. Worked out for every sample (the plane's x and z are straight lines along a row).
     */
    private void paper(int y0, int y1, double[] fp, boolean slab) {
        double sx = Math.sin(cam.yaw), cx = Math.cos(cam.yaw), up0 = (fp[4] - cam.fy);
        double sp = Math.max(0.05, cam.sp), px1 = cx / cam.scale, pz1 = -sx / cam.scale;
        double midX = (fp[0] + fp[2]) / 2, midZ = (fp[1] + fp[3]) / 2, halfX = (fp[2] - fp[0]) / 2, halfZ = (fp[3] - fp[1]) / 2;
        double[] mid = cam.project(midX, fp[4], midZ);
        double poolX = Math.max(halfX, halfZ) * 2.1 * cam.scale, poolY = poolX * 0.62;
        double lineHalf = Math.max(0.5, 0.45 * unit) / 2, reach = 7.5;
        double gx = Math.hypot(px1, sx / (cam.scale * sp)), gz = Math.hypot(pz1, cx / (cam.scale * sp));
        double shX = -sun[0] / sun[1] * 0.9, shZ = -sun[2] / sun[1] * 0.9;
        for (int y = y0; y < y1; y++) {
            int base = mix(BACKGROUND_TOP, BACKGROUND_BOTTOM, h <= 1 ? 0 : y / (double) (h - 1));
            double up = (cam.oy - (y + 0.5)) / cam.scale;
            double rz = (up0 * cam.cp - up) / sp;
            double wx = cam.fx + rz * sx + (0.5 - cam.ox) * px1, wz = cam.fz + rz * cx + (0.5 - cam.ox) * pz1;
            double qy = (y + 0.5 - mid[1]) / poolY;
            for (int x = 0, at = y * w; x < w; x++, at++, wx += px1, wz += pz1) {
                if (depth[at] != -Float.MAX_VALUE) continue; // a block stands in front of it
                double qx = (x + 0.5 - mid[0]) / poolX, q = qx * qx + qy * qy;
                double r = (base >> 16) & 255, g = (base >> 8) & 255, b = base & 255;
                if (q < 1) {
                    double k = (1 - q) * (1 - q);
                    r += 20 * k;
                    g += 46 * k;
                    b += 62 * k;
                }
                double dx = Math.abs(wx - midX) - halfX, dz = Math.abs(wz - midZ) - halfZ;
                double ox = Math.max(0, dx), oz = Math.max(0, dz), out = Math.sqrt(ox * ox + oz * oz);
                if (out < reach) {
                    double fade = 1 - out / reach;
                    double lx = Math.abs(wx - Math.rint(wx)) / gx, lz = Math.abs(wz - Math.rint(wz)) / gz;
                    double ink = Math.max(Math.max(0, Math.min(1, lineHalf + 0.5 - lx)), Math.max(0, Math.min(1, lineHalf + 0.5 - lz))) * 0.62 * fade * fade;
                    if (ink > 0.004) {
                        r += (((GRID >> 16) & 255) - r) * ink;
                        g += (((GRID >> 8) & 255) - g) * ink;
                        b += ((GRID & 255) - b) * ink;
                    }
                    if (slab) {
                        double ex = Math.abs(wx - midX - shX) - halfX, ez = Math.abs(wz - midZ - shZ) - halfZ;
                        double px0 = Math.max(0, ex), pz0 = Math.max(0, ez), d = Math.sqrt(px0 * px0 + pz0 * pz0) + Math.min(0, Math.max(ex, ez));
                        double dark = Math.max(0, Math.min(1, 0.62 - d / 1.7));
                        dark = dark * dark * (3 - 2 * dark) * 0.62;
                        r *= 1 - dark;
                        g *= 1 - dark;
                        b *= 1 - dark * 0.85;
                    }
                }
                // a grain finer than a colour step keeps the slow gradients from showing as bands
                double grain = ((x * 7 + y * 13 + (x ^ y) * 5 & 15) - 7.5) / 16.0;
                px[at] = 0xFF000000 | byteOf(r + grain) << 16 | byteOf(g + grain) << 8 | byteOf(b + grain);
            }
        }
    }

    private static int byteOf(double v) {
        return v <= 0 ? 0 : v >= 255 ? 255 : (int) (v + 0.5);
    }

    // ---- filled space, lamps and shadows

    /** Which half blocks (x + 2y + 4z) a slab or a stair fills; nothing for the thin things (panes, fences, plants), which darken no corner. */
    private static int octants(String spec) {
        String name = spec.contains("[") ? spec.substring(0, spec.indexOf('[')) : spec;
        boolean top = spec.contains("type=top") || spec.contains("half=top");
        int low = 0b00110011, high = 0b11001100;
        if (name.endsWith("_slab")) return spec.contains("type=double") ? 0xFF : top ? high : low;
        if (name.endsWith("dirt_path") || name.endsWith("farmland")) return 0xFF;
        if (!name.endsWith("_stairs")) return 0;
        int back = spec.contains("facing=south") ? 0b11110000 : spec.contains("facing=east") ? 0b10101010 : spec.contains("facing=west") ? 0b01010101 : 0b00001111;
        return top ? high | low & back : low | high & back;
    }

    /** Half blocks of space that are filled, for the shade in corners. A block that is on its way counts as it arrives. */
    private static final class Filled {
        final int nx, ny, nz;
        final double ox, oy, oz;
        final float[] v;

        Filled(double ox, double oy, double oz, int sx, int sy, int sz) {
            this.ox = ox;
            this.oy = oy;
            this.oz = oz;
            this.nx = sx * 2;
            this.ny = sy * 2;
            this.nz = sz * 2;
            this.v = new float[nx * ny * nz];
        }

        void block(int x, int y, int z, int octants, float amount) {
            for (int k = 0; k < 8; k++) {
                if ((octants >> k & 1) == 0) continue;
                int i = ((y * 2 + (k >> 1 & 1)) * nz + z * 2 + (k >> 2 & 1)) * nx + x * 2 + (k & 1);
                if (i >= 0 && i < v.length) v[i] = Math.max(v[i], amount);
            }
        }

        float at(double x, double y, double z) {
            int ix = (int) Math.floor((x - ox) * 2), iy = (int) Math.floor((y - oy) * 2), iz = (int) Math.floor((z - oz) * 2);
            return ix < 0 || iy < 0 || iz < 0 || ix >= nx || iy >= ny || iz >= nz ? 0 : v[(iy * nz + iz) * nx + ix];
        }

        /** The shade of a corner of a face: 1 in the open, darker the more of the four half blocks in front of it are filled. */
        double corner(double x, double y, double z, int axis, double sign) {
            float n = 0;
            for (int k = 0; k < 4; k++) {
                double a = (k & 1) == 0 ? -0.25 : 0.25, b = (k & 2) == 0 ? -0.25 : 0.25;
                n += axis == 0 ? at(x + sign * 0.25, y + a, z + b) : axis == 1 ? at(x + a, y + sign * 0.25, z + b) : at(x + a, y + b, z + sign * 0.25);
            }
            int i = Math.min(3, (int) n);
            return CORNER[i] + (CORNER[i + 1] - CORNER[i]) * (n - i);
        }
    }

    private static boolean onGrid(Snapshot.GroupView gv) {
        if (gv.turn != 0 || gv.scale != 1 || gv.mirror) return false;
        for (double v : gv.pos) if (Math.abs(v - Math.rint(v)) > 1e-6) return false;
        return true;
    }

    private void fillInto(Filled f, Snapshot.GroupView gv, int dx, int dy, int dz) {
        Scene.Group g = gv.group;
        for (int c = 0; c < g.volume(); c++) {
            if (gv.state[c] == Snapshot.ABSENT) continue;
            float p = gv.progress[c];
            float amount = switch (gv.anim[c]) {
                case Snapshot.DROP_IN -> Math.max(0, Math.min(1, (p - 0.4f) / 0.3f));
                case Snapshot.POP_IN, Snapshot.FADE_IN -> p;
                case Snapshot.FADE_OUT -> 1 - p;
                default -> 1f;
            };
            f.block(c % g.sx + dx, c / (g.sx * g.sz) + dy, (c / g.sx) % g.sz + dz, octants[g.cell[c]], amount);
        }
    }

    /** The filled space of every solid group that stands square on the grid, together: the house darkens the ground at its foot. */
    private @Nullable Filled filledWorld(Snapshot snap) {
        int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, hi = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (Snapshot.GroupView gv : snap.groups) {
            if (gv.group.mode == Scene.Mode.GHOST || !onGrid(gv)) continue;
            int[] size = {gv.group.sx, gv.group.sy, gv.group.sz};
            for (int a = 0; a < 3; a++) {
                lo[a] = Math.min(lo[a], (int) Math.rint(gv.pos[a]));
                hi[a] = Math.max(hi[a], (int) Math.rint(gv.pos[a]) + size[a]);
            }
        }
        if (lo[0] == Integer.MAX_VALUE) return null;
        Filled f = new Filled(lo[0], lo[1], lo[2], hi[0] - lo[0], hi[1] - lo[1], hi[2] - lo[2]);
        for (Snapshot.GroupView gv : snap.groups) {
            if (gv.group.mode == Scene.Mode.GHOST || !onGrid(gv)) continue;
            fillInto(f, gv, (int) Math.rint(gv.pos[0]) - lo[0], (int) Math.rint(gv.pos[1]) - lo[1], (int) Math.rint(gv.pos[2]) - lo[2]);
        }
        return f;
    }

    private static boolean shines(String spec) {
        return spec.contains("lantern") || spec.contains("torch") || spec.contains("shroomlight") || spec.contains("glowstone");
    }

    /** Lanterns that stand in the world: x, y, z, how bright. A ghost's lantern is only a picture of one. */
    private void findLamps(Snapshot.GroupView gv) {
        if (gv.group.mode == Scene.Mode.GHOST) return;
        Scene.Group g = gv.group;
        double[] p = new double[3];
        for (int c = 0; c < g.volume(); c++) {
            if (gv.state[c] == Snapshot.ABSENT || !shines(scene.palette.get(g.cell[c] - 1))) continue;
            boolean hangs = scene.palette.get(g.cell[c] - 1).contains("hanging=true");
            gv.toWorld(c % g.sx + 0.5, c / (g.sx * g.sz) + (hangs ? 0.30 : 0.24), (c / g.sx) % g.sz + 0.5, p);
            double q = gv.progress[c], on = gv.anim[c] == Snapshot.FADE_OUT ? 1 - q : gv.anim[c] == Snapshot.NO_ANIM ? 1 : Math.max(0, q * 2 - 1);
            lamps.add(new double[]{p[0], p[1], p[2], on * gv.alpha});
        }
    }

    /** The lamp light on a corner of a face, falling off over four blocks. */
    private double lampLight(double x, double y, double z, double nx, double ny, double nz) {
        double sum = 0;
        for (double[] l : lamps) {
            double dx = l[0] - x, dy = l[1] - y, dz = l[2] - z, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d > 3.6) continue;
            double k = 1 - d / 3.6, face = 0.55 + 0.45 * (nx * dx + ny * dy + nz * dz) / Math.max(0.2, d);
            sum += k * k * Math.max(0, face) * l[3];
        }
        return Math.min(1, sum);
    }

    /** The glow round a lantern: a disc of warm light in the air, brightest in the middle. */
    private void halo(double[] l) {
        double[] m = cam.project(l[0], l[1], l[2]);
        m[2] += 0.45;
        double r = 1.25 * cam.scale;
        double[] a = {m[0] - r, m[1] - r, m[2]}, b = {m[0] + r, m[1] - r, m[2]}, c = {m[0] + r, m[1] + r, m[2]}, d = {m[0] - r, m[1] + r, m[2]};
        double[] ua = {-1, -1}, ub = {1, -1}, uc = {1, 1}, ud = {-1, 1};
        addTri(a, b, c, ua, ub, uc, null, 0xFFFFB45A, 1, WHITE, 0, 0, 0.42 * l[3], OVER | BLEND | GLOW);
        addTri(a, c, d, ua, uc, ud, null, 0xFFFFB45A, 1, WHITE, 0, 0, 0.42 * l[3], OVER | BLEND | GLOW);
    }

    /** Draws the two shadow maps: what the solid things hide from the sun, and what the ghost would (a fainter shade on the ground under it). */
    private void shadows(Snapshot snap) {
        double radius = 1;
        double[] c = {0, 0, 0};
        double lx = Double.MAX_VALUE, ly = lx, lz = lx, hx = -lx, hy = -lx, hz = -lx;
        for (Snapshot.GroupView gv : snap.groups) {
            double pad = Math.max(0, Math.hypot(gv.group.sx, gv.group.sz) - Math.min(gv.group.sx, gv.group.sz)) / 2;
            if (gv.turn == Math.rint(gv.turn)) pad = Math.abs(gv.group.sx - gv.group.sz) / 2.0;
            lx = Math.min(lx, gv.pos[0] - pad);
            ly = Math.min(ly, gv.pos[1]);
            lz = Math.min(lz, gv.pos[2] - pad);
            hx = Math.max(hx, gv.pos[0] + gv.group.sx + pad);
            hy = Math.max(hy, gv.pos[1] + gv.group.sy + 1.5);
            hz = Math.max(hz, gv.pos[2] + gv.group.sz + pad);
        }
        if (lx <= hx) {
            c = new double[]{(lx + hx) / 2, (ly + hy) / 2, (lz + hz) / 2};
            radius = 0.5 * Math.sqrt((hx - lx) * (hx - lx) + (hy - ly) * (hy - ly) + (hz - lz) * (hz - lz)) + 0.1;
        }
        shadowScale = SHADOW / (2 * radius);
        shadowU = c[0] * sunU[0] + c[1] * sunU[1] + c[2] * sunU[2] - radius;
        shadowV = c[0] * sunV[0] + c[1] * sunV[1] + c[2] * sunV[2] - radius;
        casts[0] = casts[1] = false;
        for (int i = 0; i < tris; i++) if ((mode[i] & CAST) != 0) casts[(mode[i] & GHOST) != 0 ? 1 : 0] = true;
        for (int k = 0; k < 2; k++) if (casts[k] && shadow[k] == null) shadow[k] = new float[SHADOW * SHADOW];
        int strips = 8, rows = SHADOW / strips;
        java.util.stream.IntStream.range(0, 2 * strips).parallel().forEach(job -> {
            int k = job / strips, from = job % strips * rows;
            if (!casts[k]) return;
            Arrays.fill(shadow[k], from * SHADOW, (from + rows) * SHADOW, -Float.MAX_VALUE);
            double[] s = new double[9];
            for (int i = 0; i < tris; i++) if ((mode[i] & CAST) != 0 && ((mode[i] & GHOST) != 0 ? 1 : 0) == k) castTri(shadow[k], i, s, from, from + rows - 1);
        });
    }

    /** A triangle's corners as the sun sees them: across and down its map (texels) and how near the sun, for each corner. */
    private void sunSpace(int i, double[] out) {
        int o = i * STRIDE;
        for (int k = 0; k < 3; k++) {
            double rx = (tri[o + k * 3] - cam.ox) / cam.scale, up = (cam.oy - tri[o + k * 3 + 1]) / cam.scale, d = tri[o + k * 3 + 2];
            double qy = up * cam.cp + d * cam.sp, rz = -up * cam.sp + d * cam.cp;
            double x = cam.fx + rx * cam.cy + rz * cam.sy, y = cam.fy + qy, z = cam.fz - rx * cam.sy + rz * cam.cy;
            out[k * 3] = (x * sunU[0] + y * sunU[1] + z * sunU[2] - shadowU) * shadowScale;
            out[k * 3 + 1] = (x * sunV[0] + y * sunV[1] + z * sunV[2] - shadowV) * shadowScale;
            out[k * 3 + 2] = x * sun[0] + y * sun[1] + z * sun[2];
        }
    }

    private void castTri(float[] map, int i, double[] s, int from, int to) {
        sunSpace(i, s);
        int o = i * STRIDE;
        double area = (s[3] - s[0]) * (s[7] - s[1]) - (s[6] - s[0]) * (s[4] - s[1]);
        if (Math.abs(area) < 1e-9) return;
        double inv = 1 / area, alpha = tri[o + 16];
        BlockLook.Tex t = tex[i];
        int[] texels = t == null ? null : t.px();
        int x0 = Math.max(0, (int) Math.floor(Math.min(s[0], Math.min(s[3], s[6])))), x1 = Math.min(SHADOW - 1, (int) Math.ceil(Math.max(s[0], Math.max(s[3], s[6]))));
        int y0 = Math.max(from, (int) Math.floor(Math.min(s[1], Math.min(s[4], s[7])))), y1 = Math.min(to, (int) Math.ceil(Math.max(s[1], Math.max(s[4], s[7]))));
        if (y0 > y1) return;
        boolean sparse = (mode[i] & GHOST) == 0 && alpha < 0.995;
        for (int y = y0; y <= y1; y++) {
            double py = y + 0.5;
            for (int x = x0; x <= x1; x++) {
                double pxx = x + 0.5;
                double a0 = inv * ((s[3] - pxx) * (s[7] - py) - (s[6] - pxx) * (s[4] - py)), a1 = inv * ((s[6] - pxx) * (s[1] - py) - (s[0] - pxx) * (s[7] - py)), a2 = 1 - a0 - a1;
                if (a0 < -0.01 || a1 < -0.01 || a2 < -0.01) continue;
                // something fading in or out casts through a screen of dots, which the soft edge of the shadow blends to a fainter shade
                if (sparse && ((x * 5 + y * 3 & 7) + 0.5) / 8 > alpha) continue;
                if (texels != null) {
                    double u = a0 * tri[o + 9] + a1 * tri[o + 11] + a2 * tri[o + 13], v = a0 * tri[o + 10] + a1 * tri[o + 12] + a2 * tri[o + 14];
                    int tx = Math.max(0, Math.min(t.w() - 1, (int) (u * t.w()))), ty = Math.max(0, Math.min(t.h() - 1, (int) (v * t.h())));
                    if ((texels[ty * t.w() + tx] >>> 24) < 128) continue;
                }
                float l = (float) (a0 * s[2] + a1 * s[5] + a2 * s[8]);
                int at = y * SHADOW + x;
                if (l > map[at]) map[at] = l;
            }
        }
    }

    private static final double[][] TAPS = {{-0.94, -0.34}, {0.34, -0.94}, {0.94, 0.34}, {-0.34, 0.94}, {-0.50, 0.12}, {0.12, 0.50}, {0.50, -0.12}, {-0.12, -0.50}};

    /** How much of the sun is hidden at a place of the map (0 to 1): four looks round it, a different four for the neighbouring sample, so the edge is soft. */
    private double hidden(float[] map, double u, double v, double l, int turn, double spread) {
        int n = 0;
        for (int k = 0; k < 4; k++) {
            double[] t = TAPS[(k * 2 + turn) & 7];
            int x = (int) (u + t[0] * spread), y = (int) (v + t[1] * spread);
            if (x >= 0 && y >= 0 && x < SHADOW && y < SHADOW && map[y * SHADOW + x] > l) n++;
        }
        return n * 0.25;
    }

    // ---- groups

    private BlockLook.Look look(int paletteNumber) {
        BlockLook.Look l = lookCache[paletteNumber];
        if (l == null) lookCache[paletteNumber] = l = glazed(scene.palette.get(paletteNumber - 1), looks.of(scene.palette.get(paletteNumber - 1)));
        return l;
    }

    private static final int PANE = 0xFFB4DDF2, GLINT = 0xFFF2FBFF;

    /** Glass with the sky in it: at this size a pane that only draws its frame reads as a hole in the wall. */
    private static BlockLook.Look glazed(String spec, BlockLook.Look look) {
        if (!spec.contains("glass")) return look;
        java.util.IdentityHashMap<BlockLook.Tex, BlockLook.Tex> done = new java.util.IdentityHashMap<>();
        BlockLook.Tex[] face = look.face().clone();
        for (int i = 0; i < face.length; i++) if (face[i] != null) face[i] = done.computeIfAbsent(face[i], StageRaster::glaze);
        BlockLook.Quad[] model = look.model();
        if (model != null) {
            model = model.clone();
            for (int i = 0; i < model.length; i++) model[i] = new BlockLook.Quad(model[i].p(), model[i].uv(), done.computeIfAbsent(model[i].tex(), StageRaster::glaze), model[i].dir());
        }
        return new BlockLook.Look(face, model, look.translucent());
    }

    private static BlockLook.Tex glaze(BlockLook.Tex t) {
        if (t.px() == null) return t;
        int[] px = t.px().clone();
        for (int i = 0; i < px.length; i++) {
            if (px[i] >>> 24 >= 128) continue;
            int d = (i % t.w() + i / t.w()) * 16 / t.w() % 16;
            px[i] = d >= 9 && d <= 11 || d == 13 ? GLINT : PANE;
        }
        return new BlockLook.Tex(t.w(), t.h(), px, t.avg());
    }

    /** Per group, per cell: the colour a tint overlay lays over it (ARGB: the amount is in the alpha), or 0. */
    private int[][] tintMasks(Snapshot snap) {
        int[][] out = new int[snap.groups.size()][];
        for (int i = 0; i < out.length; i++) out[i] = new int[snap.groups.get(i).group.volume()];
        for (Snapshot.ItemView it : snap.overlays) {
            if (!it.type().equals("tint")) continue;
            String gid = it.str("group", "");
            for (int i = 0; i < out.length; i++) {
                Scene.Group g = snap.groups.get(i).group;
                if (!g.id.equals(gid)) continue;
                int color = color(it.str("color", "gold"));
                double amount = it.num("alpha", 0.5) * it.alpha;
                if (it.bool("pulse", false)) amount *= 0.65 + 0.35 * Math.sin(it.age() * 7);
                int a = (int) Math.max(0, Math.min(255, amount * 255));
                List<double[]> cells = it.props().points("cells");
                String keyName = it.str("key", "");
                if (!cells.isEmpty()) {
                    for (double[] c : cells) {
                        if (c.length != 3) continue;
                        int x = (int) c[0], y = (int) c[1], z = (int) c[2];
                        if (x < 0 || y < 0 || z < 0 || x >= g.sx || y >= g.sy || z >= g.sz) continue;
                        out[i][g.index(x, y, z)] = a << 24 | (color & 0xFFFFFF);
                    }
                } else {
                    for (int c = 0; c < g.volume(); c++) {
                        if (g.cell[c] == 0) continue;
                        if (!keyName.isEmpty() && !scene.paletteKeys.get(g.cell[c] - 1).equals(keyName)) continue;
                        out[i][c] = a << 24 | (color & 0xFFFFFF);
                    }
                }
            }
        }
        return out;
    }

    private void emitGroup(Snapshot.GroupView gv, Snapshot snap, int[] tintMask) {
        Scene.Group g = gv.group;
        boolean ghost = g.mode == Scene.Mode.GHOST;
        double ang = gv.angle(), c = Math.cos(ang), s = Math.sin(ang);
        double px0 = g.sx / 2.0, pz0 = g.sz / 2.0;
        double texFrom = TEXTURE_FROM;
        boolean textured = cam.scale() >= texFrom;
        int layer = g.sx * g.sz;
        double[] wv = new double[3];
        double[] sv = new double[3];
        double[][] corner = new double[4][3];
        double[][] cuv = new double[4][2];
        boolean square = onGrid(gv) && !ghost && world != null;
        Filled filled = square ? world : new Filled(0, 0, 0, g.sx, g.sy, g.sz);
        if (!square) fillInto(filled, gv, 0, 0, 0);
        double shiftX = square ? gv.pos[0] : 0, shiftY = square ? gv.pos[1] : 0, shiftZ = square ? gv.pos[2] : 0;
        double[] ao = new double[4], lamp = new double[4];
        for (int cellIndex = 0; cellIndex < g.volume(); cellIndex++) {
            byte st = gv.state[cellIndex];
            if (st == Snapshot.ABSENT) continue;
            int x = cellIndex % g.sx, z = (cellIndex / g.sx) % g.sz, y = cellIndex / layer;
            BlockLook.Look look = look(g.cell[cellIndex]);
            // how this one cell is arriving or going
            byte an = gv.anim[cellIndex];
            double p = gv.progress[cellIndex];
            double offY = 0, cs = 1, squash = 1, aMul = 1;
            if (an == Snapshot.DROP_IN) {
                // it swells out of nothing, falls faster and faster, lands, gives a little and stands
                double fall = Math.min(1, p / 0.62);
                offY = 1.5 * (1 - fall * fall);
                cs = Math.min(1, 0.35 + 0.65 * Math.min(1, p / 0.3));
                if (p > 0.62) squash = 1 - 0.13 * Math.sin(Math.PI * (p - 0.62) / 0.38);
            } else if (an == Snapshot.POP_IN) {
                cs = 0.55 + 0.45 * Ease.SPRING.apply(p);
            } else if (an == Snapshot.FADE_IN) {
                aMul = p;
            } else if (an == Snapshot.FADE_OUT) {
                aMul = 1 - p;
            }
            boolean wrong = st == Snapshot.WRONG;
            if (wrong) cs *= 1.012;
            double alpha = (ghost ? Scene.GHOST_OPACITY : 1.0) * gv.alpha * aMul;
            if (alpha <= 0.004) continue;
            boolean blend = ghost || alpha < 0.995;
            int m = (blend ? BLEND : 0) | (ghost ? GHOST : 0) | CAST;
            boolean shining = !ghost && shines(scene.palette.get(g.cell[cellIndex] - 1));
            boolean still = an == Snapshot.NO_ANIM || an == Snapshot.FADE_OUT;
            int tm = tintMask[cellIndex];
            int tintColor = wrong ? 0xFFFF4A4A : tm & 0xFFFFFF | 0xFF000000;
            double tintAmt = wrong ? 0.55 : (tm >>> 24) / 255.0;
            if (ghost && tintAmt <= 0) {
                tintColor = GHOST_TINT;
                tintAmt = 0.30;
            }
            int mulColor = ghost ? GHOST_MUL : WHITE;
            double cx = x + 0.5, cy = y + 0.5, cz = z + 0.5;
            if (look.cube()) {
                for (int d = 0; d < 6; d++) {
                    // hidden when a block of the same group stands against this side
                    int nx = x + N[d][0], ny = y + N[d][1], nz = z + N[d][2];
                    if (nx >= 0 && ny >= 0 && nz >= 0 && nx < g.sx && ny < g.sy && nz < g.sz) {
                        int ni = (ny * g.sz + nz) * g.sx + nx;
                        if (still && gv.state[ni] != Snapshot.ABSENT && look(g.cell[ni]).cube() && (ghost || !look(g.cell[ni]).translucent()) && gv.anim[ni] == an) continue;
                    }
                    // the side's normal in the world, for the front test and the light
                    double nwx = gv.mirror ? -N[d][0] : N[d][0], nwz = N[d][2];
                    double ex = nwx * c - nwz * s, ez = nwx * s + nwz * c;
                    double ey = N[d][1];
                    // a side that faces away is not seen, but the one below may still be what the sun hits
                    boolean seen = front(ex, ey, ez);
                    if (!seen && ex * sun[0] + ey * sun[1] + ez * sun[2] <= 0) continue;
                    for (int k = 0; k < 4; k++) {
                        int[] cc = CORNERS[d][k];
                        double lx = cx + (cc[0] - 0.5) * cs, ly = y + (cy - y + (cc[1] - 0.5) * cs) * squash + offY, lz = cz + (cc[2] - 0.5) * cs;
                        toWorld(gv, c, s, px0, pz0, lx, ly, lz, wv);
                        ao[k] = still ? filled.corner(shiftX + x + cc[0], shiftY + y + cc[1], shiftZ + z + cc[2], d / 2, d % 2 == 0 ? 1 : -1) : 1;
                        lamp[k] = lamps.isEmpty() ? 0 : lampLight(wv[0], wv[1], wv[2], ex, ey, ez);
                        cam.project(wv[0], wv[1], wv[2], sv);
                        corner[k][0] = sv[0];
                        corner[k][1] = sv[1];
                        corner[k][2] = sv[2];
                        cuv[k][0] = u(d, cc[0], cc[2]);
                        cuv[k][1] = v(d, cc[1], cc[2]);
                    }
                    BlockLook.Tex t = look.face()[d];
                    boolean useTex = textured && t.px() != null;
                    double light = useTex ? 1.0 : 0.95 + 0.05 * jitter(cellIndex);
                    litQuad(corner, cuv, useTex ? t : null, t.avg(), shining ? -1 : light, ex, ey, ez, ao, lamp, mulColor, tintColor, tintAmt, alpha, seen ? m : m | UNSEEN);
                }
            } else {
                BlockLook.Quad[] model = look.model();
                if (model == null) continue;
                boolean bulky = octants[g.cell[cellIndex]] != 0;
                for (BlockLook.Quad q : model) {
                    int dir = q.dir();
                    double nwx = gv.mirror ? -N[dir][0] : N[dir][0], nwz = N[dir][2];
                    double ex = nwx * c - nwz * s, ez = nwx * s + nwz * c, ey = N[dir][1];
                    boolean plant = leaning(q.p());
                    if (plant) {
                        // a plant's crossed leaves have no side: they take the light of the ground they stand on
                        ex = ez = 0;
                        ey = 1;
                    }
                    for (int k = 0; k < 4; k++) {
                        double lx = cx + (x + q.p()[k * 3] - cx) * cs, ly = y + (cy - y + (y + q.p()[k * 3 + 1] - cy) * cs) * squash + offY, lz = cz + (z + q.p()[k * 3 + 2] - cz) * cs;
                        toWorld(gv, c, s, px0, pz0, lx, ly, lz, wv);
                        ao[k] = still && bulky ? filled.corner(shiftX + x + q.p()[k * 3], shiftY + y + q.p()[k * 3 + 1], shiftZ + z + q.p()[k * 3 + 2], dir / 2, dir % 2 == 0 ? 1 : -1) : 1;
                        lamp[k] = lamps.isEmpty() ? 0 : lampLight(wv[0], wv[1], wv[2], ex, ey, ez);
                        cam.project(wv[0], wv[1], wv[2], sv);
                        corner[k][0] = sv[0];
                        corner[k][1] = sv[1];
                        corner[k][2] = sv[2];
                        cuv[k][0] = q.uv()[k * 2];
                        cuv[k][1] = q.uv()[k * 2 + 1];
                    }
                    boolean useTex = q.tex().px() != null;
                    litQuad(corner, cuv, useTex ? q.tex() : null, q.tex().avg(), shining ? -1 : plant ? 1.18 : 1, ex, ey, ez, ao, lamp, mulColor, tintColor, tintAmt, alpha, plant ? m & ~CAST : m);
                }
            }
        }
    }

    private static void toWorld(Snapshot.GroupView gv, double c, double s, double px, double pz, double lx, double ly, double lz, double[] out) {
        double rx = lx - px, rz = lz - pz;
        if (gv.mirror) rx = -rx;
        out[0] = gv.pos[0] + px + (rx * c - rz * s) * gv.scale;
        out[1] = gv.pos[1] + ly * gv.scale;
        out[2] = gv.pos[2] + pz + (rx * s + rz * c) * gv.scale;
    }

    private boolean front(double nx, double ny, double nz) {
        return cam.faces(nx, ny, nz);
    }

    /** Whether a model's quad stands at an angle to the grid (a flower, a tuft of grass). */
    private static boolean leaning(float[] p) {
        double ax = p[3] - p[0], ay = p[4] - p[1], az = p[5] - p[2], bx = p[6] - p[0], by = p[7] - p[1], bz = p[8] - p[2];
        double nx = Math.abs(ay * bz - az * by), nz = Math.abs(ax * by - ay * bx);
        return nx > 0.05 && nz > 0.05;
    }

    /** One number of light for the handles and rings, which stand outside the sun and the lamps. */
    private double shade(double nx, double ny, double nz) {
        return 0.50 + 0.52 * Math.max(0, nx * sun[0] + ny * sun[1] + nz * sun[2]);
    }

    private static double u(int d, double x, double z) {
        return switch (d) {
            case 0 -> 1 - z;
            case 1 -> z;
            case 2, 3 -> x;
            case 4 -> x;
            default -> 1 - x;
        };
    }

    private static double v(int d, double y, double z) {
        return switch (d) {
            case 2 -> z;
            case 3 -> 1 - z;
            default -> 1 - y;
        };
    }

    private static double jitter(int cell) {
        int hh = cell * 0x9E3779B1;
        hh ^= hh >>> 15;
        hh *= 0x85EBCA6B;
        hh ^= hh >>> 13;
        return (hh & 0xFFFF) / 65535.0;
    }

    // ---- triangles

    private void grow() {
        int n = tex.length * 2;
        tri = Arrays.copyOf(tri, n * STRIDE);
        tex = Arrays.copyOf(tex, n);
        flat = Arrays.copyOf(flat, n);
        tint = Arrays.copyOf(tint, n);
        mul = Arrays.copyOf(mul, n);
        mode = Arrays.copyOf(mode, n);
    }

    private void addTri(double[] a, double[] b, double[] c, double[] ua, double[] ub, double[] uc, BlockLook.@Nullable Tex t, int flatColor, double light, int mulColor, int tintColor, double tintAmt, double alpha, int m) {
        if (tris == tex.length) grow();
        int o = tris * STRIDE;
        tri[o] = a[0];
        tri[o + 1] = a[1];
        tri[o + 2] = a[2];
        tri[o + 3] = b[0];
        tri[o + 4] = b[1];
        tri[o + 5] = b[2];
        tri[o + 6] = c[0];
        tri[o + 7] = c[1];
        tri[o + 8] = c[2];
        if (ua != null) {
            tri[o + 9] = ua[0];
            tri[o + 10] = ua[1];
            tri[o + 11] = ub[0];
            tri[o + 12] = ub[1];
            tri[o + 13] = uc[0];
            tri[o + 14] = uc[1];
        }
        tri[o + 15] = light;
        tri[o + 16] = alpha;
        tri[o + 17] = tintAmt;
        tri[o + 18] = tri[o + 19] = tri[o + 20] = 1;
        tri[o + 21] = tri[o + 22] = tri[o + 23] = 0;
        tri[o + 24] = 0;
        tri[o + 25] = 0;
        tex[tris] = t;
        flat[tris] = flatColor;
        tint[tris] = tintColor;
        mul[tris] = mulColor;
        mode[tris] = m | (t == null ? FLAT : 0);
        tris++;
    }

    private void quad(double[][] q, double[][] uv, BlockLook.@Nullable Tex t, int flatColor, double light, int mulColor, int tintColor, double tintAmt, double alpha, int m) {
        addTri(q[0], q[1], q[2], uv[0], uv[1], uv[2], t, flatColor, light, mulColor, tintColor, tintAmt, alpha, m);
        addTri(q[0], q[2], q[3], uv[0], uv[2], uv[3], t, flatColor, light, mulColor, tintColor, tintAmt, alpha, m);
    }

    /**
     * A quad of a block in the light of the stage: the sun with its shadows, the sky, the shade of corners and the lamps near it. A
     * {@code light} below zero shines by itself (a lantern). Split along the diagonal that keeps a dark corner in its corner.
     */
    private void litQuad(double[][] q, double[][] uv, BlockLook.@Nullable Tex t, int flatColor, double light, double nx, double ny, double nz, double[] ao, double[] lamp,
                         int mulColor, int tintColor, double tintAmt, double alpha, int m) {
        int[] order = ao[0] + ao[2] >= ao[1] + ao[3] ? new int[]{0, 1, 2, 0, 2, 3} : new int[]{1, 2, 3, 1, 3, 0};
        double facing = Math.max(0, nx * sun[0] + ny * sun[1] + nz * sun[2]);
        for (int k = 0; k < 6; k += 3) {
            int a = order[k], b = order[k + 1], c = order[k + 2];
            int o = tris * STRIDE;
            addTri(q[a], q[b], q[c], uv[a], uv[b], uv[c], t, flatColor, light < 0 ? 1.12 : light, mulColor, tintColor, tintAmt, alpha, light < 0 ? m : m | LIT);
            tri[o + 18] = ao[a];
            tri[o + 19] = ao[b];
            tri[o + 20] = ao[c];
            tri[o + 21] = lamp[a];
            tri[o + 22] = lamp[b];
            tri[o + 23] = lamp[c];
            tri[o + 24] = facing;
            tri[o + 25] = ny;
        }
    }

    private static final double[] OPEN = {1, 1, 1, 1}, DARK = {0, 0, 0, 0};

    /** A flat colour triangle in screen space (samples) with depths, for overlays and lines. */
    private void flatTri(double[] a, double[] b, double[] c, int color, double alpha, int m) {
        addTri(a, b, c, null, null, null, null, color, 1.0, WHITE, 0, 0, alpha, m | OVER);
    }

    /** A line from a world point to another, in a colour, {@code width} GUI units thick. */
    private void line(double x0, double y0, double z0, double x1, double y1, double z1, int color, double width, double alpha, int m) {
        double[] a = cam.project(x0, y0, z0), b = cam.project(x1, y1, z1);
        double dx = b[0] - a[0], dy = b[1] - a[1];
        double len = Math.hypot(dx, dy);
        if (len < 1e-6) return;
        double hw = Math.max(0.5, width * unit) / 2;
        double nx = -dy / len * hw, ny = dx / len * hw;
        double[] p0 = {a[0] + nx, a[1] + ny, a[2]}, p1 = {a[0] - nx, a[1] - ny, a[2]}, p2 = {b[0] - nx, b[1] - ny, b[2]}, p3 = {b[0] + nx, b[1] + ny, b[2]};
        flatTri(p0, p1, p2, color, alpha, m | BLEND);
        flatTri(p0, p2, p3, color, alpha, m | BLEND);
    }

    // ---- rasterising

    private static final int OPAQUE = 0, LAYER_GHOST = 1, LAYER_FADING = 2, ON_TOP = 3;
    private static final int BANDS = Math.max(1, Math.min(48, Runtime.getRuntime().availableProcessors() * 2));

    /** The paper and the solid blocks, then the ghost as one clean layer, blocks that are fading as another, and the handles, lines and glows over it all. */
    private void rasterAll() {
        double[] fp = footprint();
        boolean slab = scene.group("ground") != null;
        nearestFirst();
        bands((y0, y1) -> {
            Arrays.fill(depth, y0 * w, y1 * w, -Float.MAX_VALUE);
            if (bare) Arrays.fill(px, y0 * w, y1 * w, 0);
            solid(y0, y1);
            if (!bare) paper(y0, y1, fp, slab);
        });
        if (hasGhost) layer(LAYER_GHOST);
        if (hasFading) layer(LAYER_FADING);
        bands((y0, y1) -> pass(ON_TOP, y0, y1));
    }

    /** The solid triangles, the nearest first, so what is behind them is never lit for nothing. */
    private long[] near = new long[0];
    private int solids;

    private void nearestFirst() {
        if (near.length < tris) near = new long[tris + 512];
        solids = 0;
        for (int i = 0; i < tris; i++) {
            int m = mode[i], o = i * STRIDE;
            if ((m & (UNSEEN | OVER | BLEND)) != 0) continue;
            double z = tri[o + 2] + tri[o + 5] + tri[o + 8];
            near[solids++] = (long) (Math.max(0, Math.min(1 << 30, (1000 - z) * 100_000))) << 32 | i;
        }
        Arrays.sort(near, 0, solids);
    }

    private void solid(int y0, int y1) {
        for (int k = 0; k < solids; k++) fill((int) near[k], y0, y1, OPAQUE);
    }

    private interface Band {
        void draw(int y0, int y1);
    }

    private void bands(Band b) {
        int n = Math.max(1, Math.min(BANDS, h / 24)), rows = (h + n - 1) / n;
        if (n == 1) b.draw(0, h);
        else java.util.stream.IntStream.range(0, n).parallel().forEach(i -> {
            if (i * rows < h) b.draw(i * rows, Math.min(h, (i + 1) * rows));
        });
    }

    private void pass(int which, int y0, int y1) {
        for (int i = 0; i < tris; i++) {
            int m = mode[i];
            if ((m & UNSEEN) != 0) continue;
            int is = (m & OVER) != 0 ? ON_TOP : (m & BLEND) == 0 ? OPAQUE : (m & GHOST) != 0 ? LAYER_GHOST : LAYER_FADING;
            if (is == which) fill(i, y0, y1, which);
        }
    }

    /** Draws a see-through layer by itself and lays its nearest faces over the picture; a ghost gets a bright rim along its outline and a fainter one where a part stands in front of another. */
    private void layer(int which) {
        bands((y0, y1) -> {
            Arrays.fill(layerDepth, y0 * w, y1 * w, -Float.MAX_VALUE);
            pass(which, y0, y1);
        });
        int k = which == LAYER_GHOST ? Math.max(1, (int) Math.round(unit * 0.4)) : 0;
        bands((y0, y1) -> {
            for (int y = y0; y < y1; y++) {
                for (int x = 0, at = y * w; x < w; x++, at++) {
                    float z = layerDepth[at];
                    if (z == -Float.MAX_VALUE) continue;
                    double a = layerAlpha[at];
                    px[at] = mixArgb(px[at], layer[at], a);
                    if (k == 0) continue;
                    double rim = Math.max(Math.max(rim(x - k, y, z), rim(x + k, y, z)), Math.max(rim(x, y - k, z), rim(x, y + k, z)));
                    if (rim > 0) px[at] = mixArgb(px[at], RIM, rim * Math.min(1, a / Scene.GHOST_OPACITY));
                }
            }
        });
    }

    private static final int RIM = 0xFFB4ECFF;

    private double rim(int x, int y, float z) {
        if (x < 0 || y < 0 || x >= w || y >= h) return 0;
        int at = y * w + x;
        float n = layerDepth[at];
        if (n == -Float.MAX_VALUE) return depth[at] > z + 0.05f ? 0 : 0.80;
        return n < z - 0.7f ? 0.34 : 0;
    }

    private void fill(int i, int y0, int y1, int pass) {
        int o = i * STRIDE;
        double x0 = tri[o], ya = tri[o + 1], z0 = tri[o + 2], x1 = tri[o + 3], yb = tri[o + 4], z1 = tri[o + 5], x2 = tri[o + 6], yc = tri[o + 7], z2 = tri[o + 8];
        double minY = Math.min(ya, Math.min(yb, yc)), maxY = Math.max(ya, Math.max(yb, yc));
        double minX = Math.min(x0, Math.min(x1, x2)), maxX = Math.max(x0, Math.max(x1, x2));
        int iy0 = Math.max(y0, (int) Math.floor(minY)), iy1 = Math.min(y1 - 1, (int) Math.ceil(maxY));
        int ixMin = Math.max(0, (int) Math.floor(minX)), ixMax = Math.min(w - 1, (int) Math.ceil(maxX));
        if (iy0 > iy1 || ixMin > ixMax) return;
        double area = (x1 - x0) * (yc - ya) - (x2 - x0) * (yb - ya);
        if (Math.abs(area) < 1e-9) return;
        double inv = 1.0 / area;
        double b0 = -inv * (yc - yb), b1 = -inv * (ya - yc), b2 = -b0 - b1;
        double u0 = tri[o + 9], v0 = tri[o + 10], u1 = tri[o + 11], v1 = tri[o + 12], u2 = tri[o + 13], v2 = tri[o + 14];
        double zx = b0 * z0 + b1 * z1 + b2 * z2, ux = b0 * u0 + b1 * u1 + b2 * u2, vx = b0 * v0 + b1 * v1 + b2 * v2;
        double light = tri[o + 15], alpha = tri[o + 16], tintAmt = tri[o + 17];
        int m = mode[i];
        BlockLook.Tex t = tex[i];
        int[] texels = t == null ? null : t.px();
        int tw = t == null ? 1 : t.w(), th = t == null ? 1 : t.h();
        int mc = mul[i], tc = tint[i];
        double mr = ((mc >> 16) & 255) / 255.0 * light, mg = ((mc >> 8) & 255) / 255.0 * light, mb = (mc & 255) / 255.0 * light;
        double keep = 1 - tintAmt, tr = ((tc >> 16) & 255) * tintAmt, tg = ((tc >> 8) & 255) * tintAmt, tb = (tc & 255) * tintAmt;
        int flatBase = flat[i];
        boolean test = (m & NOTEST) == 0, glow = (m & GLOW) != 0, litFace = (m & LIT) != 0;
        // the light of a block's face: the sky and earth it looks at, and the sun
        double c0 = tri[o + 18], c1 = tri[o + 19], c2 = tri[o + 20], l0 = tri[o + 21], l1 = tri[o + 22], l2 = tri[o + 23], facing = tri[o + 24], up = tri[o + 25] * 0.5 + 0.5;
        double ar = EARTH_RGB[0] + (SKY_RGB[0] - EARTH_RGB[0]) * up, ag = EARTH_RGB[1] + (SKY_RGB[1] - EARTH_RGB[1]) * up, ab = EARTH_RGB[2] + (SKY_RGB[2] - EARTH_RGB[2]) * up;
        double cx = b0 * c0 + b1 * c1 + b2 * c2, lx = b0 * l0 + b1 * l1 + b2 * l2;
        boolean lamplit = l0 + l1 + l2 > 1e-4;
        boolean shaded = litFace && facing > 0.01 && pass != LAYER_GHOST && (casts[0] || casts[1]);
        double[] s = null;
        double sux = 0, svx = 0, slx = 0;
        if (shaded) {
            s = new double[9];
            sunSpace(i, s);
            sux = b0 * s[0] + b1 * s[3] + b2 * s[6];
            svx = b0 * s[1] + b1 * s[4] + b2 * s[7];
            slx = b0 * s[2] + b1 * s[5] + b2 * s[8];
        }
        double bias = 0.035 + 0.05 * (1 - facing);
        final double eps = 0.02;
        for (int y = iy0; y <= iy1; y++) {
            double py = y + 0.5;
            double a0 = inv * (x1 * (yc - py) - x2 * (yb - py));
            double a1 = inv * (x2 * (ya - py) - x0 * (yc - py));
            double a2 = 1 - a0 - a1;
            double lo = ixMin + 0.5, hi = ixMax + 0.5;
            if (b0 > 1e-12) lo = Math.max(lo, (-eps - a0) / b0); else if (b0 < -1e-12) hi = Math.min(hi, (-eps - a0) / b0); else if (a0 < -eps) continue;
            if (b1 > 1e-12) lo = Math.max(lo, (-eps - a1) / b1); else if (b1 < -1e-12) hi = Math.min(hi, (-eps - a1) / b1); else if (a1 < -eps) continue;
            if (b2 > 1e-12) lo = Math.max(lo, (-eps - a2) / b2); else if (b2 < -1e-12) hi = Math.min(hi, (-eps - a2) / b2); else if (a2 < -eps) continue;
            int xs = Math.max(ixMin, (int) Math.ceil(lo - 0.5)), xe = Math.min(ixMax, (int) Math.floor(hi - 0.5));
            if (xs > xe) continue;
            double zRow = a0 * z0 + a1 * z1 + a2 * z2, uRow = a0 * u0 + a1 * u1 + a2 * u2, vRow = a0 * v0 + a1 * v1 + a2 * v2;
            double cRow = a0 * c0 + a1 * c1 + a2 * c2, lRow = a0 * l0 + a1 * l1 + a2 * l2;
            double suRow = 0, svRow = 0, slRow = 0;
            if (shaded) {
                suRow = a0 * s[0] + a1 * s[3] + a2 * s[6];
                svRow = a0 * s[1] + a1 * s[4] + a2 * s[7];
                slRow = a0 * s[2] + a1 * s[5] + a2 * s[8];
            }
            int at = y * w + xs;
            for (int x = xs; x <= xe; x++, at++) {
                double pxx = x + 0.5;
                float z = (float) (zRow + zx * pxx);
                if (test) {
                    // overlays may sit on a surface (a little give); blocks must be nearer than what is drawn
                    if (pass == ON_TOP ? z < depth[at] - 1e-3f : z <= depth[at]) continue;
                    if ((pass == LAYER_GHOST || pass == LAYER_FADING) && z <= layerDepth[at]) continue;
                }
                if (glow) {
                    double gu = uRow + ux * pxx, gv = vRow + vx * pxx, q = 1 - Math.sqrt(gu * gu + gv * gv);
                    if (q > 0) px[at] = addArgb(px[at], flatBase, alpha * q * q);
                    continue;
                }
                int texel;
                if (texels != null) {
                    double uu = uRow + ux * pxx, vv = vRow + vx * pxx;
                    uu = uu < 0 ? 0 : Math.min(0.9999, uu);
                    vv = vv < 0 ? 0 : Math.min(0.9999, vv);
                    texel = texels[(int) (vv * th) * tw + (int) (uu * tw)];
                    if ((texel >>> 24) < 128) continue;
                } else {
                    texel = flatBase;
                }
                double r = ((texel >> 16) & 255) * mr, g = ((texel >> 8) & 255) * mg, b = (texel & 255) * mb;
                if (litFace) {
                    double corner = Math.min(1, cRow + cx * pxx), day = facing;
                    if (shaded) {
                        double su = suRow + sux * pxx, sv = svRow + svx * pxx, sl = slRow + slx * pxx + bias;
                        int turn = (x & 1) ^ (y & 1);
                        double hide = casts[0] ? hidden(shadow[0], su, sv, sl, turn, 0.055 * shadowScale) : 0;
                        if (casts[1] && hide < 1) hide = Math.max(hide, 0.38 * hidden(shadow[1], su, sv, sl, turn, 0.12 * shadowScale));
                        day *= 1 - hide;
                    }
                    day *= 0.45 + 0.55 * corner;
                    double lr = ar * corner + SUN_RGB[0] * day, lg = ag * corner + SUN_RGB[1] * day, lb = ab * corner + SUN_RGB[2] * day;
                    if (lamplit) {
                        double k = Math.max(0, lRow + lx * pxx);
                        lr += LAMP_RGB[0] * k;
                        lg += LAMP_RGB[1] * k;
                        lb += LAMP_RGB[2] * k;
                    }
                    r *= lr;
                    g *= lg;
                    b *= lb;
                }
                if (tintAmt > 0.001) {
                    r = r * keep + tr;
                    g = g * keep + tg;
                    b = b * keep + tb;
                }
                int color = 0xFF000000 | (r >= 255 ? 255 : (int) r) << 16 | (g >= 255 ? 255 : (int) g) << 8 | (b >= 255 ? 255 : (int) b);
                if (pass == OPAQUE) {
                    px[at] = color;
                    depth[at] = z;
                } else if (pass == ON_TOP) {
                    px[at] = alpha >= 0.995 ? color : mixArgb(px[at], color, alpha);
                } else {
                    layer[at] = color;
                    layerDepth[at] = z;
                    layerAlpha[at] = (float) alpha;
                }
            }
        }
    }

    private static int addArgb(int dst, int src, double a) {
        int r = Math.min(255, ((dst >> 16) & 255) + (int) (((src >> 16) & 255) * a)), g = Math.min(255, ((dst >> 8) & 255) + (int) (((src >> 8) & 255) * a)), b = Math.min(255, (dst & 255) + (int) ((src & 255) * a));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static int lit(int texel, double light, int mc, int tc, double tintAmt) {
        double r = ((texel >> 16) & 255) * light * ((mc >> 16) & 255) / 255.0;
        double g = ((texel >> 8) & 255) * light * ((mc >> 8) & 255) / 255.0;
        double b = (texel & 255) * light * (mc & 255) / 255.0;
        if (tintAmt > 0.001) {
            r = r * (1 - tintAmt) + ((tc >> 16) & 255) * tintAmt;
            g = g * (1 - tintAmt) + ((tc >> 8) & 255) * tintAmt;
            b = b * (1 - tintAmt) + (tc & 255) * tintAmt;
        }
        return 0xFF000000 | (int) Math.min(255, r) << 16 | (int) Math.min(255, g) << 8 | (int) Math.min(255, b);
    }

    private static int mixArgb(int dst, int src, double a) {
        int r = (int) (((src >> 16) & 255) * a + ((dst >> 16) & 255) * (1 - a)), g = (int) (((src >> 8) & 255) * a + ((dst >> 8) & 255) * (1 - a)), b = (int) ((src & 255) * a + (dst & 255) * (1 - a));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    static int mix(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t), g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t), bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    // ---- overlays

    /** An overlay colour: a name from the mod's palette, or #RRGGBB. */
    public static int color(String s) {
        return switch (s) {
            case "x", "red" -> 0xFFFF6B6B;
            case "y", "green" -> 0xFF6BE58F;
            case "z", "blue" -> 0xFF6BB8FF;
            case "gold", "yellow" -> 0xFFFFD866;
            case "cyan" -> 0xFF7FE3FF;
            case "ring", "line" -> 0xFFE8F6FF;
            case "white" -> 0xFFFFFFFF;
            case "dim" -> 0xFF8BB6D8;
            case "ink" -> 0xFF0A1B30;
            default -> {
                if (s.startsWith("#") && s.length() == 7) {
                    try {
                        yield 0xFF000000 | Integer.parseInt(s.substring(1), 16);
                    } catch (NumberFormatException e) {
                        yield 0xFFFFFFFF;
                    }
                }
                yield 0xFFFFFFFF;
            }
        };
    }

    private void emitOverlay(Snapshot.ItemView it, Snapshot snap) {
        double a = it.alpha;
        switch (it.type()) {
            case "box" -> box(it, a);
            case "arrow" -> arrow(it, a);
            case "disc" -> disc(it, a);
            case "ring" -> ring(it, a);
            case "marker" -> marker(it, a);
            case "dim" -> dim(it, a);
            case "avatar" -> avatar(it, a);
            case "path" -> path(it, a);
            case "label" -> {
                double[] at = it.vec("at", new double[]{0, 0, 0});
                double[] p = cam.project(at[0], at[1], at[2]);
                String anchor = it.str("anchor", "center");
                marks.add(new TextMark(p[0], p[1], it.str("text", ""), color(it.str("color", "white")), anchor.equals("left") ? -1 : anchor.equals("right") ? 1 : 0, a, true));
            }
            default -> {
            }
        }
    }

    /** A flat translucent disc with a brighter rim on the ground: how far something reaches. */
    private void disc(Snapshot.ItemView it, double a) {
        double[] c = it.vec("center", new double[]{0, 0, 0});
        double r = it.num("radius", 4);
        int color = color(it.str("color", "cyan"));
        double al = it.num("alpha", 0.16) * a;
        int n = 56;
        double y = c[1] + 0.02;
        double[] mid = cam.project(c[0], y, c[2]);
        for (int i = 0; i < n; i++) {
            double t0 = i * 2 * Math.PI / n, t1 = (i + 1) * 2 * Math.PI / n;
            double[] p0 = cam.project(c[0] + Math.cos(t0) * r, y, c[2] + Math.sin(t0) * r), p1 = cam.project(c[0] + Math.cos(t1) * r, y, c[2] + Math.sin(t1) * r);
            flatTri(mid, p0, p1, color, al, BLEND | NOTEST);
            line(c[0] + Math.cos(t0) * r, y, c[2] + Math.sin(t0) * r, c[0] + Math.cos(t1) * r, y, c[2] + Math.sin(t1) * r, color, 1.3, 0.8 * a, BLEND | NOTEST);
        }
    }

    private void box(Snapshot.ItemView it, double a) {
        double[] f = it.vec("from", new double[]{0, 0, 0}), t = it.vec("to", new double[]{1, 1, 1});
        int color = color(it.str("color", "cyan"));
        boolean dashed = it.str("style", "solid").equals("dashed");
        double x0 = Math.min(f[0], t[0]), x1 = Math.max(f[0], t[0]), y0 = Math.min(f[1], t[1]), y1 = Math.max(f[1], t[1]), z0 = Math.min(f[2], t[2]), z1 = Math.max(f[2], t[2]);
        double[][] c = {{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}, {x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}};
        int[][] edges = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        // the floor, faintly
        double[] p0 = cam.project(c[0][0], c[0][1], c[0][2]), p1 = cam.project(c[1][0], c[1][1], c[1][2]), p2 = cam.project(c[2][0], c[2][1], c[2][2]), p3 = cam.project(c[3][0], c[3][1], c[3][2]);
        flatTri(p0, p1, p2, color, 0.10 * a, BLEND);
        flatTri(p0, p2, p3, color, 0.10 * a, BLEND);
        for (int[] e : edges) {
            double[] u = c[e[0]], v = c[e[1]];
            if (dashed) dashedLine(u, v, color, 1.4, a * 0.9);
            else line(u[0], u[1], u[2], v[0], v[1], v[2], color, 1.4, a * 0.9, BLEND | NOTEST);
        }
        if (it.bool("brackets", true)) {
            for (double[] corner : c) {
                for (int axis = 0; axis < 3; axis++) {
                    double len = Math.min(0.7, (axis == 0 ? x1 - x0 : axis == 1 ? y1 - y0 : z1 - z0) / 3);
                    double[] dir = {0, 0, 0};
                    double lo = axis == 0 ? x0 : axis == 1 ? y0 : z0;
                    dir[axis] = corner[axis] == lo ? len : -len;
                    line(corner[0], corner[1], corner[2], corner[0] + dir[0], corner[1] + dir[1], corner[2] + dir[2], mix(color, WHITE, 0.5), 2.6, a, BLEND | NOTEST);
                }
            }
        }
    }

    private void dashedLine(double[] u, double[] v, int color, double width, double alpha) {
        double dx = v[0] - u[0], dy = v[1] - u[1], dz = v[2] - u[2];
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double dash = 0.35, gap = 0.22;
        for (double s = 0; s < len; s += dash + gap) {
            double e = Math.min(len, s + dash);
            line(u[0] + dx * s / len, u[1] + dy * s / len, u[2] + dz * s / len, u[0] + dx * e / len, u[1] + dy * e / len, u[2] + dz * e / len, color, width, alpha, BLEND | NOTEST);
        }
    }

    private void arrow(Snapshot.ItemView it, double a) {
        double[] at = it.vec("at", new double[]{0, 0, 0});
        String dir = it.str("dir", "+x");
        int axis = dir.endsWith("y") ? 1 : dir.endsWith("z") ? 2 : 0;
        double sign = dir.startsWith("-") ? -1 : 1;
        double len = it.num("len", 1.8), off = it.num("off", 0), hot = Math.max(0, Math.min(1, it.num("hot", 0)));
        int color = mix(color(it.str("color", axis == 0 ? "x" : axis == 1 ? "y" : "z")), WHITE, 0.35 * hot);
        double k = 1 + 0.25 * hot;
        double[] base = at.clone();
        base[axis] += sign * off;
        solidArrow(base, axis, sign, len * k, 0.11 * k, 0.3 * k, 0.62, color, a);
    }

    /** A solid arrow from {@code base} along an axis: a square shaft and a pyramid head, lit, always on top (the handles of the game are). */
    private void solidArrow(double[] base, int axis, double sign, double len, double w, double hw, double shaftFrac, int color, double a) {
        double shaft = len * shaftFrac;
        double[] ax = new double[3], u = new double[3], v = new double[3];
        ax[axis] = sign;
        u[(axis + 1) % 3] = 1;
        v[(axis + 2) % 3] = 1;
        double[] s0 = base, s1 = {base[0] + ax[0] * shaft, base[1] + ax[1] * shaft, base[2] + ax[2] * shaft}, tip = {base[0] + ax[0] * len, base[1] + ax[1] * len, base[2] + ax[2] * len};
        double[][] ring0 = square(s0, u, v, w), ring1 = square(s1, u, v, w);
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            shadedQuad(ring0[i], ring0[j], ring1[j], ring1[i], color, a, true);
        }
        shadedQuad(ring1[0], ring1[1], ring1[2], ring1[3], color, a, true);
        double[][] hb = square(s1, u, v, hw);
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            shadedTri(hb[i], hb[j], tip, color, a);
        }
        shadedQuad(hb[0], hb[1], hb[2], hb[3], mix(color, 0xFF000000, 0.35), a, true);
    }

    private static double[][] square(double[] c, double[] u, double[] v, double r) {
        double[][] out = new double[4][3];
        double[][] sg = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
        for (int i = 0; i < 4; i++) for (int d = 0; d < 3; d++) out[i][d] = c[d] + u[d] * r * sg[i][0] + v[d] * r * sg[i][1];
        return out;
    }

    /** A lit world-space quad, always on top (handles are). */
    private void shadedQuad(double[] a, double[] b, double[] c, double[] d, int color, double alpha, boolean onTop) {
        double nx = (b[1] - a[1]) * (c[2] - a[2]) - (b[2] - a[2]) * (c[1] - a[1]);
        double ny = (b[2] - a[2]) * (c[0] - a[0]) - (b[0] - a[0]) * (c[2] - a[2]);
        double nz = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
        double len = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-12) return;
        // the quad is seen from either side, so the light uses the side that faces the camera
        double lit = shade(nx / len, ny / len, nz / len), lit2 = shade(-nx / len, -ny / len, -nz / len);
        double light = front(nx / len, ny / len, nz / len) ? lit : lit2;
        int col = lit(color, light, WHITE, 0, 0);
        double[] pa = cam.project(a[0], a[1], a[2]), pb = cam.project(b[0], b[1], b[2]), pc = cam.project(c[0], c[1], c[2]), pd = cam.project(d[0], d[1], d[2]);
        int m = (onTop ? NOTEST : 0) | (alpha < 0.995 ? BLEND : 0);
        flatTri(pa, pb, pc, col, alpha, m);
        flatTri(pa, pc, pd, col, alpha, m);
    }

    private void shadedTri(double[] a, double[] b, double[] c, int color, double alpha) {
        double nx = (b[1] - a[1]) * (c[2] - a[2]) - (b[2] - a[2]) * (c[1] - a[1]);
        double ny = (b[2] - a[2]) * (c[0] - a[0]) - (b[0] - a[0]) * (c[2] - a[2]);
        double nz = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
        double len = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-12) return;
        double light = front(nx / len, ny / len, nz / len) ? shade(nx / len, ny / len, nz / len) : shade(-nx / len, -ny / len, -nz / len);
        int col = lit(color, light, WHITE, 0, 0);
        flatTri(cam.project(a[0], a[1], a[2]), cam.project(b[0], b[1], b[2]), cam.project(c[0], c[1], c[2]), col, alpha, NOTEST | (alpha < 0.995 ? BLEND : 0));
    }

    private void ring(Snapshot.ItemView it, double a) {
        double[] c = it.vec("center", new double[]{0, 0, 0});
        double r = it.num("radius", 3), angle = it.num("angle", 0), hot = Math.max(0, Math.min(1, it.num("hot", 0)));
        int color = mix(color(it.str("color", "ring")), WHITE, 0.4 * hot);
        int n = 48;
        double band = 0.28;
        double y = c[1] + 0.03;
        for (int i = 0; i < n; i++) {
            double t0 = i * 2 * Math.PI / n, t1 = (i + 1) * 2 * Math.PI / n;
            double[] p0 = cam.project(c[0] + Math.cos(t0) * (r - band), y, c[2] + Math.sin(t0) * (r - band)), p1 = cam.project(c[0] + Math.cos(t0) * (r + band), y, c[2] + Math.sin(t0) * (r + band)),
                p2 = cam.project(c[0] + Math.cos(t1) * (r + band), y, c[2] + Math.sin(t1) * (r + band)), p3 = cam.project(c[0] + Math.cos(t1) * (r - band), y, c[2] + Math.sin(t1) * (r - band));
            double al = (0.28 + 0.3 * hot) * a;
            flatTri(p0, p1, p2, color, al, BLEND | NOTEST);
            flatTri(p0, p2, p3, color, al, BLEND | NOTEST);
        }
        // the band's two edges, crisp, so it reads as a ring and not a smear
        int edge = mix(color, WHITE, 0.5);
        for (int i = 0; i < n; i++) {
            double t0 = i * 2 * Math.PI / n, t1 = (i + 1) * 2 * Math.PI / n;
            for (double rr : new double[]{r - band, r + band}) {
                line(c[0] + Math.cos(t0) * rr, y, c[2] + Math.sin(t0) * rr, c[0] + Math.cos(t1) * rr, y, c[2] + Math.sin(t1) * rr, edge, 1.0, (0.55 + 0.3 * hot) * a, BLEND | NOTEST);
            }
        }
        // four chevrons going round clockwise seen from above, turned by the angle (quarter turns)
        for (int k = 0; k < 4; k++) {
            double t = (k * 0.25 + angle * 0.25) * 2 * Math.PI;
            double cx = c[0] + Math.cos(t) * r, cz = c[2] + Math.sin(t) * r;
            double tx = -Math.sin(t), tz = Math.cos(t), rx = Math.cos(t), rz = Math.sin(t);
            double[] tip = cam.project(cx + tx * 0.7, y, cz + tz * 0.7), l = cam.project(cx - tx * 0.3 + rx * 0.5, y, cz - tz * 0.3 + rz * 0.5), rr = cam.project(cx - tx * 0.3 - rx * 0.5, y, cz - tz * 0.3 - rz * 0.5);
            flatTri(tip, l, rr, mix(color, WHITE, 0.6), 0.9 * a, BLEND | NOTEST);
        }
    }

    private void marker(Snapshot.ItemView it, double a) {
        double[] at = it.vec("at", new double[]{0, 0, 0});
        int color = color(it.str("color", "gold"));
        double pulse = 0.5 + 0.5 * Math.sin(it.age() * 6);
        double g = 0.01;
        double x0 = at[0] - g, y0 = at[1] - g, z0 = at[2] - g, x1 = at[0] + 1 + g, y1 = at[1] + 1 + g, z1 = at[2] + 1 + g;
        double[][] c = {{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}, {x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}};
        int[][] edges = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        int[][] faces = {{0, 1, 2, 3}, {4, 5, 6, 7}, {0, 1, 5, 4}, {1, 2, 6, 5}, {2, 3, 7, 6}, {3, 0, 4, 7}};
        for (int[] f : faces) {
            double[] p0 = cam.project(c[f[0]][0], c[f[0]][1], c[f[0]][2]), p1 = cam.project(c[f[1]][0], c[f[1]][1], c[f[1]][2]), p2 = cam.project(c[f[2]][0], c[f[2]][1], c[f[2]][2]), p3 = cam.project(c[f[3]][0], c[f[3]][1], c[f[3]][2]);
            double al = (0.14 + 0.14 * pulse) * a;
            flatTri(p0, p1, p2, color, al, BLEND | NOTEST);
            flatTri(p0, p2, p3, color, al, BLEND | NOTEST);
        }
        int edge = mix(color, WHITE, 0.35 + 0.35 * (1 - pulse));
        for (int[] e : edges) line(c[e[0]][0], c[e[0]][1], c[e[0]][2], c[e[1]][0], c[e[1]][1], c[e[1]][2], edge, 1.4, (0.7 + 0.3 * pulse) * a, BLEND | NOTEST);
        if (it.bool("beam", true)) {
            // a solid arrow bobbing over the block, point down
            double bob = 0.16 * Math.sin(it.age() * 4);
            double mx = (x0 + x1) / 2, mz = (z0 + z1) / 2, tipY = y1 + 0.28 + bob;
            solidArrow(new double[]{mx, tipY + 1.5, mz}, 1, -1, 1.5, 0.13, 0.38, 0.5, mix(color, WHITE, 0.15), a);
        }
    }

    private void dim(Snapshot.ItemView it, double a) {
        double[] p = it.vec("a", new double[]{0, 0, 0}), q = it.vec("b", new double[]{1, 0, 0});
        int color = color(it.str("color", "gold"));
        line(p[0], p[1], p[2], q[0], q[1], q[2], color, 1.6, 0.95 * a, BLEND | NOTEST);
        // a tick across each end, in the picture's plane
        double[] pa = cam.project(p[0], p[1], p[2]), pb = cam.project(q[0], q[1], q[2]);
        double dx = pb[0] - pa[0], dy = pb[1] - pa[1], len = Math.hypot(dx, dy);
        if (len > 1e-6) {
            double nx = -dy / len * 4 * unit, ny = dx / len * 4 * unit;
            tick(pa, nx, ny, color, a);
            tick(pb, nx, ny, color, a);
        }
        String text = it.str("text", "");
        if (!text.isEmpty()) marks.add(new TextMark((pa[0] + pb[0]) / 2, (pa[1] + pb[1]) / 2, text, color, 1, a, true));
    }

    private void tick(double[] at, double nx, double ny, int color, double a) {
        double hw = Math.max(0.5, 1.6 * unit) / 2;
        double len = Math.hypot(nx, ny);
        if (len < 1e-9) return;
        double ux = -ny / len * hw, uy = nx / len * hw;
        double z = at[2];
        double[] p0 = {at[0] - nx + ux, at[1] - ny + uy, z}, p1 = {at[0] - nx - ux, at[1] - ny - uy, z}, p2 = {at[0] + nx - ux, at[1] + ny - uy, z}, p3 = {at[0] + nx + ux, at[1] + ny + uy, z};
        flatTri(p0, p1, p2, color, 0.95 * a, BLEND | NOTEST);
        flatTri(p0, p2, p3, color, 0.95 * a, BLEND | NOTEST);
    }

    // The little player: the same boxes and skin layout as the game's player model (a pixel is 1.8 / 32 of a block), so the
    // default skin lands on it unchanged. Each part: x0 y0 z0 x1 y1 z1 (pixels, feet at 0, front towards +z, the player's right at -x),
    // the skin's origin u v, the pivot height of its swing, a sign for how it swings, and a fallback colour.
    private static final double PIXEL = 1.8 / 32;
    private static final double[][] PLAYER = {
        {-4, 0, -2, 0, 12, 2, 0, 16, 12, 1, 0xFF2A4C8A}, {0, 0, -2, 4, 12, 2, 16, 48, 12, -1, 0xFF2A4C8A},
        {-4, 12, -2, 4, 24, 2, 16, 16, 24, 0, 0},
        {-8, 12, -2, -4, 24, 2, 40, 16, 22, -1, 0}, {4, 12, -2, 8, 24, 2, 32, 48, 22, 1, 0},
        {-4, 24, -4, 4, 32, 4, 0, 0, 24, 0, 0xFFE3B58A}};

    /** The skin's outer layer: jacket, sleeves, trousers and hat, a little larger than what they are worn over (the last number). */
    private static final double[][] OVER_PLAYER = {
        {-4, 0, -2, 0, 12, 2, 0, 32, 12, 1, 0.25}, {0, 0, -2, 4, 12, 2, 0, 48, 12, -1, 0.25}, {-4, 12, -2, 4, 24, 2, 16, 32, 24, 0, 0.25},
        {-8, 12, -2, -4, 24, 2, 40, 32, 22, -1, 0.25}, {4, 12, -2, 8, 24, 2, 48, 48, 22, 1, 0.25}, {-4, 24, -4, 4, 32, 4, 32, 0, 24, 0, 0.5}};

    private void avatar(Snapshot.ItemView it, double a) {
        double[] at = it.vec("at", new double[]{0, 0, 0});
        double yaw = it.num("yaw", 0) * Math.PI / 2;
        double walk = Math.max(0, Math.min(1, it.num("walk", 0)));
        int shirt = color(it.str("color", "cyan"));
        BlockLook.Tex skin = looks.skin();
        double phase = it.age() * 9.0, swing = Math.sin(phase) * 0.8 * walk, bob = Math.abs(Math.cos(phase)) * 0.05 * walk;
        double c = Math.cos(yaw), s = Math.sin(yaw);
        for (double[] part : PLAYER) drawPart(at, c, s, bob, part, swing, skin, part[10] == 0 && part[1] >= 12 && part[4] < 30 ? shirt : (int) part[10], a, 0);
        if (skin != null) for (double[] part : OVER_PLAYER) drawPart(at, c, s, bob, part, swing, skin, 0, a, part[10]);
    }

    /** One box of the player, turned to the yaw, its limb swung about the pivot, textured from the skin (or one flat colour). */
    private void drawPart(double[] at, double c, double s, double bob, double[] p, double swing, BlockLook.@Nullable Tex skin, int fallback, double a, double grow) {
        double x0 = p[0] - grow, y0 = p[1] - grow, z0 = p[2] - grow, x1 = p[3] + grow, y1 = p[4] + grow, z1 = p[5] + grow;
        double w = p[3] - p[0], h = p[4] - p[1], d = p[5] - p[2];
        double u = p[6], v = p[7], pivot = p[8], rot = swing * p[9];
        // texture rectangles (pixels): right, front, left, back, top, bottom
        double[][] rect = {{u, v + d, d, h}, {u + d, v + d, w, h}, {u + d + w, v + d, d, h}, {u + 2 * d + w, v + d, w, h}, {u + d, v, w, d}, {u + d + w, v, w, d}};
        // corners of each face (x, y, z in the box), in the order top-left, top-right, bottom-right, bottom-left of its picture
        double[][][] face = {
            {{x0, y1, z0}, {x0, y1, z1}, {x0, y0, z1}, {x0, y0, z0}},
            {{x0, y1, z1}, {x1, y1, z1}, {x1, y0, z1}, {x0, y0, z1}},
            {{x1, y1, z1}, {x1, y1, z0}, {x1, y0, z0}, {x1, y0, z1}},
            {{x1, y1, z0}, {x0, y1, z0}, {x0, y0, z0}, {x1, y0, z0}},
            {{x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}},
            {{x0, y0, z1}, {x1, y0, z1}, {x1, y0, z0}, {x0, y0, z0}}};
        double[][] normal = {{-1, 0, 0}, {0, 0, 1}, {1, 0, 0}, {0, 0, -1}, {0, 1, 0}, {0, -1, 0}};
        double cr = Math.cos(rot), sr = Math.sin(rot);
        double[][] corner = new double[4][3];
        double[][] cuv = new double[4][2];
        double[] uvx = {0, 1, 1, 0}, uvy = {0, 0, 1, 1};
        for (int f = 0; f < 6; f++) {
            double ny = normal[f][1] * cr - normal[f][2] * sr, nz = normal[f][1] * sr + normal[f][2] * cr, nx = normal[f][0];
            double wx = nx * c - nz * s, wz = nx * s + nz * c;
            if (!front(wx, ny, wz)) continue;
            for (int k = 0; k < 4; k++) {
                double lx = face[f][k][0], ly = face[f][k][1], lz = face[f][k][2];
                double dy = ly - pivot, rz = lz;
                double ry = pivot + dy * cr - rz * sr, rzz = dy * sr + rz * cr;
                double gx = lx * PIXEL, gy = ry * PIXEL + bob, gz = rzz * PIXEL;
                double[] sv = cam.project(at[0] + gx * c - gz * s, at[1] + gy, at[2] + gx * s + gz * c);
                corner[k][0] = sv[0];
                corner[k][1] = sv[1];
                corner[k][2] = sv[2];
                cuv[k][0] = skin == null ? 0 : (rect[f][0] + uvx[k] * rect[f][2]) / skin.w();
                cuv[k][1] = skin == null ? 0 : (rect[f][1] + uvy[k] * rect[f][3]) / skin.h();
            }
            litQuad(corner, cuv, skin != null && skin.px() != null ? skin : null, fallback, 1, wx, ny, wz, OPEN, DARK, WHITE, 0, 0, a, (a < 0.995 ? BLEND : 0) | CAST);
        }
    }

    /** Footsteps: a pair of small boot prints, left and right in turn, along a path on the ground. */
    private void path(Snapshot.ItemView it, double a) {
        List<double[]> pts = it.props().points("points");
        int color = color(it.str("color", "dim"));
        int step = 0;
        for (int i = 0; i + 1 < pts.size(); i++) {
            double[] p = pts.get(i), q = pts.get(i + 1);
            double dx = q[0] - p[0], dz = q[2] - p[2], len = Math.sqrt(dx * dx + dz * dz);
            if (len < 1e-6) continue;
            dx /= len;
            dz /= len;
            int n = Math.max(1, (int) (len / 0.62));
            for (int k = 0; k <= n; k++, step++) {
                double f = k / (double) n;
                double side = step % 2 == 0 ? 0.13 : -0.13;
                double x = p[0] + (q[0] - p[0]) * f - dz * side, y = p[1] + (q[1] - p[1]) * f + 0.03, z = p[2] + (q[2] - p[2]) * f + dx * side;
                boot(x, y, z, dx, dz, color, a);
            }
        }
    }

    /** One boot print: a long oval with a smaller one for the heel, pointing the way it walks. */
    private void boot(double x, double y, double z, double dx, double dz, int color, double a) {
        double px = -dz, pz = dx;
        for (int part = 0; part < 2; part++) {
            double cx = x + dx * (part == 0 ? 0.07 : -0.1), cz = z + dz * (part == 0 ? 0.07 : -0.1);
            double hl = part == 0 ? 0.16 : 0.09, hw = part == 0 ? 0.11 : 0.08;
            double[] mid = cam.project(cx, y, cz);
            int m = 8;
            for (int i = 0; i < m; i++) {
                double t0 = i * 2 * Math.PI / m, t1 = (i + 1) * 2 * Math.PI / m;
                double[] p0 = cam.project(cx + dx * Math.cos(t0) * hl + px * Math.sin(t0) * hw, y, cz + dz * Math.cos(t0) * hl + pz * Math.sin(t0) * hw);
                double[] p1 = cam.project(cx + dx * Math.cos(t1) * hl + px * Math.sin(t1) * hw, y, cz + dz * Math.cos(t1) * hl + pz * Math.sin(t1) * hw);
                flatTri(mid, p0, p1, color, 0.85 * a, BLEND);
            }
        }
    }
}
