package io.github.profetgit.buildbuddy.ponder;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.profetgit.buildbuddy.ui.BaseScreen;
import io.github.profetgit.buildbuddy.ui.Chips;
import io.github.profetgit.buildbuddy.ui.LessonActions;
import io.github.profetgit.buildbuddy.ui.Motion;
import io.github.profetgit.buildbuddy.ui.Settings;
import io.github.profetgit.buildbuddy.ui.Sfx;
import io.github.profetgit.buildbuddy.ui.Skin;
import io.github.profetgit.buildbuddy.ui.Ui;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * "How it works": one lesson playing in a panel. The picture is {@link PonderView}; under it the caption of the step, the cursor
 * chips of that moment (the same pictures as in the game), a scrub bar with a tick at every step, and the buttons. Space plays and
 * pauses, Left and Right (or the mouse wheel) go to the step before and after, R starts over, Enter is Try it, Esc leaves. Opened the first time a tool
 * is used it ends in Try it or Skip, and both start the tool (it was asked for); opened again from a ? it ends in Try it or Close,
 * and Close starts nothing.
 */
public final class PonderScreen extends BaseScreen {
    public enum Mode { FIRST_USE, REPLAY }

    /** Dev scenes only: a lesson filmed frame by frame does not say it is paused. */
    public static boolean filming;
    private static final int PAD = 10, CTL_H = 18, SKIP_W = 56, TRY_W = 64;

    private final Scene scene;
    private final Player player;
    private final Mode mode;
    private final Runnable tryIt;
    private final String why;
    private final PonderView view;
    private final @Nullable Screen parent;
    private boolean leaving;
    private final long openedNs = System.nanoTime();
    private final Map<String, int[]> rects = new HashMap<>();
    private Snapshot snap;
    private double snapT = -1;
    private String down = "";
    private boolean scrubbing;

    /** @param why the reason Try it cannot be used now, or empty */
    public PonderScreen(Scene scene, Mode mode, Runnable tryIt, String why) {
        this(scene, mode, tryIt, why, null);
    }

    /** @param parent the screen to go back to when the lesson is closed (the Help list), or null for the game */
    public PonderScreen(Scene scene, Mode mode, Runnable tryIt, String why, @Nullable Screen parent) {
        super(Component.literal(scene.title));
        this.parent = parent;
        this.scene = scene;
        this.mode = mode;
        this.tryIt = tryIt;
        this.why = why == null ? "" : why;
        this.player = new Player(scene, Motion.reduced());
        this.view = new PonderView(net.minecraft.client.Minecraft.getInstance());
    }

    public Player player() {
        return player;
    }

    public PonderView view() {
        return view;
    }

    public Scene scene() {
        return scene;
    }

    /** Dev demo: the middle of a named control ("try", "skip", "play", "next", "prev", "restart", "speed", "view", "scrub"), or null. */
    public int @Nullable [] anchor(String name) {
        int[] r = rects.get(name);
        return r == null ? null : new int[]{r[0] + r[2] / 2, r[1] + r[3] / 2};
    }

    /** Dev demo: a point of the scrub bar a fraction of the way along. */
    public int @Nullable [] scrubAt(double fraction) {
        int[] r = rects.get("scrub");
        return r == null ? null : new int[]{r[0] + 3 + (int) Math.round((r[2] - 7) * fraction), r[1] + r[3] / 2};
    }

    @Override
    protected void init() {
        Sfx.play(Sfx.OPEN);
    }

    @Override
    public void removed() {
        view.close();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Closing goes back to where the lesson was opened from (the Help list), unless a tool is being started: that goes to the game. */
    @Override
    public void onClose() {
        minecraft.gui.setScreen(leaving ? null : parent);
    }

    @Override
    protected void drawBackground(GuiGraphicsExtractor g) {
        g.fillGradient(0, 0, width, height, 0x50000000, 0x90000000);
    }

    // ---- layout

    private record Lay(int px, int py, int pw, int ph, int vx, int vy, int vw, int vh, int titleY, int capY, int capH, int ctlY, int btnY, boolean compact, boolean oneRow) {
    }

    private Lay layout() {
        boolean compact = height < 250;
        int availH = height - 8;
        // the panel is always as wide as the screen allows, so the words wrap the same whatever the picture's size
        int pw = Math.max(232, Math.min(width - 16, 560));
        int textW = pw - 2 * PAD;
        // the caption area holds the longest caption of the lesson (a title line, and up to three of words)
        int capH = (compact ? 0 : 11) + captionLines(textW) * 10 + 1;
        // on a wide panel the buttons share the row of the player's controls, and the picture gets the room
        boolean oneRow = !compact && pw >= 380;
        int fixed = (compact ? 8 : 24) + 6 + capH + 4 + (oneRow ? 0 : CTL_H + 6) + Ui.FOOT;
        int vh = Math.max(40, Math.min(textW * 9 / 16, availH - fixed));
        int vw = textW;
        int top = (height - (fixed + vh)) / 2;
        int px = (width - pw) / 2;
        int vx0 = (width - vw) / 2;
        int titleY = top + 5;
        int vy = top + (compact ? 8 : 24);
        int capY = vy + vh + 6;
        int ctlY = capY + capH + 4;
        int btnY = oneRow ? ctlY : ctlY + CTL_H + 6;
        int ph = btnY + Ui.FOOT - top;
        return new Lay(px, top, pw, ph, vx0, vy, vw, vh, titleY, capY, capH, ctlY, btnY, compact, oneRow);
    }

    private int capLinesWidth = -1, capLines;

    /** How many lines the longest caption (or the summary, when a lesson has none) takes at a width, at most three. */
    private int captionLines(int textW) {
        if (capLinesWidth != textW) {
            capLinesWidth = textW;
            int most = Ui.wrap(scene.summary, textW, 3).size();
            for (Scene.Caption c : scene.captions) most = Math.max(most, Ui.wrap(c.text(), textW, 3).size());
            capLines = Math.max(2, most);
        }
        return capLines;
    }

    // ---- drawing

    @Override
    protected void draw(GuiGraphicsExtractor g, int rawX, int rawY, float partial) {
        Motion.frame();
        int mx = Ui.mx(rawX), my = Ui.my(rawY);
        if (!scrubbing) player.update(Motion.dt());
        for (Scene.SoundCue cue : player.drainSounds()) io.github.profetgit.buildbuddy.ui.Sfx.play(cue.name(), cue.pitch(), cue.volume());
        double t = player.time();
        if (snap == null || t != snapT) {
            snap = player.snapshot();
            snapT = t;
        }
        Lay l = layout();
        rects.clear();
        double open = Motion.reduced() ? 1 : Math.min(1, (System.nanoTime() - openedNs) / 1e9 / 0.2);
        float inner = Ui.panelOpening(g, l.px, l.py, l.pw, l.ph, open);
        if (inner < 0.05f) return;
        // title and step counter
        if (!l.compact) {
            Ui.title(g, LessonActions.icon(scene.action), Ui.fit(scene.title, l.pw - 120), l.px + PAD, l.titleY, inner);
            String steps = (player.playing() || scrubbing || filming ? "" : "Paused   ") + "Step " + (snap.step + 1) + " of " + snap.steps;
            Ui.right(g, steps, l.px + l.pw - PAD, l.titleY + 4, Ui.withAlpha(Ui.DIM, inner));
            if (l.oneRow) drawAside(g, l, l.px + PAD + 28 + Ui.font().width(scene.title), l.px + l.pw - PAD - Ui.font().width(steps) - 12, mx, my, inner);
        }
        // the picture
        Ui.inset(g, l.vx - 1, l.vy - 1, l.vw + 2, l.vh + 2);
        rects.put("view", new int[]{l.vx, l.vy, l.vw, l.vh});
        view.draw(g, scene, snap, player.playing() || scrubbing, l.vx, l.vy, l.vw, l.vh);
        g.enableScissor(l.vx, l.vy, l.vx + l.vw, l.vy + l.vh);
        Snapshot shown = view.shownSnapshot();
        PonderPanels.draw(g, view, scene, snap.panels, l.vx, l.vy, l.vw, l.vh);
        drawLabels(g, l);
        if (shown != null && shown.cursor != null) drawCursor(g, l, shown.cursor);
        // the keys of the moment stand in the picture's corner, as the game's own hints stand over the world
        int chipPad = l.compact ? 4 : 8;
        drawChips(g, l.vx + chipPad, l.vy + l.vh - Chips.ROW_H - chipPad, inner);
        g.disableScissor();
        // a paused lesson says so (beside the step when there is a title row)
        if (l.compact && !player.playing() && !scrubbing && !filming) {
            Ui.notice(g, "Paused", l.vx + 6 + (Ui.font().width("Paused") + 14) / 2, l.vy + 6, Ui.DIM, inner);
        }
        drawCaption(g, l, inner);
        drawControls(g, l, mx, my, inner);
        drawButtons(g, l, mx, my, inner);
    }

    private void drawCaption(GuiGraphicsExtractor g, Lay l, float inner) {
        Scene.Caption c = snap.caption;
        String title = c == null ? scene.title : c.title();
        String text = c == null ? scene.summary : c.text();
        double since = c == null ? 1 : snap.t - c.t0(), until = c == null ? 1 : c.t1() - snap.t;
        float a = (float) Math.max(0, Math.min(1, Math.min(since / 0.25, until / 0.2)));
        if (Motion.reduced() || !player.playing()) a = 1f;
        a = Math.max(a, 0.001f) * inner;
        int y = l.capY;
        if (!l.compact && c != null && !title.isEmpty()) {
            Ui.text(g, Ui.fit(title, l.pw - 2 * PAD), l.px + PAD, y, Ui.withAlpha(Ui.CYAN, a));
        }
        int ty = l.compact || c == null || title.isEmpty() ? y : y + 11;
        for (String line : Ui.wrap(text, l.pw - 2 * PAD, 3)) {
            Ui.text(g, line, l.px + PAD, ty, Ui.withAlpha(Ui.WHITE, a));
            ty += 10;
        }
    }

    /** One under the other from the bottom up, so they stay clear of the stage in the middle. */
    private void drawChips(GuiGraphicsExtractor g, int x, int bottom, float alpha) {
        int y = bottom - (snap.chips.size() - 1) * (Chips.ROW_H + 2);
        for (Snapshot.ChipRow row : snap.chips) {
            Chips.draw(g, row.key(), row.action(), x, y, alpha, row.lit(), row.lit() ? Ui.WHITE : Ui.LINE);
            y += Chips.ROW_H + 2;
        }
    }

    private void drawLabels(GuiGraphicsExtractor g, Lay l) {
        for (StageRaster.TextMark m : view.labels()) {
            int w = Ui.font().width(m.text());
            // beside its point it keeps clear of what it names
            int x = (int) Math.round(l.vx + m.x()) - (m.anchor() == 0 ? w / 2 : m.anchor() < 0 ? w + 15 : -15);
            int y = (int) Math.round(l.vy + m.y()) - 4;
            x = Math.max(l.vx + 11, Math.min(l.vx + l.vw - 11 - w, x));
            y = Math.max(l.vy + 9, Math.min(l.vy + l.vh - 16, y));
            float a = (float) m.alpha();
            if (m.boxed()) {
                Ui.blit(g, "tooltip", x - 7, y - 5, w + 13, 17, a);
            }
            Ui.text(g, m.text(), x, y, Ui.withAlpha(0xFFFFFFFF, a));
        }
    }

    /** A spot the cursor points at, as GUI units from the picture's top left; null when it cannot be placed (no picture yet, no such panel). */
    private double @Nullable [] resolve(Lay l, Scene.Pt p) {
        return switch (p.kind()) {
            case Scene.Pt.WORLD -> view.project(p.at()[0], p.at()[1], p.at()[2]);
            case Scene.Pt.SCREEN -> new double[]{p.at()[0] * l.vw, p.at()[1] * l.vh};
            default -> {
                int[] a = PonderPanels.anchor(scene, snap, p.panel(), p.row(), l.vx, l.vy, l.vw, l.vh);
                yield a == null ? null : new double[]{a[0] - l.vx, a[1] - l.vy};
            }
        };
    }

    /** The mock pointer: the sprite with its tip on the spot, pressed a pixel down, with the corner-bracket ripple of a click round the spot. */
    private void drawCursor(GuiGraphicsExtractor g, Lay l, Snapshot.CursorView c) {
        double[] a = resolve(l, c.from()), b = c.to() == c.from() ? a : resolve(l, c.to());
        if (a == null) return;
        if (b == null) b = a;
        double gx = a[0] + (b[0] - a[0]) * c.k(), gy = a[1] + (b[1] - a[1]) * c.k();
        int x = (int) Math.round(l.vx + gx), y = (int) Math.round(l.vy + gy);
        float al = (float) c.alpha();
        if (c.clickAge() < 0.45 && !Motion.reduced()) {
            double k = c.clickAge() / 0.45;
            int r = 3 + (int) Math.round(9 * Motion.easeOut(k));
            bracket(g, x, y, r, Ui.withAlpha(Ui.CYAN, (float) (0.9 * (1 - k)) * al));
        }
        int sink = c.down() ? 1 : 0;
        Skin.pixel(g, "cursor", x - 3 + sink, y - 1 + sink, 16, 16, c.down() ? al * 0.9f : al);
    }

    private static void bracket(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
        int len = Math.max(2, r / 2);
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                int x = cx + sx * r, y = cy + sy * r;
                g.fill(Math.min(x, x - sx * len), y, Math.max(x, x - sx * len) + 1, y + 1, color);
                g.fill(x, Math.min(y, y - sy * len), x + 1, Math.max(y, y - sy * len) + 1, color);
            }
        }
    }

    private void drawControls(GuiGraphicsExtractor g, Lay l, int mx, int my, float inner) {
        // beside the buttons (which are a little taller) the controls stand on the same middle line
        int y = l.oneRow ? l.ctlY + (Ui.FOOT_H - CTL_H) / 2 : l.ctlY, x = l.px + PAD + (l.oneRow ? SKIP_W + 8 : 0);
        int right = l.px + l.pw - PAD - (l.oneRow ? TRY_W + 8 : 0);
        x = ctl(g, "restart", "restart", x, y, 20, mx, my, inner);
        x = ctl(g, "prev", "step_prev", x, y, 20, mx, my, inner);
        x = ctl(g, "play", player.playing() ? "pause" : "play", x, y, 20, mx, my, inner);
        x = ctl(g, "next", "step_next", x, y, 20, mx, my, inner);
        int speedW = 32;
        int sx = x + 4, sw = right - speedW - 4 - sx;
        boolean overScrub = Ui.inside(mx, my, sx, y, sw, CTL_H);
        rects.put("scrub", new int[]{sx, y, sw, CTL_H});
        Ui.slider(g, "pnd#scrub", sx, y + 4, sw, 8, player.time() / scene.duration, overScrub, scrubbing, snap.t);
        // a tick where each step begins
        for (int i = 1; i < scene.steps(); i++) {
            int tx = sx + 3 + (int) Math.round((sw - 7) * scene.stepStart(i) / scene.duration);
            g.fill(tx, y + 14, tx + 1, y + 17, Ui.withAlpha(Ui.DIM, inner));
        }
        int bx = right - speedW;
        rects.put("speed", new int[]{bx, y, speedW, CTL_H});
        Ui.button(g, "pnd#speed", bx, y, speedW, CTL_H, player.speed() > 0.75 ? "1x" : "0.5x", null, mx, my, down.equals("speed"), true);
    }

    private int ctl(GuiGraphicsExtractor g, String name, String icon, int x, int y, int w, int mx, int my, float inner) {
        rects.put(name, new int[]{x, y, w, CTL_H});
        Ui.button(g, "pnd#" + name, x, y, w, CTL_H, "", icon, mx, my, down.equals(name), true);
        return x + w + 2;
    }

    private void drawButtons(GuiGraphicsExtractor g, Lay l, int mx, int my, float inner) {
        int y = l.btnY;
        boolean first = mode == Mode.FIRST_USE;
        int skipW = SKIP_W, tryW = TRY_W;
        int sx = l.px + PAD, tx = l.px + l.pw - PAD - tryW;
        rects.put("skip", new int[]{sx, y, skipW, Ui.FOOT_H});
        Ui.button(g, "pnd#skip", sx, y, skipW, Ui.FOOT_H, first ? "Skip" : "Close", null, mx, my, down.equals("skip"), true);
        boolean can = why.isEmpty();
        rects.put("try", new int[]{tx, y, tryW, Ui.FOOT_H});
        Ui.mainButton(g, "pnd#try", tx, y, tryW, Ui.FOOT_H, "Try it", null, mx, my, down.equals("try"), can);
        if (l.oneRow) return;
        // between them: why Try it waits, or the switch that stops the lessons
        int mid0 = sx + skipW + 8, mid1 = tx - 8;
        if (!can) {
            List<String> lines = Ui.wrap(why, mid1 - mid0, 2);
            int ly = y + (Ui.FOOT_H + 1 - lines.size() * 9) / 2;
            for (String line : lines) {
                Ui.text(g, line, mid0, ly, Ui.withAlpha(Ui.WARN, inner));
                ly += 9;
            }
        } else if (first) {
            boolean on = !Settings.get().lessons;
            boolean over = Ui.inside(mx, my, mid0, y, mid1 - mid0, Ui.FOOT_H);
            rects.put("never", new int[]{mid0, y, mid1 - mid0, Ui.FOOT_H});
            Ui.checkbox(g, "pnd#never", mid0, y + 5, on, over);
            Ui.text(g, Ui.fit("Don't show lessons again", mid1 - mid0 - 15), mid0 + 15, y + 6, Ui.withAlpha(over ? Ui.WHITE : Ui.DIM, inner));
        }
    }

    /** On the wide panel, between the title and the step: why Try it waits, or the switch that stops the lessons. */
    private void drawAside(GuiGraphicsExtractor g, Lay l, int x0, int x1, int mx, int my, float inner) {
        if (!why.isEmpty()) {
            String line = Ui.fit(why, x1 - x0);
            Ui.right(g, line, x1, l.titleY + 4, Ui.withAlpha(Ui.WARN, inner));
        } else if (mode == Mode.FIRST_USE) {
            int w = Ui.font().width("Don't show lessons again") + 15, x = x1 - w;
            if (x < x0) return;
            boolean over = Ui.inside(mx, my, x, l.titleY, w, 16);
            rects.put("never", new int[]{x, l.titleY, w, 16});
            Ui.checkbox(g, "pnd#never", x, l.titleY + 3, !Settings.get().lessons, over);
            Ui.text(g, "Don't show lessons again", x + 15, l.titleY + 4, Ui.withAlpha(over ? Ui.WHITE : Ui.DIM, inner));
        }
    }

    // ---- input

    private String hit(int mx, int my) {
        for (Map.Entry<String, int[]> e : rects.entrySet()) {
            int[] r = e.getValue();
            if (!e.getKey().equals("view") && Ui.inside(mx, my, r[0], r[1], r[2], r[3])) return e.getKey();
        }
        int[] v = rects.get("view");
        return v != null && Ui.inside(mx, my, v[0], v[1], v[2], v[3]) ? "view" : "";
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        int mx = (int) event.x(), my = (int) event.y();
        String h = hit(mx, my);
        if (h.isEmpty()) return super.mouseClicked(event, doubleClick);
        down = h;
        Sfx.play(Sfx.PRESS);
        if (h.equals("scrub")) {
            scrubbing = true;
            scrubTo(mx);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (scrubbing) {
            scrubTo((int) event.x());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    private void scrubTo(int mx) {
        int[] r = rects.get("scrub");
        if (r == null) return;
        double f = (mx - r[0] - 3) / (double) Math.max(1, r[2] - 7);
        player.seek(Math.max(0, Math.min(1, f)) * scene.duration);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        String was = down;
        down = "";
        boolean wasScrubbing = scrubbing;
        scrubbing = false;
        if (wasScrubbing) return true;
        if (was.isEmpty()) return super.mouseReleased(event);
        int mx = (int) event.x(), my = (int) event.y();
        if (!hit(mx, my).equals(was)) return true;
        act(was);
        return true;
    }

    private void act(String name) {
        switch (name) {
            case "restart" -> player.restart();
            case "prev" -> player.previous();
            case "next" -> player.next();
            case "play", "view" -> player.toggle();
            case "speed" -> player.cycleSpeed();
            case "skip" -> skip();
            case "try" -> tryNow();
            case "never" -> {
                Settings.get().lessons = !Settings.get().lessons;
                Settings.changed();
            }
            default -> {
            }
        }
    }

    private void skip() {
        Sfx.play(Sfx.CLOSE);
        onClose();
        // the tool was asked for: skipping the lesson still starts it
        if (mode == Mode.FIRST_USE) tryIt.run();
    }

    private void tryNow() {
        if (!why.isEmpty()) {
            Sfx.play(Sfx.ERROR, 0.8f);
            return;
        }
        Sfx.play(Sfx.RELEASE);
        leaving = true;
        onClose();
        tryIt.run();
    }

    /** The wheel steps through the lesson: up goes back a step, down goes on. */
    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (scrollY > 0) player.previous();
        else if (scrollY < 0) player.next();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape()) {
            skip();
            return true;
        }
        if (event.isConfirmation()) {
            tryNow();
            return true;
        }
        int k = event.input();
        if (k == InputConstants.KEY_SPACE) {
            player.toggle();
            return true;
        }
        if (event.isLeft()) {
            player.previous();
            return true;
        }
        if (event.isRight()) {
            player.next();
            return true;
        }
        if (k == InputConstants.KEY_R) {
            player.restart();
            return true;
        }
        return super.keyPressed(event);
    }
}
