package io.github.profetgit.buildbuddy.ui;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The cursor chips: small labels beside the crosshair that say what the mouse and keys do right now ("Scroll: turn",
 * "Click: lock"). Whoever owns the current tool sets them every frame. The rules, so they never flicker:
 * <ul>
 * <li><b>When they show:</b> only while a Build Buddy tool is active (placing, edit, layers, save area, smart pick) and no screen is open;
 * never over the tool wheel or a menu, and not while the ghosts are hidden (H).</li>
 * <li><b>A set is its keys:</b> the left halves ("Drag", "Scroll", "Ctrl+Z / Y"). When the set changes, the rows that stay glide
 * to their new places and only the new ones slide in, a row after a row. The same keys with other words (the direction "Push south" follows the view, the first row follows
 * what is aimed at) just change the words in place: nothing slides, nothing rebuilds.</li>
 * <li><b>They stay put through gaps:</b> a quarter of a second without a request (a tool changing over, a lost frame) keeps
 * them; after that they fade out, and come in fresh next time.</li>
 * </ul>
 * They are the first layer of the in-game help (PRD 7.12) and can be turned off.
 */
public final class Chips {
    /** {@code quiet} rows are reference, not instructions: drawn smaller in weight (fainter). */
    public record Chip(String key, String action, boolean quiet) {
        public Chip(String key, String action) {
            this(key, action, false);
        }
    }

    private static List<Chip> current = List.of();
    private static String id = "";
    private static long wantedNs;
    /** When each row on show came in (a row that is still on its way in has a time ahead of now). */
    private static final java.util.Map<String, Long> BORN = new java.util.HashMap<>();
    /** The column has just come: it stands where it belongs at once instead of gliding there. */
    private static boolean fresh = true;
    private static boolean gone = true;
    private static final long GRACE_NS = 250_000_000L;

    private Chips() {
    }

    /** Asks for these chips this frame. */
    public static void show(Chip... chips) {
        List<Chip> now = List.of(chips);
        StringBuilder keys = new StringBuilder();
        for (Chip c : now) keys.append(c.key()).append('\u0001');
        String nid = keys.toString();
        if (gone || !nid.equals(id)) {
            if (gone) {
                BORN.clear();
                fresh = true;
            }
            id = nid;
            gone = false;
            java.util.Set<String> keep = new java.util.HashSet<>();
            long at = System.nanoTime();
            for (Chip c : now) {
                keep.add(c.key());
                if (BORN.containsKey(c.key())) continue;
                BORN.put(c.key(), at);
                Motion.drop("chips#y" + c.key());
                at += 40_000_000L;
            }
            BORN.keySet().retainAll(keep);
        }
        current = now;
        wantedNs = System.nanoTime();
    }

    /** Dev demo: how many rows are asked for now. */
    public static int count() {
        return current.size();
    }

    /** The legacy text form, for when chips are switched off: one line on the action bar. */
    public static String line(Chip... chips) {
        StringBuilder sb = new StringBuilder();
        for (Chip c : chips) {
            if (sb.length() > 0) sb.append("  |  ");
            sb.append(c.key()).append(": ").append(c.action());
        }
        return sb.toString();
    }

    /** The height of a chip, in GUI units. */
    public static final int ROW_H = 18;

    /** How wide a chip is: its keys, a line, and what they do. */
    public static int width(String key, String action) {
        return ChipIcons.width(key) + Ui.font().width(action) + 21;
    }

    /** One chip: the pictures of its keys, a line, and what they do; {@code lit} for the one that is being used right now. */
    public static void draw(GuiGraphicsExtractor g, String key, String action, int x, int y, float a, boolean lit, int color) {
        int kw = ChipIcons.width(key);
        Ui.blit(g, lit ? "chip_on" : "tooltip", x, y, width(key, action), ROW_H, a);
        ChipIcons.draw(g, key, x + 6, y + 1, a);
        g.fill(x + 10 + kw, y + 4, x + 11 + kw, y + ROW_H - 4, Ui.withAlpha(0x346890, a));
        Ui.text(g, action, x + 15 + kw, y + 5, Ui.withAlpha(color, a));
    }

    /**
     * Called once per frame by the HUD. The chips sit well to the right of the crosshair, out of the way of what is being
     * built, and are drawn at about three quarters of the GUI scale (rounded so the text stays on whole pixels).
     */
    static void draw(GuiGraphicsExtractor g) {
        boolean wanted = System.nanoTime() - wantedNs < GRACE_NS && net.minecraft.client.Minecraft.getInstance().gui.screen() == null;
        float visible = Motion.follow("chips#visible", wanted ? 1f : 0f, 0.1);
        if (visible < 0.02f && !wanted) gone = true;
        if (visible < 0.02f || current.isEmpty() || !Settings.get().chips) return;
        int w = g.guiWidth(), h = g.guiHeight();
        double gui = Math.max(1, net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale());
        float s = (float) (Math.max(1, Math.round(gui * 0.75)) / gui);
        int rowH = ROW_H, gap = 1;
        int total = current.size() * (rowH + gap) - gap;
        // on a small screen the longest one decides how far to the right they can stand, but never over the crosshair
        int widest = 0;
        for (Chip c : current) widest = Math.max(widest, width(c.key(), c.action()));
        int ax = Math.max(w / 2 + 14, Math.min(w / 2 + 58, w - 4 - (int) Math.ceil(widest * s))), ay = Math.max(Math.round(h / 2f - total * s / 2), Math.min(72, Math.round(h - 8 - total * s)));
        if (fresh) {
            Motion.drop("chips#x");
            Motion.drop("chips#top");
            fresh = false;
        }
        long now = System.nanoTime();
        float left = Motion.follow("chips#x", ax, 0.07), top = Motion.follow("chips#top", ay, 0.07);
        g.pose().pushMatrix();
        g.pose().translate(Math.round(left * gui) / (float) gui, Math.round(top * gui) / (float) gui);
        g.pose().scale(s, s);
        for (int i = 0; i < current.size(); i++) {
            Chip c = current.get(i);
            float row = Motion.follow("chips#y" + c.key(), i * (rowH + gap), 0.07);
            // each new chip comes in a little after the one above it
            double local = Motion.reduced() ? 1 : Math.max(0, Math.min(1, (now - BORN.getOrDefault(c.key(), 0L)) / 1e9 / 0.16));
            float a = (float) (Motion.easeOut(local) * visible) * (c.quiet() ? 0.7f : 1f);
            if (a < 0.02f) continue;
            int slide = Motion.reduced() ? 0 : (int) Math.round((1 - Motion.easeOut(local)) * 8);
            int cx = slide, cy = Math.round(row);
            draw(g, c.key(), c.action(), cx, cy, a, false, Ui.WHITE);
        }
        g.pose().popMatrix();
    }
}
