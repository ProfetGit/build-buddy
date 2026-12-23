package io.github.profetgit.buildbuddy.old;

//? if <1.21.9 {
/*import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/^*
 * The shapes the tools draw in the world (lines with a width in pixels, flat fills, labels). The game has these itself since
 * 1.21.11; here they are collected while the frame is prepared and drawn over the finished world, always on top: the fills,
 * then the lines, then the text, like the newer versions do.
 ^/
public final class Gizmos {
    private record Line(Vec3 a, Vec3 b, int color, float width) {
    }

    private record Quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
    }

    private record Text(String text, Vec3 pos, TextGizmo.Style style) {
    }

    /^* What a shape can be told after it was made; here every shape is on top already. ^/
    public static final class Shape {
        public Shape setAlwaysOnTop() {
            return this;
        }
    }

    private static final Shape SHAPE = new Shape();
    private static final List<Line> LINES = new ArrayList<>();
    private static final List<Quad> QUADS = new ArrayList<>();
    private static final List<Text> TEXTS = new ArrayList<>();
    private static final float NEAR = -0.05f;

    private Gizmos() {
    }

    public static Shape line(Vec3 a, Vec3 b, int argb, float width) {
        LINES.add(new Line(a, b, argb, width));
        return SHAPE;
    }

    public static Shape rect(Vec3 a, Vec3 b, Vec3 c, Vec3 d, GizmoStyle style) {
        if (style.fill() != 0) QUADS.add(new Quad(a, b, c, d, style.fill()));
        if (style.stroke() != 0 && style.strokeWidth() > 0) {
            line(a, b, style.stroke(), style.strokeWidth());
            line(b, c, style.stroke(), style.strokeWidth());
            line(c, d, style.stroke(), style.strokeWidth());
            line(d, a, style.stroke(), style.strokeWidth());
        }
        return SHAPE;
    }

    public static Shape cuboid(AABB box, GizmoStyle style) {
        Vec3[] v = new Vec3[8];
        for (int i = 0; i < 8; i++) v[i] = new Vec3((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ);
        if (style.fill() != 0) {
            int[][] sides = {{1, 3, 7, 5}, {0, 4, 6, 2}, {0, 2, 3, 1}, {4, 5, 7, 6}, {2, 6, 7, 3}, {0, 1, 5, 4}};
            for (int[] s : sides) QUADS.add(new Quad(v[s[0]], v[s[1]], v[s[2]], v[s[3]], style.fill()));
        }
        if (style.stroke() != 0 && style.strokeWidth() > 0) {
            for (int i = 0; i < 8; i++) {
                for (int bit = 1; bit < 8; bit <<= 1) if ((i & bit) == 0) line(v[i], v[i | bit], style.stroke(), style.strokeWidth());
            }
        }
        return SHAPE;
    }

    public static Shape billboardText(String text, Vec3 pos, TextGizmo.Style style) {
        TEXTS.add(new Text(text, pos, style));
        return SHAPE;
    }

    /^* Forgets what was collected (the start of a frame). ^/
    public static void begin() {
        LINES.clear();
        QUADS.clear();
        TEXTS.clear();
    }

    /^* Draws what was collected over the world that was just drawn; its projection is still the current one. ^/
    public static void draw(CameraRenderState cam) {
        if (cam == null || LINES.isEmpty() && QUADS.isEmpty() && TEXTS.isEmpty()) return;
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        Draw.pushModelView();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        try {
            if (!QUADS.isEmpty()) {
                BufferBuilder b = Draw.start();
                for (Quad q : QUADS) {
                    world(b, cam, q.a, q.color);
                    world(b, cam, q.b, q.color);
                    world(b, cam, q.c, q.color);
                    world(b, cam, q.d, q.color);
                }
                Draw.finish(b);
            }
            if (!LINES.isEmpty()) {
                RenderSystem.backupProjectionMatrix();
                RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
                try {
                    lines(cam, projection);
                } finally {
                    RenderSystem.restoreProjectionMatrix();
                }
            }
            if (!TEXTS.isEmpty()) texts(cam);
        } finally {
            begin();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            Draw.popModelView();
        }
    }

    /^* Each line becomes a thin rectangle on the screen, as wide in pixels as it asked for. ^/
    private static void lines(CameraRenderState cam, Matrix4f projection) {
        var window = Minecraft.getInstance().getWindow();
        float sw = window.getWidth(), sh = window.getHeight();
        BufferBuilder b = Draw.start();
        int n = 0;
        Vector4f p = new Vector4f(), q = new Vector4f();
        for (Line l : LINES) {
            toView(cam, l.a, p);
            toView(cam, l.b, q);
            if (p.z > NEAR && q.z > NEAR) continue;
            if (p.z > NEAR) p.lerp(q, (NEAR - p.z) / (q.z - p.z));
            else if (q.z > NEAR) q.lerp(p, (NEAR - q.z) / (p.z - q.z));
            projection.transform(p);
            projection.transform(q);
            float px = p.x / p.w, py = p.y / p.w, qx = q.x / q.w, qy = q.y / q.w;
            float dx = (qx - px) * sw, dy = (qy - py) * sh;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len < 1e-4f) continue;
            float ox = -dy / len * l.width / sw, oy = dx / len * l.width / sh;
            Draw.vertex(b, px + ox, py + oy, 0, l.color);
            Draw.vertex(b, px - ox, py - oy, 0, l.color);
            Draw.vertex(b, qx - ox, qy - oy, 0, l.color);
            Draw.vertex(b, qx + ox, qy + oy, 0, l.color);
            n++;
        }
        if (n > 0) Draw.finish(b);
        else Draw.drop(b);
    }

    private static void texts(CameraRenderState cam) {
        Font font = Minecraft.getInstance().font;
        MultiBufferSource.BufferSource out = Minecraft.getInstance().renderBuffers().bufferSource();
        for (Text t : TEXTS) {
            float s = t.style.scale() / 16f;
            Matrix4f m = new Matrix4f(cam.view)
                .translate((float) (t.pos.x - cam.pos.x), (float) (t.pos.y - cam.pos.y), (float) (t.pos.z - cam.pos.z))
                .rotate(cam.orientation)
                .scale(s, -s, s);
            font.drawInBatch(t.text, -font.width(t.text) / 2f, 0f, t.style.color(), false, m, out, Font.DisplayMode.SEE_THROUGH, 0, 0xF000F0);
        }
        out.endBatch();
    }

    private static void toView(CameraRenderState cam, Vec3 v, Vector4f out) {
        out.set((float) (v.x - cam.pos.x), (float) (v.y - cam.pos.y), (float) (v.z - cam.pos.z), 1f);
        cam.view.transform(out);
    }

    private static final Vector4f TMP = new Vector4f();

    private static void world(BufferBuilder b, CameraRenderState cam, Vec3 v, int color) {
        toView(cam, v, TMP);
        Draw.vertex(b, TMP.x, TMP.y, TMP.z, color);
    }
}
*///?}
