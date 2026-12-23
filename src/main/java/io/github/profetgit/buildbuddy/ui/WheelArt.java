package io.github.profetgit.buildbuddy.ui;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.profetgit.buildbuddy.BuildBuddy;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * The picture of the tool wheel, made at run time for however many tools there are: a ring cut into equal segments by fine
 * lines (halfway between two icons), a hub, and the lit wedge for one segment. Drawn finer than the GUI with a smooth
 * sampler, so the circle is round and the lines are fine at any GUI scale; the wedge is turned to the hovered segment by
 * the screen. Remade only when the number of tools or the size changes.
 */
final class WheelArt {
    private static final Identifier BASE = Identifier.fromNamespaceAndPath(BuildBuddy.MOD_ID, "skin/wheel_base"), WEDGE = Identifier.fromNamespaceAndPath(BuildBuddy.MOD_ID, "skin/wheel_wedge");
    private static Skin.Smooth baseTex, wedgeTex;
    private static int builtN = -1, builtSize = -1, texels;

    /** Texels per GUI unit: the wheel is the one round thing, so it is drawn finer than the pixel art and smoothed. */
    private static final int DENSITY = 4;
    private static final int INK = 0x081220, PANEL = 0x0E2A47, DEEP = 0x0A1B30, LINE = 0xE8F6FF, CYAN = 0x7FE3FF, DIM = 0x8BB6D8, BLUE = 0x2C66C9;

    private WheelArt() {
    }

    /** Radius of the hub, in GUI units, for a wheel of this diameter. */
    static double hub(int size) {
        return size / 2.0 * 0.4375;
    }

    static double outer(int size) {
        return size / 2.0 - 1;
    }

    private static java.util.concurrent.CompletableFuture<NativeImage> paintedBase, paintedWedge;
    private static int paintingN = -1, paintingSize = -1;

    /** Paints the wheel in the background before it is asked for, so that opening it the first time does not hold up a frame. */
    static void prepare(int n, int size) {
        if (n == builtN && size == builtSize || n == paintingN && size == paintingSize) return;
        dropPainted();
        paintingN = n;
        paintingSize = size;
        paintedBase = java.util.concurrent.CompletableFuture.supplyAsync(() -> paint(n, size, DENSITY, false));
        paintedWedge = java.util.concurrent.CompletableFuture.supplyAsync(() -> paint(n, size, DENSITY, true));
    }

    private static void dropPainted() {
        if (paintedBase != null) paintedBase.thenAccept(NativeImage::close);
        if (paintedWedge != null) paintedWedge.thenAccept(NativeImage::close);
        paintedBase = paintedWedge = null;
        paintingN = paintingSize = -1;
    }

    static void ensure(int n, int size) {
        if (n == builtN && size == builtSize && baseTex != null) return;
        close();
        prepare(n, size);
        int r = DENSITY;
        texels = size * r;
        Minecraft mc = Minecraft.getInstance();
        baseTex = new Skin.Smooth("Build Buddy wheel", paintedBase.join(), false);
        wedgeTex = new Skin.Smooth("Build Buddy wheel wedge", paintedWedge.join(), false);
        mc.getTextureManager().register(BASE, baseTex);
        mc.getTextureManager().register(WEDGE, wedgeTex);
        // the textures own the pictures now
        paintedBase = paintedWedge = null;
        paintingN = paintingSize = -1;
        builtN = n;
        builtSize = size;
    }

    static void close() {
        if (baseTex != null) {
            Minecraft.getInstance().getTextureManager().release(BASE);
            Minecraft.getInstance().getTextureManager().release(WEDGE);
            baseTex = null;
            wedgeTex = null;
        }
        builtN = -1;
    }

    static void drawBase(GuiGraphicsExtractor g, int x, int y, int size, float alpha) {
        draw(g, BASE, x, y, size, alpha);
    }

    /** The lit wedge for segment 0 (straight up); the screen turns it. */
    static void drawWedge(GuiGraphicsExtractor g, int x, int y, int size, float alpha) {
        draw(g, WEDGE, x, y, size, alpha);
    }

    private static void draw(GuiGraphicsExtractor g, Identifier id, int x, int y, int size, float alpha) {
        if (alpha <= 0.003f) return;
        int color = ((int) (Math.min(1f, alpha) * 255) << 24) | 0xFFFFFF;
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0f, 0f, size, size, texels, texels, texels, texels, color);
    }

    // ---- painting

    /** Coverage of a shape from its signed distance in texels: 1 inside, 0 outside, a one-texel ramp across the edge. */
    private static double cov(double distTexels) {
        return Math.max(0, Math.min(1, 0.5 - distTexels));
    }

    /** Layers a colour with an opacity over a pixel held as non-premultiplied {r, g, b, a}. */
    private static void over(double[] px, int rgb, double a) {
        if (a <= 0) return;
        double ra = ((rgb >> 16) & 255) / 255.0, ga = ((rgb >> 8) & 255) / 255.0, ba = (rgb & 255) / 255.0;
        double outA = a + px[3] * (1 - a);
        px[0] = (ra * a + px[0] * px[3] * (1 - a)) / outA;
        px[1] = (ga * a + px[1] * px[3] * (1 - a)) / outA;
        px[2] = (ba * a + px[2] * px[3] * (1 - a)) / outA;
        px[3] = outA;
    }

    private static NativeImage paint(int n, int size, int density, boolean wedge) {
        int t = size * density;
        NativeImage img = new NativeImage(t, t, true);
        double rOut = outer(size), rIn = hub(size), step = WheelGeometry.step(n);
        double[] px = new double[4];
        for (int j = 0; j < t; j++) {
            for (int i = 0; i < t; i++) {
                double x = (i + 0.5 - t / 2.0) / density, y = (j + 0.5 - t / 2.0) / density;
                double r = Math.hypot(x, y);
                // clockwise from straight up, signed (-pi..pi) for the wedge
                double theta = Math.atan2(x, -y);
                px[0] = px[1] = px[2] = px[3] = 0;
                if (wedge) paintWedge(px, r, theta, rIn, rOut, step, density);
                else paintBase(px, r, theta, rIn, rOut, step, density);
                int a = (int) Math.round(px[3] * 255);
                int rr = (int) Math.round(px[0] * 255), gg = (int) Math.round(px[1] * 255), bb = (int) Math.round(px[2] * 255);
                img.setPixel(i, j, a << 24 | rr << 16 | gg << 8 | bb);
            }
        }
        return img;
    }

    /** A line of a width (GUI units) centred on a signed distance of zero. */
    private static double line(double dist, double width, int density) {
        return cov((Math.abs(dist) - width / 2) * density);
    }

    private static void paintBase(double[] px, double r, double theta, double rIn, double rOut, double step, int d) {
        double ring = cov(Math.max(r - rOut, rIn - r) * d);
        // the dark outline every panel has
        over(px, INK, cov(Math.max(r - (rOut + 1), rIn - r) * d));
        over(px, PANEL, 0.96 * ring);
        // lit from above, like the top edge of the panels
        over(px, 0x4A9ACC, 0.14 * ring * Math.max(0, Math.cos(theta)));
        // the hub
        over(px, DEEP, 0.97 * cov((r - rIn) * d));
        // fine rings: an outer double line and the hub's edge
        over(px, CYAN, 0.95 * line(r - (rOut - 0.5), 1.0, d));
        over(px, DIM, 0.4 * line(r - (rOut - 3), 0.4, d));
        over(px, CYAN, 0.95 * line(r - rIn, 1.0, d));
        over(px, DIM, 0.35 * line(r - (rIn - 3), 0.4, d));
        // the lines between segments: halfway between two icons
        double m = ((theta - step / 2) % step + step) % step;
        double angular = Math.min(m, step - m);
        double perp = r * Math.sin(angular);
        double radial = cov(Math.max(rIn - r, r - (rOut - 0.35)) * d);
        over(px, CYAN, 0.85 * line(perp, 0.55, d) * radial);
        // a short heavier tick at the rim, like the marks on a dial
        double tick = cov(Math.max(r - (rOut - 0.35), (rOut - 3.4) - r) * d);
        over(px, LINE, 0.95 * line(perp, 1.0, d) * tick);
    }

    private static void paintWedge(double[] px, double r, double theta, double rIn, double rOut, double step, int d) {
        double dAng = r * Math.sin(Math.max(-Math.PI / 2, Math.min(Math.PI / 2, Math.abs(theta) - step / 2)));
        // the wedge is the segment pulled in a hair so the lines between segments stay visible around it
        double dist = Math.max(Math.max(r - (rOut - 0.35), rIn - r), dAng);
        // a point past a quarter turn from the wedge is never inside it
        if (Math.abs(theta) > step / 2 + Math.PI / 2) dist = Math.max(dist, 10);
        double fill = cov(dist * d);
        over(px, BLUE, fill);
        // brighter toward the rim, so the wedge glows outward
        over(px, 0x80B4FA, 0.45 * fill * Math.max(0, (r - rIn) / (rOut - rIn)));
        over(px, LINE, 0.95 * line(dist + 0.5, 1.0, d));
    }
}
