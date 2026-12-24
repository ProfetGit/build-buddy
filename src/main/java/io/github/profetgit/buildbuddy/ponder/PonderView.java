package io.github.profetgit.buildbuddy.ponder;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.profetgit.buildbuddy.BuildBuddy;
import io.github.profetgit.buildbuddy.ui.PreviewRaster;
import io.github.profetgit.buildbuddy.ui.GuiTex;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/**
 * The picture of a lesson in a rectangle of the screen. {@link StageRaster} draws it on a worker thread at one sample per screen
 * pixel, twice over in each direction and averaged (smooth edges); the game's frame only copies the finished picture into a
 * texture. The picture comes a frame or two after the snapshot it shows, so the cursor and the labels are placed from the
 * snapshot and camera the picture was made from, never from a newer one, and stay on the blocks they point at.
 */
public final class PonderView {
    /** More samples than this and the smoothing is left out. */
    private static final long MAX_SAMPLES = 6_000_000L;

    /** A finished picture: pixels in the texture's byte order, the snapshot and camera it shows, its text marks in samples, and its size. */
    private record Shown(int[] abgr, int tw, int th, int ss, int res, Snapshot snap, StageRaster.Camera cam, List<StageRaster.TextMark> marks, Scene scene) {
    }

    /** A smoothed picture that takes longer than this while the lesson plays is drawn without the smoothing. */
    private static final double SLOW_MS = 30;
    /** What a sample costs on this computer, measured as pictures are made; the first ones, before the code is warm, do not count. */
    private static volatile double nsPerSample;
    private static final java.util.concurrent.atomic.AtomicInteger MEASURED = new java.util.concurrent.atomic.AtomicInteger();
    private static final int WARM = 30;

    private boolean coarse;
    private final Minecraft mc;
    private final StageRaster raster = new StageRaster();
    private final AtomicBoolean busy = new AtomicBoolean();
    private volatile @Nullable Shown shown;
    private volatile int seq;
    private int uploadedSeq = -1;
    private volatile Request wanted, last;
    private GuiTex texture;
    private int texW, texH;
    private long rendered;
    private double renderNs;
    private long drawnFrames;

    private record Request(Scene scene, Snapshot snap, int tw, int th, int ss, int res) {
    }

    public PonderView(Minecraft mc) {
        this.mc = mc;
    }

    /**
     * Draws the picture of a snapshot into a rectangle (GUI units). Asks the worker for a new picture when the snapshot or the size
     * changed; draws the newest one that is ready meanwhile. While the lesson is moving on a slow computer the edges go without
     * smoothing, so it still runs smoothly; a still picture always gets it.
     */
    public void draw(GuiGraphicsExtractor g, Scene scene, Snapshot snap, boolean moving, int x, int y, int w, int h) {
        warm(scene);
        int res = (int) Math.max(1, Math.round(mc.getWindow().getGuiScale()));
        int tw = Math.max(8, w * res), th = Math.max(8, h * res);
        long samples = (long) tw * th * 4;
        double ms = nsPerSample * samples / 1e6;
        coarse = coarse ? ms > SLOW_MS * 0.6 : ms > SLOW_MS;
        int ss = samples > MAX_SAMPLES || moving && coarse ? 1 : 2;
        Request req = new Request(scene, snap, tw, th, ss, res);
        Request prev = last;
        if (prev == null || prev.scene != scene || prev.snap.t != snap.t || prev.tw != tw || prev.th != th || prev.res != res || prev.ss != ss) request(req);
        Shown sh = shown;
        drawnFrames++;
        if (sh == null) return;
        if (seq != uploadedSeq) upload(sh);
        if (texture != null) texture.draw(g, x, y, w, h, texW, texH);
    }

    /** A small picture of one group of the lesson: the samples when the worker is done, then its texture. */
    private static final class Portrait {
        volatile int @Nullable [] abgr;
        @Nullable GuiTex tex;
    }

    private static final int PORTRAIT = 128;
    private final java.util.Map<String, Portrait> portraits = new java.util.HashMap<>();

    /** Draws the picture of a group ("ghost", "card1"...) in a square; false while it is not made yet, or when the lesson has no such group. */
    boolean portrait(GuiGraphicsExtractor g, Scene scene, String group, int x, int y, int size) {
        Scene.Group gr = scene.group(group);
        if (gr == null) return false;
        Portrait p = portraits.get(group);
        if (p == null) {
            Portrait made = new Portrait();
            portraits.put(group, made);
            Util.backgroundExecutor().execute(() -> {
                try {
                    int[] px = new StageRaster().portrait(scene, gr, PonderLooks.INSTANCE, PORTRAIT * 3);
                    made.abgr = resolve(new PreviewRaster.Frame(PORTRAIT * 3, PORTRAIT * 3, px, new int[0]), 3, PORTRAIT, PORTRAIT);
                } catch (RuntimeException e) {
                    BuildBuddy.LOG.error("A lesson's small picture could not be drawn", e);
                }
            });
            return false;
        }
        if (p.tex == null) {
            int[] px = p.abgr;
            if (px == null) return false;
            NativeImage img = new NativeImage(PORTRAIT, PORTRAIT, true);
            p.tex = new GuiTex(Identifier.fromNamespaceAndPath(BuildBuddy.MOD_ID, "ponder/card" + System.nanoTime()), "Build Buddy lesson card", img, true, false);
            GuiTex.fill(img, px, PORTRAIT, PORTRAIT);
            p.tex.upload();
        }
        p.tex.draw(g, x, y, size, size, PORTRAIT, PORTRAIT);
        return true;
    }

    /** The snapshot the picture on screen was made from (null before the first one is ready). */
    public @Nullable Snapshot shownSnapshot() {
        Shown sh = shown;
        return sh == null ? null : sh.snap;
    }

    /** Whether the picture on screen shows the newest snapshot asked for: for the demo. */
    public boolean current() {
        Shown sh = shown;
        Request l = last;
        return sh != null && l != null && sh.snap == l.snap && !busy.get();
    }

    /** A point of the world as a spot of the picture in GUI units from its top left (x, y) and its depth, or null when there is no picture yet. */
    public double @Nullable [] project(double wx, double wy, double wz) {
        Shown sh = shown;
        if (sh == null) return null;
        double[] p = sh.cam.project(wx, wy, wz);
        double k = sh.res * sh.ss;
        return new double[]{p[0] / k, p[1] / k, p[2]};
    }

    /** The text marks of the picture on screen, in GUI units from its top left. */
    public List<StageRaster.TextMark> labels() {
        Shown sh = shown;
        if (sh == null) return List.of();
        double k = sh.res * sh.ss;
        List<StageRaster.TextMark> out = new ArrayList<>(sh.marks.size());
        for (StageRaster.TextMark m : sh.marks) out.add(new StageRaster.TextMark(m.x() / k, m.y() / k, m.text(), m.color(), m.anchor(), m.alpha(), m.boxed()));
        return out;
    }

    /** Average milliseconds a picture took to make, for the demo's numbers. */
    public double averageMs() {
        return rendered == 0 ? 0 : renderNs / rendered / 1e6;
    }

    public long picturesMade() {
        return rendered;
    }

    // ---- the worker

    private static final java.util.Set<String> WARMED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * The first time a lesson opens, tiny pictures from all over it are drawn beside the real ones and thrown away. Java makes code fast
     * only after it has run a lot, and each kind of thing a lesson shows is code of its own, so without this the first seconds stutter.
     */
    private static void warm(Scene scene) {
        if (!WARMED.add(scene.id)) return;
        Util.backgroundExecutor().execute(() -> {
            StageRaster r = new StageRaster();
            for (int i = 0; i < 90; i++) {
                try {
                    r.render(scene, Evaluator.at(scene, scene.duration * (i * 7 % 90) / 90), PonderLooks.INSTANCE, 256, 144, 1);
                } catch (RuntimeException e) {
                    return;
                }
            }
        });
    }

    private void request(Request req) {
        wanted = req;
        last = req;
        if (!busy.compareAndSet(false, true)) return;
        work();
    }

    private void work() {
        Util.backgroundExecutor().execute(() -> {
            Request r = wanted;
            try {
                long t0 = System.nanoTime();
                int w = r.tw * r.ss, h = r.th * r.ss;
                int[] px = raster.render(r.scene, r.snap, PonderLooks.INSTANCE, w, h, (double) r.res * r.ss);
                int[] out = resolve(new PreviewRaster.Frame(w, h, px, new int[0]), r.ss, r.tw, r.th);
                List<StageRaster.TextMark> marks = new ArrayList<>(raster.labels());
                shown = new Shown(out, r.tw, r.th, r.ss, r.res, r.snap, raster.lastCamera(), marks, r.scene);
                seq++;
                rendered++;
                long took = System.nanoTime() - t0;
                renderNs += took;
                int n = MEASURED.incrementAndGet();
                double per = took / (double) ((long) w * h);
                if (n == WARM) nsPerSample = per;
                else if (n > WARM) nsPerSample += (per - nsPerSample) * 0.06;
            } catch (RuntimeException e) {
                BuildBuddy.LOG.error("A lesson picture could not be drawn", e);
            } finally {
                busy.set(false);
                // a newer request came in while this one was drawn
                if (wanted != r && busy.compareAndSet(false, true)) work();
            }
        });
    }

    /** Averages the samples of each pixel and puts the colours in the texture's order (ABGR), on several threads. */
    private static int[] resolve(PreviewRaster.Frame f, int ss, int tw, int th) {
        int[] out = PreviewRaster.resolveArgb(f, ss, tw, th);
        java.util.stream.IntStream.range(0, th).parallel().forEach(yy -> {
            for (int xx = 0; xx < tw; xx++) {
                int c = out[yy * tw + xx];
                out[yy * tw + xx] = c & 0xFF00FF00 | (c & 255) << 16 | (c >> 16) & 255;
            }
        });
        return out;
    }

    private void upload(Shown sh) {
        if (texture == null || texW != sh.tw || texH != sh.th) {
            close();
            NativeImage img = new NativeImage(sh.tw, sh.th, true);
            texture = new GuiTex(Identifier.fromNamespaceAndPath(BuildBuddy.MOD_ID, "ponder/" + System.nanoTime()), "Build Buddy lesson", img, true, false);
            texW = sh.tw;
            texH = sh.th;
        }
        NativeImage img = texture.pixels();
        if (img == null) return;
        GuiTex.fill(img, sh.abgr, sh.tw, sh.th);
        texture.upload();
        uploadedSeq = seq;
    }

    /** Releases the texture; the view can be used again after (it makes a new one). */
    public void close() {
        if (texture != null) texture.close();
        texture = null;
        for (Portrait p : portraits.values()) if (p.tex != null) p.tex.close();
        portraits.clear();
    }
}
