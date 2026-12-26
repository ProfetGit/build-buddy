package io.github.profetgit.buildbuddy.interaction;

import io.github.profetgit.buildbuddy.ghost.GhostRenderer;
import io.github.profetgit.buildbuddy.placement.Placement;
import io.github.profetgit.buildbuddy.placement.Placements;
import io.github.profetgit.buildbuddy.verify.Verifier;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

/**
 * Marks in magenta the blocks standing where a shown placement has air: the nearest few thousand, lit as one skin with its
 * outline, on top of everything like the other marks (depth-tested shapes vanish under a shader pack). Drawn on top, a face
 * pressed against another block would shine through it (the ground under a build's own floor), so it is left out, unless a
 * patch of marks is buried entirely: then all of it shows, or there would be no finding it. Flat runs are joined into big
 * rectangles, so a build sunk into the ground costs little to draw.
 */
public final class ExtraHighlight {
    private static final int MAX_CELLS = 4000;
    private static final double RANGE = 96;
    private static final long REBUILD_NS = 150_000_000L, REFRESH_NS = 1_000_000_000L;
    private static final int FILL = 0x5CFF2BD6, LINE = 0xF2FF5CE1;
    private static final double LIFT = 0.012;

    /** The faces of the marked blocks that lie in one plane and look the same way ({@code axis} 0 x, 1 y, 2 z). */
    private static final class Plane {
        final int axis, sign;
        final double at;
        final List<Vec3[]> quads = new ArrayList<>();
        final List<Vec3[]> lines = new ArrayList<>();

        Plane(int axis, int sign, int plane) {
            this.axis = axis;
            this.sign = sign;
            this.at = plane + (sign > 0 ? 1 + LIFT : -LIFT);
        }
    }

    private static List<Plane> planes = List.of();
    private static int shown;
    private static long builtNs, builtFrom;
    private static Vec3 builtAt = Vec3.ZERO;

    private ExtraHighlight() {
    }

    /** Dev demo: how many cells are being marked. */
    public static int shown() {
        return shown;
    }

    /** Dev demo: how many rectangles the marks are drawn with. */
    public static int faces() {
        int n = 0;
        for (Plane p : planes) n += p.quads.size();
        return n;
    }

    /** Called once a frame inside the gizmo window (see Interaction.frame). */
    static void emit(Vec3 camera) {
        List<Placement> from = new ArrayList<>();
        List<Verifier> verifiers = new ArrayList<>();
        long stamp = 1;
        if (Verifier.markExtras) {
            for (Placement p : Placements.all()) {
                Verifier v = p.visible && GhostRenderer.drawn(p) ? GhostRenderer.verifierInPlace(p) : null;
                if (v == null || v.counts().extra() == 0) continue;
                from.add(p);
                verifiers.add(v);
                stamp = 31 * (31 * (31 * (31 * stamp + System.identityHashCode(v)) + v.changes()) + p.layerLo) + p.layerHi;
            }
        }
        if (verifiers.isEmpty()) {
            planes = List.of();
            shown = 0;
            builtFrom = 0;
            return;
        }
        long now = System.nanoTime();
        // the world around the marks can change where no verifier looks, so they are also made again now and then
        if (builtFrom == 0 || now - builtNs > REBUILD_NS && (stamp != builtFrom || camera.distanceToSqr(builtAt) > 64) || now - builtNs > REFRESH_NS) {
            rebuild(from, verifiers, camera);
            builtNs = now;
            builtFrom = stamp;
            builtAt = camera;
        }
        GizmoStyle skin = GizmoStyle.fill(FILL);
        for (Plane p : planes) {
            double to = p.axis == 0 ? camera.x : p.axis == 1 ? camera.y : camera.z;
            if ((to - p.at) * p.sign <= 0) continue;
            for (Vec3[] q : p.quads) Gizmos.rect(q[0], q[1], q[2], q[3], skin).setAlwaysOnTop();
            for (Vec3[] l : p.lines) Gizmos.line(l[0], l[1], LINE, 2.5f).setAlwaysOnTop();
        }
    }

    private static void rebuild(List<Placement> from, List<Verifier> verifiers, Vec3 camera) {
        record Sec(Placement placement, Verifier.Part part, int sx, int sy, int sz, double dist) {
        }
        List<Sec> secs = new ArrayList<>();
        for (int i = 0; i < verifiers.size(); i++) {
            for (Verifier.Part p : verifiers.get(i).parts) {
                for (int sy = 0; sy < p.ny; sy++) for (int sz = 0; sz < p.nz; sz++) for (int sx = 0; sx < p.nx; sx++) {
                    if (p.extras[(sy * p.nz + sz) * p.nx + sx] == 0) continue;
                    double dx = p.wx + sx * 16 + 8 - camera.x, dy = p.wy + sy * 16 + 8 - camera.y, dz = p.wz + sz * 16 + 8 - camera.z;
                    double d = dx * dx + dy * dy + dz * dz;
                    if (d < (RANGE + 14) * (RANGE + 14)) secs.add(new Sec(from.get(i), p, sx, sy, sz, d));
                }
            }
        }
        secs.sort(Comparator.comparingDouble(Sec::dist));
        LongOpenHashSet cells = new LongOpenHashSet();
        for (Sec s : secs) {
            if (cells.size() >= MAX_CELLS) break;
            Verifier.Part p = s.part();
            int lo = s.placement().layerLo, hi = s.placement().layerHi;
            int x1 = Math.min(p.region.sx, s.sx() * 16 + 16), y1 = Math.min(p.region.sy, s.sy() * 16 + 16), z1 = Math.min(p.region.sz, s.sz() * 16 + 16);
            for (int y = s.sy() * 16; y < y1; y++) {
                int layer = p.region.oy + y;
                if (lo >= 0 && layer < lo || hi >= 0 && layer > hi) continue;
                for (int z = s.sz() * 16; z < z1; z++) {
                    int row = (y * p.region.sz + z) * p.region.sx;
                    for (int x = s.sx() * 16; x < x1; x++) {
                        if (p.status[row + x] == Verifier.EXTRA && cells.size() < MAX_CELLS) cells.add(BlockPos.asLong(p.wx + x, p.wy + y, p.wz + z));
                    }
                }
            }
        }
        shown = cells.size();
        planes = skin(cells);
    }

    /** The faces of the cells that can be seen, plane by plane. */
    private static List<Plane> skin(LongOpenHashSet cells) {
        Map<List<Integer>, LongOpenHashSet> faces = new LinkedHashMap<>();
        ClientLevel level = Minecraft.getInstance().level;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        LongOpenHashSet left = new LongOpenHashSet(cells);
        LongArrayList patch = new LongArrayList();
        for (long first : cells) {
            if (!left.remove(first)) continue;
            // one patch of marks that touch each other
            patch.clear();
            patch.add(first);
            boolean seen = false;
            for (int i = 0; i < patch.size(); i++) {
                long cell = patch.getLong(i);
                for (Direction d : Direction.values()) {
                    long next = BlockPos.offset(cell, d);
                    if (left.remove(next)) patch.add(next);
                    else if (!seen && !cells.contains(next)) seen = !solid(level, pos.set(next));
                }
            }
            for (long cell : patch) {
                int[] c = {BlockPos.getX(cell), BlockPos.getY(cell), BlockPos.getZ(cell)};
                for (int a = 0; a < 3; a++) for (int sign = -1; sign <= 1; sign += 2) {
                    long next = BlockPos.asLong(c[0] + (a == 0 ? sign : 0), c[1] + (a == 1 ? sign : 0), c[2] + (a == 2 ? sign : 0));
                    if (cells.contains(next) || seen && solid(level, pos.set(next))) continue;
                    faces.computeIfAbsent(List.of(a, sign, c[a]), k -> new LongOpenHashSet()).add(uv(c[(a + 1) % 3], c[(a + 2) % 3]));
                }
            }
        }
        List<Plane> out = new ArrayList<>(faces.size());
        faces.forEach((key, set) -> {
            Plane p = new Plane(key.get(0), key.get(1), key.get(2));
            long[] sorted = set.toLongArray();
            Arrays.sort(sorted);
            quads(p, set, sorted);
            lines(p, set, sorted);
            out.add(p);
        });
        return out;
    }

    private static boolean solid(ClientLevel level, BlockPos pos) {
        return level.getBlockState(pos).isSolidRender();
    }

    private static void quads(Plane p, LongOpenHashSet set, long[] sorted) {
        LongOpenHashSet left = new LongOpenHashSet(set);
        for (long f : sorted) {
            if (!left.contains(f)) continue;
            int u = (int) (f >> 32), v = (int) f ^ Integer.MIN_VALUE;
            int h = 1;
            while (left.contains(uv(u, v + h))) h++;
            int w = 1;
            grow:
            while (true) {
                for (int k = 0; k < h; k++) if (!left.contains(uv(u + w, v + k))) break grow;
                w++;
            }
            for (int i = 0; i < w; i++) for (int j = 0; j < h; j++) left.remove(uv(u + i, v + j));
            p.quads.add(new Vec3[]{point(p, u, v), point(p, u + w, v), point(p, u + w, v + h), point(p, u, v + h)});
        }
    }

    /** The border of a plane's faces, straight runs joined into one line. */
    private static void lines(Plane p, LongOpenHashSet set, long[] sorted) {
        for (int along = 0; along < 2; along++) {
            for (int side = -1; side <= 1; side += 2) {
                int du = along == 0 ? 1 : 0, dv = 1 - du;
                for (long f : sorted) {
                    int u = (int) (f >> 32), v = (int) f ^ Integer.MIN_VALUE;
                    if (!border(set, u, v, along, side) || set.contains(uv(u - du, v - dv)) && border(set, u - du, v - dv, along, side)) continue;
                    int n = 1;
                    while (set.contains(uv(u + du * n, v + dv * n)) && border(set, u + du * n, v + dv * n, along, side)) n++;
                    int u0 = u + (along == 1 && side > 0 ? 1 : 0), v0 = v + (along == 0 && side > 0 ? 1 : 0);
                    p.lines.add(new Vec3[]{point(p, u0, v0), point(p, u0 + du * n, v0 + dv * n)});
                }
            }
        }
    }

    /** Whether a face has no neighbour across its side that runs along {@code along}. */
    private static boolean border(LongOpenHashSet set, int u, int v, int along, int side) {
        return !set.contains(along == 0 ? uv(u, v + side) : uv(u + side, v));
    }

    /** Packs a face's place in its plane; sorts by u, then v. */
    private static long uv(int u, int v) {
        return ((long) u << 32) | ((v ^ Integer.MIN_VALUE) & 0xFFFFFFFFL);
    }

    private static Vec3 point(Plane p, int u, int v) {
        double[] out = new double[3];
        out[p.axis] = p.at;
        out[(p.axis + 1) % 3] = u;
        out[(p.axis + 2) % 3] = v;
        return new Vec3(out[0], out[1], out[2]);
    }
}
