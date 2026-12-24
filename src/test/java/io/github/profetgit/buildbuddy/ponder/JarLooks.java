package io.github.profetgit.buildbuddy.ponder;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.profetgit.buildbuddy.ui.BlockLook;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * The game's real models and textures for the stills tool, read from the unpacked client files ({@code PONDER_RES}, by default the
 * Workbench's copy), so a lesson can be judged in its true look without starting the game. A small reader of the block model
 * format: parents, texture names, elements, face rotation, whole-model turns and multipart. Dev only, never part of the mod.
 */
final class JarLooks implements StageRaster.Looks {
    static final JarLooks INSTANCE = new JarLooks();
    private static final Path RES = Path.of(System.getenv().getOrDefault("PONDER_RES", System.getProperty("user.home") + "/.cache/mcsrc/26.3/res/assets/minecraft"));
    private static final String[] DIRS = {"east", "west", "up", "down", "south", "north"};
    private static final int[][] N = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private final Map<String, BlockLook.Look> looks = new ConcurrentHashMap<>();
    private final Map<String, BlockLook.Tex> textures = new ConcurrentHashMap<>();

    static boolean available() {
        return Files.isDirectory(RES.resolve("blockstates"));
    }

    @Override
    public BlockLook.Look of(String spec) {
        return looks.computeIfAbsent(spec, s -> {
            try {
                return make(PonderLooks.INSTANCE.state(s));
            } catch (IOException | RuntimeException e) {
                System.out.println("PONDER no look for " + s + ": " + e);
                return PonderLooks.INSTANCE.of(s);
            }
        });
    }

    @Override
    public BlockLook.Tex skin() {
        String f = System.getenv("PONDER_SKIN");
        return tex(f == null ? RES.resolve("textures/entity/player/wide/steve.png") : Path.of(f), 0xFFFFFFFF, false);
    }

    private BlockLook.Look make(BlockState state) throws IOException {
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        Map<String, String> props = new HashMap<>();
        for (Property<?> p : state.getProperties()) props.put(p.getName(), name(state, p));
        JsonObject def = JsonParser.parseString(Files.readString(RES.resolve("blockstates/" + id + ".json"))).getAsJsonObject();
        List<BlockLook.Quad> quads = new ArrayList<>();
        int tint = tint(id);
        boolean leaves = id.endsWith("_leaves");
        if (def.has("variants")) {
            for (var e : def.getAsJsonObject("variants").entrySet()) {
                if (!matches(e.getKey(), props)) continue;
                add(quads, first(e.getValue()), tint, leaves);
                break;
            }
        } else {
            for (JsonElement part : def.getAsJsonArray("multipart")) {
                JsonObject o = part.getAsJsonObject();
                if (!o.has("when") || when(o.getAsJsonObject("when"), props)) add(quads, first(o.get("apply")), tint, leaves);
            }
        }
        if (quads.isEmpty()) return PonderLooks.INSTANCE.of(id);
        BlockLook.Tex[] face = new BlockLook.Tex[6];
        boolean cube = true;
        for (int d = 0; d < 6; d++) {
            boolean full = false;
            for (BlockLook.Quad q : quads) {
                if (q.dir() != d) continue;
                if (face[d] == null) face[d] = q.tex();
                full |= covers(q, d);
            }
            cube &= full;
            if (face[d] == null) face[d] = quads.get(0).tex();
        }
        return new BlockLook.Look(face, cube ? null : quads.toArray(new BlockLook.Quad[0]));
    }

    private static <T extends Comparable<T>> String name(BlockState s, Property<T> p) {
        return p.getName(s.getValue(p));
    }

    private static boolean covers(BlockLook.Quad q, int d) {
        int axis = d / 2;
        float plane = d % 2 == 0 ? 1 : 0;
        float[] lo = {9, 9, 9}, hi = {-9, -9, -9};
        for (int i = 0; i < 12; i++) {
            lo[i % 3] = Math.min(lo[i % 3], q.p()[i]);
            hi[i % 3] = Math.max(hi[i % 3], q.p()[i]);
        }
        for (int a = 0; a < 3; a++) {
            if (a == axis ? Math.abs(lo[a] - plane) > 1e-3 || Math.abs(hi[a] - plane) > 1e-3 : lo[a] > 1e-3 || hi[a] < 1 - 1e-3) return false;
        }
        return true;
    }

    private static JsonObject first(JsonElement e) {
        return e.isJsonArray() ? e.getAsJsonArray().get(0).getAsJsonObject() : e.getAsJsonObject();
    }

    private static boolean matches(String key, Map<String, String> props) {
        if (key.isEmpty()) return true;
        for (String kv : key.split(",")) {
            String[] p = kv.split("=");
            if (!p[1].equals(props.get(p[0]))) return false;
        }
        return true;
    }

    private static boolean when(JsonObject w, Map<String, String> props) {
        if (w.has("OR")) {
            for (JsonElement e : w.getAsJsonArray("OR")) if (when(e.getAsJsonObject(), props)) return true;
            return false;
        }
        if (w.has("AND")) {
            for (JsonElement e : w.getAsJsonArray("AND")) if (!when(e.getAsJsonObject(), props)) return false;
            return true;
        }
        for (var e : w.entrySet()) if (!Arrays.asList(e.getValue().getAsString().split("\\|")).contains(props.get(e.getKey()))) return false;
        return true;
    }

    private static String bare(String name) {
        return name.startsWith("minecraft:") ? name.substring(10) : name;
    }

    private void add(List<BlockLook.Quad> out, JsonObject variant, int tint, boolean leaves) throws IOException {
        Map<String, String> tex = new HashMap<>();
        JsonArray elements = null;
        String model = bare(variant.get("model").getAsString());
        while (model != null) {
            Path f = RES.resolve("models/" + model + ".json");
            if (!Files.exists(f)) break;
            JsonObject m = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
            if (m.has("textures")) {
                for (var e : m.getAsJsonObject("textures").entrySet()) {
                    JsonElement v = e.getValue();
                    tex.putIfAbsent(e.getKey(), v.isJsonObject() ? v.getAsJsonObject().get("sprite").getAsString() : v.getAsString());
                }
            }
            if (elements == null && m.has("elements")) elements = m.getAsJsonArray("elements");
            model = m.has("parent") ? bare(m.get("parent").getAsString()) : null;
        }
        if (elements == null) return;
        int rx = variant.has("x") ? variant.get("x").getAsInt() / 90 : 0, ry = variant.has("y") ? variant.get("y").getAsInt() / 90 : 0;
        boolean lock = variant.has("uvlock") && variant.get("uvlock").getAsBoolean();
        for (JsonElement el : elements) {
            JsonObject o = el.getAsJsonObject();
            double[] a = vec(o.getAsJsonArray("from")), b = vec(o.getAsJsonArray("to"));
            for (var e : o.getAsJsonObject("faces").entrySet()) {
                int d = Arrays.asList(DIRS).indexOf(e.getKey());
                JsonObject f = e.getValue().getAsJsonObject();
                String name = f.get("texture").getAsString();
                for (int hop = 0; hop < 8 && tex.containsKey(name.replace("#", "")); hop++) name = tex.get(name.replace("#", ""));
                BlockLook.Tex t = tex(RES.resolve("textures/" + bare(name) + ".png"), f.has("tintindex") ? tint : 0xFFFFFFFF, leaves);
                out.add(quad(a, b, d, f, o.has("rotation") ? o.getAsJsonObject("rotation") : null, rx, ry, lock, t));
            }
        }
    }

    private static double[] vec(JsonArray a) {
        return new double[]{a.get(0).getAsDouble() / 16, a.get(1).getAsDouble() / 16, a.get(2).getAsDouble() / 16};
    }

    /** The u and v (0 to 1) a place on a face has when the model names none. */
    private static double[] place(int d, double x, double y, double z) {
        return switch (d) {
            case 0 -> new double[]{1 - z, 1 - y};
            case 1 -> new double[]{z, 1 - y};
            case 2 -> new double[]{x, z};
            case 3 -> new double[]{x, 1 - z};
            case 4 -> new double[]{x, 1 - y};
            default -> new double[]{1 - x, 1 - y};
        };
    }

    private static BlockLook.Quad quad(double[] a, double[] b, int d, JsonObject f, JsonObject rot, int rx, int ry, boolean lock, BlockLook.Tex t) {
        int axis = d / 2, u = (axis + 1) % 3, v = (axis + 2) % 3;
        double[][] c = new double[4][];
        for (int k = 0; k < 4; k++) {
            double[] p = new double[3];
            p[axis] = d % 2 == 0 ? b[axis] : a[axis];
            p[u] = k == 1 || k == 2 ? b[u] : a[u];
            p[v] = k >= 2 ? b[v] : a[v];
            c[k] = p;
        }
        double[][] uv = new double[4][];
        double u0 = 9, v0 = 9, u1 = -9, v1 = -9;
        for (int k = 0; k < 4; k++) {
            uv[k] = place(d, c[k][0], c[k][1], c[k][2]);
            u0 = Math.min(u0, uv[k][0]);
            v0 = Math.min(v0, uv[k][1]);
            u1 = Math.max(u1, uv[k][0]);
            v1 = Math.max(v1, uv[k][1]);
        }
        if (f.has("uv")) {
            JsonArray w = f.getAsJsonArray("uv");
            int turn = f.has("rotation") ? f.get("rotation").getAsInt() / 90 : 0;
            for (int k = 0; k < 4; k++) {
                double s = u1 > u0 ? (uv[k][0] - u0) / (u1 - u0) : 0, q = v1 > v0 ? (uv[k][1] - v0) / (v1 - v0) : 0;
                for (int i = 0; i < turn; i++) {
                    double keep = s;
                    s = q;
                    q = 1 - keep;
                }
                uv[k] = new double[]{(w.get(0).getAsDouble() + (w.get(2).getAsDouble() - w.get(0).getAsDouble()) * s) / 16, (w.get(1).getAsDouble() + (w.get(3).getAsDouble() - w.get(1).getAsDouble()) * q) / 16};
            }
        }
        if (rot != null && rot.has("angle")) {
            double[] o = vec(rot.getAsJsonArray("origin"));
            double ang = Math.toRadians(rot.get("angle").getAsDouble()), grow = rot.has("rescale") && rot.get("rescale").getAsBoolean() ? 1 / Math.cos(ang) : 1;
            int ax = "xyz".indexOf(rot.get("axis").getAsString()), p = (ax + 1) % 3, q = (ax + 2) % 3;
            for (double[] w : c) {
                double m = (w[p] - o[p]) * grow, n = (w[q] - o[q]) * grow;
                w[p] = o[p] + m * Math.cos(ang) - n * Math.sin(ang);
                w[q] = o[q] + m * Math.sin(ang) + n * Math.cos(ang);
            }
        }
        double[] n = {N[d][0], N[d][1], N[d][2]};
        for (int i = 0; i < rx; i++) {
            for (double[] w : c) turnX(w, 0.5);
            turnX(n, 0);
        }
        for (int i = 0; i < ry; i++) {
            for (double[] w : c) turnY(w, 0.5);
            turnY(n, 0);
        }
        int dir = 0;
        for (int k = 0; k < 6; k++) if (Math.abs(n[0] - N[k][0]) + Math.abs(n[1] - N[k][1]) + Math.abs(n[2] - N[k][2]) < 0.1) dir = k;
        float[] ps = new float[12], us = new float[8];
        for (int k = 0; k < 4; k++) {
            if (lock && rx + ry > 0) uv[k] = place(dir, c[k][0], c[k][1], c[k][2]);
            for (int i = 0; i < 3; i++) ps[k * 3 + i] = (float) c[k][i];
            us[k * 2] = (float) uv[k][0];
            us[k * 2 + 1] = (float) uv[k][1];
        }
        return new BlockLook.Quad(ps, us, t, dir);
    }

    /** A quarter turn about the x axis as the game's {@code "x": 90} makes it (up goes to north). */
    private static void turnX(double[] w, double o) {
        double y = w[1] - o, z = w[2] - o;
        w[1] = o + z;
        w[2] = o - y;
    }

    /** A quarter turn clockwise seen from above ({@code "y": 90}: north goes to east). */
    private static void turnY(double[] w, double o) {
        double x = w[0] - o, z = w[2] - o;
        w[0] = o - z;
        w[2] = o + x;
    }

    private static int tint(String id) {
        if (id.startsWith("birch")) return 0xFF80A755;
        if (id.startsWith("spruce")) return 0xFF619961;
        return id.endsWith("_leaves") || id.equals("vine") ? 0xFF77AB2F : 0xFF91BD59;
    }

    private BlockLook.Tex tex(Path file, int tint, boolean solid) {
        return textures.computeIfAbsent(file + "#" + tint + solid, k -> {
            try {
                BufferedImage im = ImageIO.read(file.toFile());
                int w = im.getWidth(), h = file.toString().contains("/entity/") ? im.getHeight() : Math.min(im.getHeight(), w);
                int[] px = new int[w * h];
                long r = 0, g = 0, b = 0, n = 0;
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        int c = im.getRGB(x, y);
                        c = c & 0xFF000000 | ((c >> 16) & 255) * ((tint >> 16) & 255) / 255 << 16 | ((c >> 8) & 255) * ((tint >> 8) & 255) / 255 << 8 | (c & 255) * (tint & 255) / 255;
                        px[y * w + x] = c;
                        if ((c >>> 24) < 128) continue;
                        r += (c >> 16) & 255;
                        g += (c >> 8) & 255;
                        b += c & 255;
                        n++;
                    }
                }
                n = Math.max(1, n);
                int avg = 0xFF000000 | (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
                int dark = 0xFF000000 | (int) (r / n * 0.45) << 16 | (int) (g / n * 0.45) << 8 | (int) (b / n * 0.45);
                if (solid) for (int i = 0; i < px.length; i++) if ((px[i] >>> 24) < 128) px[i] = dark;
                return new BlockLook.Tex(w, h, px, avg);
            } catch (IOException | RuntimeException e) {
                System.out.println("PONDER no texture " + file);
                return BlockLook.Tex.flat(0xFFFF00FF);
            }
        });
    }
}
