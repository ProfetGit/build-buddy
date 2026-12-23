package io.github.profetgit.buildbuddy.ui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Drawing the Build Buddy look: navy blueprint panels, white and cyan lines, from the pixel art of dev/ui/skin.lua and
 * dev/ui/icons.lua. Immediate mode: a screen calls these every frame with where the mouse is and what is
 * pressed, and the helpers ease each control between its looks (hover about 100 ms, press about 60 ms, a one-pixel spring
 * on release). Colours are the kit's.
 */
public final class Ui {
    public static final int WHITE = 0xFFFFFFFF, LINE = 0xFFE8F6FF, CYAN = 0xFF7FE3FF, DIM = 0xFF8BB6D8, NAVY = 0xFF0E2A47, DEEP = 0xFF0A1B30,
        GOOD = 0xFF6BE58F, WARN = 0xFFFFC857, BAD = 0xFFFF6B6B, OFF = 0xFF5E7C99;
    /** The panel's own fill, for fading a list out against it. */
    private static final int PAPER = 0x0E2A47;

    /** How visible what stands on the panel being drawn is: a panel that is still opening fades its controls in with its text. */
    private static float contents = 1f;

    private Ui() {
    }

    static void contents(float alpha) {
        contents = alpha;
    }

    public static Font font() {
        return Minecraft.getInstance().font;
    }

    public static void blit(GuiGraphicsExtractor g, String sprite, int x, int y, int w, int h) {
        blit(g, sprite, x, y, w, h, contents);
    }

    public static void blit(GuiGraphicsExtractor g, String sprite, int x, int y, int w, int h, float alpha) {
        if (alpha <= 0.003f) return;
        Skin.blit(g, sprite, x, y, w, h, alpha);
    }

    /** A sprite multiplied by a colour (ARGB). */
    public static void blitTint(GuiGraphicsExtractor g, String sprite, int x, int y, int w, int h, int color) {
        Skin.blit(g, sprite, x, y, w, h, color);
    }

    public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        blit(g, "panel", x, y, w, h, 1f);
    }

    public static void inset(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        blit(g, "inset", x, y, w, h);
    }

    /** The box round a text field: lit while the player types in it. */
    public static void field(GuiGraphicsExtractor g, String key, int x, int y, int w, int h, boolean focused) {
        inset(g, x, y, w, h);
        blit(g, "inset_on", x, y, w, h, contents * Motion.hover(key + "#field", focused));
    }

    /**
     * A panel that draws itself on (PRD 6b): the frame grows from the middle outward, quickly at first, and its contents
     * fade in once it is mostly there.
     *
     * @param progress 0 closed, 1 open
     * @return how visible the contents should be, 0 to 1
     */
    public static float panelOpening(GuiGraphicsExtractor g, int x, int y, int w, int h, double progress) {
        if (progress >= 1.0 || Motion.reduced()) {
            panel(g, x, y, w, h);
            contents = 1f;
            return 1f;
        }
        double e = Motion.easeOut(progress);
        int cw = Math.max(8, (int) (w * e)), ch = Math.max(8, (int) (h * Math.min(1, e * 1.25)));
        panel(g, x + (w - cw) / 2, y + (h - ch) / 2, cw, ch);
        contents = (float) Math.max(0, (progress - 0.55) / 0.45);
        return contents;
    }

    /**
     * A card of the HUD: it draws itself on like a panel, and goes by fading whole, frame and words together.
     *
     * @param shown how much of it is there, 0 to 1
     * @param leaving whether it is on its way out
     * @return how visible the contents should be, 0 to 1
     */
    public static float card(GuiGraphicsExtractor g, int x, int y, int w, int h, float shown, boolean leaving) {
        if (!leaving || Motion.reduced()) return panelOpening(g, x, y, w, h, Motion.reduced() ? 1 : Math.min(1.0, shown));
        blit(g, "panel", x, y, w, h, shown);
        contents = shown;
        return shown;
    }

    /** What stands in an empty text field: the hint, and before it the caret when the player can type. */
    public static void emptyField(GuiGraphicsExtractor g, String hint, int x, int y, boolean focused, float alpha) {
        text(g, hint, x, y, withAlpha(DIM, 0.75f * alpha));
        if (focused && System.nanoTime() / 300_000_000L % 2 == 0) g.fill(x - 2, y - 1, x - 1, y + 9, withAlpha(CYAN, alpha));
    }

    /** A panel's title with its tool's icon before it, for a header of 26 units: the text sits level with the middle of the icon. */
    public static void title(GuiGraphicsExtractor g, String icon, String title, int x, int y, float alpha) {
        icon(g, icon, x, y, false, 16, alpha);
        text(g, title, x + 21, y + 4, withAlpha(LINE, alpha));
    }

    /** The height of the buttons at the foot of a panel, and how far above the panel's bottom edge they start: as far from it as from the sides. */
    public static final int FOOT_H = 20, FOOT = 30;

    /** A small notice on its own dark chip, centred on {@code cx}; 17 units high. */
    public static void notice(GuiGraphicsExtractor g, String s, int cx, int y, int color, float alpha) {
        int w = font().width(s) + 14;
        blit(g, "tooltip", cx - w / 2, y, w, 17, alpha);
        text(g, s, cx - w / 2 + 7, y + 5, withAlpha(color, alpha));
    }

    /** A thin line across a panel, between two parts of it. */
    public static void rule(GuiGraphicsExtractor g, int x, int y, int w, float alpha) {
        g.fill(x, y, x + w, y + 1, withAlpha(0x2A5C8A, alpha));
    }

    /** The scroll bar of a list: a track the height of what shows and a thumb the share of it that does. */
    public static void scrollbar(GuiGraphicsExtractor g, int x, int y, int h, double scroll, double max, int contentHeight) {
        if (max <= 0) return;
        int th = Math.max(12, (int) ((long) h * h / Math.max(1, contentHeight)));
        blit(g, "scroll_track", x, y, 4, h);
        blit(g, "scroll_thumb", x, y + (int) Math.round((h - th) * Math.max(0, Math.min(1, scroll / max))), 4, th);
    }

    /** Fades a scrolled list into the panel at the end that has more of it, so a cut row reads as "there is more". */
    public static void fadeEnds(GuiGraphicsExtractor g, int x, int y, int w, int h, double scroll, double max) {
        int d = 10;
        float top = (float) Math.min(1, scroll / d), bottom = (float) Math.min(1, (max - scroll) / d);
        if (top > 0.02f) g.fillGradient(x, y, x + w, y + d, withAlpha(PAPER, top * contents), withAlpha(PAPER, 0));
        if (bottom > 0.02f) g.fillGradient(x, y + h - d, x + w, y + h, withAlpha(PAPER, 0), withAlpha(PAPER, bottom * contents));
    }

    // ---- text

    public static void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font(), s, x, y, color, false);
    }

    public static void centered(GuiGraphicsExtractor g, String s, int cx, int y, int color) {
        g.text(font(), s, cx - font().width(s) / 2, y, color, false);
    }

    public static void right(GuiGraphicsExtractor g, String s, int rx, int y, int color) {
        g.text(font(), s, rx - font().width(s), y, color, false);
    }

    /** A string cut to fit a width, with an ellipsis. */
    public static String fit(String s, int width) {
        Font f = font();
        if (f.width(s) <= width) return s;
        String ell = "...";
        int n = s.length();
        while (n > 1 && f.width(s.substring(0, n) + ell) > width) n--;
        return s.substring(0, Math.max(1, n)) + ell;
    }

    /** A string broken at spaces into at most {@code maxLines} lines of a width; the last line gets an ellipsis if the rest does not fit. */
    public static java.util.List<String> wrap(String s, int width, int maxLines) {
        java.util.List<String> out = new java.util.ArrayList<>();
        String rest = s.trim();
        while (!rest.isEmpty()) {
            if (out.size() + 1 == maxLines) {
                out.add(fit(rest, width));
                break;
            }
            if (font().width(rest) <= width) {
                out.add(rest);
                break;
            }
            int cut = rest.length();
            while (cut > 1 && font().width(rest.substring(0, cut)) > width) cut--;
            int space = rest.lastIndexOf(' ', cut);
            if (space > 0) cut = space;
            out.add(rest.substring(0, cut).trim());
            rest = rest.substring(cut).trim();
        }
        return out;
    }

    private static String tip = "";
    private static boolean tipTitled;
    private static int tipX, tipY;

    /** Asks for a tooltip by the pointer, its lines split by newlines; {@link #tooltips} draws it once the screen is done. */
    public static void tooltip(GuiGraphicsExtractor g, int mx, int my, String text) {
        tip = text;
        tipTitled = true;
        tipX = mx;
        tipY = my;
    }

    /** A tooltip that is one sentence over several lines, with no first line that stands for a title. */
    public static void sentence(GuiGraphicsExtractor g, int mx, int my, String text) {
        tooltip(g, mx, my, text);
        tipTitled = false;
    }

    /** The last thing a screen draws: the tooltip asked for in this frame, over everything else and always whole on the screen. */
    public static void tooltips(GuiGraphicsExtractor g) {
        if (tip.isEmpty()) return;
        String[] lines = tip.split("\n");
        tip = "";
        // a panel that is still opening has nothing to explain yet
        if (contents < 0.95f) return;
        int w = 0, h = lines.length * 10 + 8;
        for (String line : lines) w = Math.max(w, font().width(line));
        w += 13;
        int x = tipX + 12, y = tipY - 12;
        if (x + w > g.guiWidth() - 4) x = tipX - 8 - w;
        x = Math.max(4, Math.min(g.guiWidth() - 4 - w, x));
        y = Math.max(4, Math.min(g.guiHeight() - 4 - h, y));
        g.nextStratum();
        blit(g, "tooltip", x, y, w, h, 1f);
        for (int i = 0; i < lines.length; i++) text(g, lines[i], x + 7, y + 5 + i * 10, !tipTitled ? LINE : i == 0 ? WHITE : DIM);
    }

    // ---- controls

    public static boolean inside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    /**
     * A button. The caller owns the click: it passes whether the mouse is over it and whether it is held down, and acts on
     * the release. Eased between the three looks of the kit; the label sinks a pixel when pressed and springs back.
     *
     * @return whether the mouse is over it
     */
    public static boolean button(GuiGraphicsExtractor g, String key, int x, int y, int w, int h, String label, String icon, int mx, int my, boolean down, boolean enabled) {
        return button(g, key, x, y, w, h, label, icon, mx, my, down, enabled, "button_0");
    }

    /** The one button a screen is for: blue, so the eye finds it first. */
    public static boolean mainButton(GuiGraphicsExtractor g, String key, int x, int y, int w, int h, String label, String icon, int mx, int my, boolean down, boolean enabled) {
        return button(g, key, x, y, w, h, label, icon, mx, my, down, enabled, "button_main");
    }

    private static boolean button(GuiGraphicsExtractor g, String key, int x, int y, int w, int h, String label, String icon, int mx, int my, boolean down, boolean enabled, String rest) {
        boolean over = enabled && inside(mx, my, x, y, w, h);
        float hv = Motion.hover(key, over), pr = Motion.press(key, over && down), on = Motion.follow(key + "#on", enabled ? 1f : 0f, 0.07);
        blit(g, "button_off", x, y, w, h, contents * (1 - on));
        blit(g, rest, x, y, w, h, contents * on);
        blit(g, "button_1", x, y, w, h, contents * hv);
        blit(g, "button_2", x, y, w, h, contents * pr);
        int sink = Math.round(pr);
        int ty = y + (h - 8) / 2 + sink;
        int color = withAlpha(pr > 0.5f ? DEEP : mixColor(OFF, LINE, on), contents);
        if (icon != null) {
            int total = font().width(label == null ? "" : label) + 16 + (label == null || label.isEmpty() ? 0 : 4);
            int ix = x + (w - total) / 2;
            icon(g, icon, ix, y + (h - 16) / 2 + sink, pr > 0.5f, 16, contents * (0.4f + 0.6f * on));
            if (label != null && !label.isEmpty()) text(g, label, ix + 20, ty, color);
        } else if (label != null) {
            centered(g, label, x + w / 2, ty, color);
        }
        return over;
    }

    /** Dev demo only: where the mouse counts as being (null = the real mouse). */
    public static volatile int[] testMouse;

    public static int mx(int real) {
        int[] t = testMouse;
        return t != null ? t[0] : real;
    }

    public static int my(int real) {
        int[] t = testMouse;
        return t != null ? t[1] : real;
    }

    /**
     * An icon in a box of {@code size} units: the 16 x 16 pixel icon, drawn square and crisp, centred in the box at 16 units (or
     * 32 for a box over 20), so a pixel is a whole number of screen pixels. {@code dark} is no longer a separate look: the
     * icons are white with a dark outline and read on the dark and on the lit wedge alike.
     */
    public static void icon(GuiGraphicsExtractor g, String name, int x, int y, boolean dark, int size, float alpha) {
        int drawn = size <= 20 ? 16 : 32;
        int off = Math.floorDiv(size - drawn, 2);
        Skin.pixel(g, name, x + off, y + off, drawn, drawn, alpha);
    }

    /** A pixel icon in the usual 14 unit box. */
    public static void icon(GuiGraphicsExtractor g, String name, int x, int y, boolean dark) {
        icon(g, name, x, y, dark, 14, contents);
    }

    public static void tab(GuiGraphicsExtractor g, String key, int x, int y, int w, String label, boolean selected, int mx, int my) {
        boolean over = inside(mx, my, x, y, w, 13);
        float hv = Motion.hover(key, over && !selected);
        float on = Motion.follow(key + "#sel", selected ? 1f : 0f, 0.05);
        blit(g, "tab_off", x, y, w, 13);
        blit(g, "tab_on", x, y, w, 13, contents * on);
        centered(g, label, x + w / 2, y + 3, withAlpha(mixColor(DIM, WHITE, Math.max(on, hv)), contents));
    }

    public static void checkbox(GuiGraphicsExtractor g, String key, int x, int y, boolean on, boolean over) {
        float hv = Motion.hover(key, over);
        blit(g, "checkbox_off", x, y, 10, 10);
        blit(g, "checkbox_on", x, y, 10, 10, contents * Motion.follow(key + "#on", on ? 1f : 0f, 0.04));
        if (hv > 0.02f) blit(g, "checkbox_hover", x - 1, y - 1, 12, 12, contents * hv);
    }

    /**
     * A progress bar: the track with a fill whose hatch drifts slowly along it (PRD 6b); the value eases to where it
     * is meant to be.
     */
    public static void bar(GuiGraphicsExtractor g, String key, int x, int y, int w, int h, double value, double seconds) {
        bar(g, x, y, w, h, Motion.follow(key + "#bar", (float) Math.max(0, Math.min(1, value)), 0.18), seconds, contents);
    }

    /** A progress bar at exactly this value. */
    public static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, double value, double seconds, float alpha) {
        blit(g, "bar_track", x, y, w, h, alpha);
        int fw = (int) Math.round((w - 2) * Math.max(0, Math.min(1, value)));
        // anything done at all shows, and only everything done fills it to the end
        if (value > 0) fw = Math.max(1, fw);
        if (value < 1) fw = Math.min(w - 3, fw);
        fill(g, x + 1, y + 1, fw, h - 2, seconds, alpha);
        if (fw > 1 && value < 1) g.fill(x + fw, y + 1, x + fw + 1, y + h - 1, withAlpha(LINE, alpha));
    }

    /** The drifting hatch of the bars, a little over a unit a second, lit along its top and shaded along its foot. */
    private static void fill(GuiGraphicsExtractor g, int x, int y, int w, int h, double seconds, float alpha) {
        if (w <= 0 || h <= 0) return;
        Skin.hatch(g, x, y, w, h, Motion.reduced() ? 0 : -seconds * 1.5, alpha);
        g.fill(x, y, x + w, y + 1, withAlpha(0xFFFFFF, 0.35f * alpha));
        if (h > 2) g.fill(x, y + h - 1, x + w, y + h, withAlpha(0x0A1B30, 0.3f * alpha));
    }

    /**
     * A slider: the track filled with the hatch up to the knob. The knob sits exactly at the value (no easing while
     * it is dragged); it brightens on hover and while held.
     *
     * @param value 0 to 1
     */
    public static void slider(GuiGraphicsExtractor g, String key, int x, int y, int w, int h, double value, boolean hover, boolean held, double seconds) {
        blit(g, "bar_track", x, y, w, h);
        int knobX = x + (int) Math.round((w - 7) * Math.max(0, Math.min(1, value)));
        fill(g, x + 1, y + 1, knobX - x + 2, h - 2, seconds, contents);
        float hv = Motion.hover(key, hover || held), pr = Motion.press(key, held);
        blitTint(g, "knob", knobX, y - 2, 7, h + 4, withAlpha(mixColor(mixColor(0xFFDCEBF7, WHITE, hv), CYAN, pr), contents));
    }

    /**
     * The "done" stamp: lands a little large, then sits, with a ring of small sparks. Straight and at a whole number of screen
     * pixels per letter pixel, so its letters stay as sharp as every other word.
     *
     * @param since seconds since it landed
     */
    public static void stamp(GuiGraphicsExtractor g, String word, int cx, int cy, int color, double since, float alpha) {
        double e = Motion.reduced() ? 1 : Motion.easeOut(Math.min(1, since / 0.18));
        double gui = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
        float s = (float) (Math.max(1, Math.round(gui * 1.5)) / gui * (1 + (1 - e) * 0.8)), a = (float) e * alpha;
        int w = font().width(word) - 1, x0 = -(w / 2) - 6, x1 = x0 + w + 12;
        // the sparks fly out from under it at the moment it lands
        double fly = since - 0.12;
        if (!Motion.reduced() && fly > 0 && fly < 0.6) {
            for (int i = 0; i < 10; i++) {
                double ang = i * Math.PI / 5 + 0.3, out = Motion.easeOut(fly / 0.6), r = 12 + out * 26;
                int px = (int) Math.round(cx + Math.cos(ang) * r * 1.5), py = (int) Math.round(cy + Math.sin(ang) * r * 0.8);
                int col = withAlpha(WARN, (float) (1 - fly / 0.6) * alpha);
                g.fill(px - 1, py, px + 2, py + 1, col);
                g.fill(px, py - 1, px + 1, py, col);
                g.fill(px, py + 1, px + 1, py + 2, col);
            }
        }
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(s, s);
        stepped(g, x0 - 1, -9, x1 + 1, 8, withAlpha(0x081220, a));
        stepped(g, x0, -8, x1, 7, withAlpha(color, a));
        g.fill(x0 + 1, -7, x1 - 1, 6, withAlpha(0x0E2A47, a));
        text(g, word, x0 + 6, -4, withAlpha(color, a));
        g.pose().popMatrix();
    }

    /** A filled rectangle without its four corner pixels. */
    private static void stepped(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
        g.fill(x0 + 1, y0, x1 - 1, y0 + 1, color);
        g.fill(x0, y0 + 1, x1, y1 - 1, color);
        g.fill(x0 + 1, y1 - 1, x1 - 1, y1, color);
    }

    /** Marching dashes around a rectangle: what is selected. One walk round the edge, so a dash turns the corner in one piece. */
    public static void marching(GuiGraphicsExtractor g, int x, int y, int w, int h, int color, double seconds) {
        if (w < 2 || h < 2) return;
        int dash = 4, gap = 3;
        int around = 2 * (w - 1) + 2 * (h - 1);
        // a whole number of dashes, so there is no seam where the walk ends
        int n = Math.max(1, Math.round(around / (float) (dash + gap)));
        double step = around / (double) n, off = Motion.reduced() ? 0 : seconds * 10 % step;
        int[] side = {w - 1, h - 1, w - 1, h - 1};
        for (int i = 0; i < n; i++) {
            int from = (int) Math.floor(i * step + off);
            for (int left = dash, at = from; left > 0; ) {
                int p = Math.floorMod(at, around), s = 0;
                while (p >= side[s]) p -= side[s++];
                int run = Math.min(left, side[s] - p);
                switch (s) {
                    case 0 -> g.fill(x + p, y, x + p + run, y + 1, color);
                    case 1 -> g.fill(x + w - 1, y + p, x + w, y + p + run, color);
                    case 2 -> g.fill(x + w - p - run, y + h - 1, x + w - p, y + h, color);
                    default -> g.fill(x, y + h - p - run, x + 1, y + h - p, color);
                }
                at += run;
                left -= run;
            }
        }
    }

    public static int mixColor(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int gr = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        int al = (int) (((a >>> 24) & 255) * (1 - t) + ((b >>> 24) & 255) * t);
        return al << 24 | r << 16 | gr << 8 | bl;
    }

    public static int withAlpha(int rgb, float alpha) {
        return ((int) (Math.max(0, Math.min(1, alpha)) * 255) << 24) | (rgb & 0xFFFFFF);
    }

    // ---- keys

    /** The name of the key a mapping is bound to, as the player sees it. */
    public static String keyName(net.minecraft.client.KeyMapping k) {
        return k.getTranslatedKeyMessage().getString();
    }

    public static boolean keyDown(int glfwKey) {
        return InputConstants.isKeyDown(glfwKey);
    }
}
