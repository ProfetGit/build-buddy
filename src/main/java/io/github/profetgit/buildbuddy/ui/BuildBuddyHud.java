package io.github.profetgit.buildbuddy.ui;

import io.github.profetgit.buildbuddy.auto.AutoBuilder;
import io.github.profetgit.buildbuddy.ghost.GhostRenderer;
import io.github.profetgit.buildbuddy.placement.Placement;
import io.github.profetgit.buildbuddy.paste.Paste;
import io.github.profetgit.buildbuddy.placement.Placements;
import io.github.profetgit.buildbuddy.verify.Counts;
import io.github.profetgit.buildbuddy.verify.Verifier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * What the mod puts on the game's HUD: the progress panel of the placement being built (name, layers, a bar, what is left)
 * and the cursor chips. Drawn at the end of vanilla's HUD by HudMixin.
 */
public final class BuildBuddyHud {
    private static boolean wasDone;
    private static Verifier lastVerifier;
    private static long doneAtNs;
    /** Where the auto-placing badge starts, for the card beside it to make room. */
    private static int autoLeft = Integer.MAX_VALUE;

    private BuildBuddyHud() {
    }

    public static void draw(Minecraft mc, GuiGraphicsExtractor g) {
        if (mc.gui.hud.isHidden() || mc.level == null || mc.player == null) return;
        Motion.frame();
        WheelScreen.prepare(g.guiHeight());
        // the hints first: the cards and the stamp stand over them where a small screen makes them meet
        Chips.draw(g);
        autoBadge(mc, g);
        progress(mc, g);
        pasteBadge(mc, g);
        Welcome.draw(mc, g);
    }

    /**
     * "AUTO: ON" while auto-placing is running: always visible then, amber on a multiplayer server (PRD 7.8), with the block it
     * is working on and what it is doing; it grows to fit the words (two lines at most) rather than cutting them. When it stops by
     * itself the badge stays a moment as "AUTO: OFF" with the reason, so a stop is never silent.
     */
    private static void autoBadge(Minecraft mc, GuiGraphicsExtractor g) {
        boolean on = AutoBuilder.on();
        boolean stopped = !on && !AutoBuilder.stoppedWhy().isEmpty() && AutoBuilder.sinceStopped() < 3.5;
        float a = Motion.follow("hud#auto", on || stopped ? 1f : 0f, 0.12);
        autoLeft = a < 0.02f ? Integer.MAX_VALUE : 0;
        if (a < 0.02f) return;
        boolean server = AutoBuilder.serverKey(mc) != null;
        int accent = stopped ? Ui.WARN : server ? Ui.WARN : Ui.CYAN;
        String head = on ? "AUTO: ON" : "AUTO: OFF";
        String mode = !on ? "" : AutoBuilder.mode() == AutoBuilder.Mode.SWEEP ? "Sweep  " + Settings.get().autoRate + "/s" : "Assist";
        String status = on ? AutoBuilder.status() : AutoBuilder.stoppedWhy();
        net.minecraft.world.item.Item item = on ? AutoBuilder.currentItem() : null;
        int pad = item != null ? 30 : 10;
        int cap = Math.max(150, g.guiWidth() / 2 - 98 - 12);
        int want = Math.max(Ui.font().width(head) + Ui.font().width(mode) + 34, Ui.font().width(status) + pad + 8);
        int w = Math.max(150, Math.min(cap, want));
        java.util.List<String> lines = Ui.wrap(status, w - pad - 8, 3);
        int h = item != null ? Math.max(43, 23 + 11 * lines.size()) : 22 + 11 * Math.max(1, lines.size()), x = g.guiWidth() - w - 6, y = 6;
        autoLeft = x;
        double t = System.nanoTime() / 1e9;
        float inner = Ui.card(g, x, y, w, h, a, !on && !stopped);
        if (inner < 0.05f) return;
        // a small pulse beside the words says it is live; a steady dot once it has stopped
        float pulse = Motion.reduced() || stopped ? 1f : (float) (0.55 + 0.45 * Math.sin(t * 4));
        g.fill(x + 8, y + 8, x + 13, y + 13, Ui.withAlpha(accent, inner * pulse));
        Ui.text(g, head, x + 18, y + 7, Ui.withAlpha(accent, inner));
        if (!mode.isEmpty()) Ui.right(g, mode, x + w - 8, y + 7, Ui.withAlpha(Ui.LINE, inner));
        if (item != null && inner > 0.5f) g.item(new net.minecraft.world.item.ItemStack(item), x + 8, y + 20);
        for (int i = 0; i < lines.size(); i++) Ui.text(g, lines.get(i), x + pad - (item == null ? 2 : 0), y + 19 + 11 * i + (item != null && lines.size() == 1 ? 5 : 0), Ui.withAlpha(stopped ? Ui.LINE : Ui.DIM, inner));
    }

    private static double pasteShown;
    private static String pasteWhat = "";

    /** A thin panel under the progress one while a paste (or the undo of one) runs in the world. */
    private static void pasteBadge(Minecraft mc, GuiGraphicsExtractor g) {
        double v = Paste.progress();
        float a = Motion.follow("hud#paste", v >= 0 ? 1f : 0f, 0.12);
        if (a < 0.02f) {
            // the next one starts from an empty bar
            Motion.drop("hud#pastebar");
            Motion.follow("hud#pastebar", 0f, 0.1);
            return;
        }
        int w = 196, h = 32, x = (g.guiWidth() - w) / 2, y = 54;
        double t = System.nanoTime() / 1e9;
        float inner = Ui.card(g, x, y, w, h, a, v < 0);
        if (inner < 0.05f) return;
        // on its way out it keeps saying what it said last
        if (v >= 0) {
            pasteShown = v;
            pasteWhat = Paste.undoing() ? "Undoing the paste" : "Pasting into the world";
        }
        float drawn = Motion.follow("hud#pastebar", (float) pasteShown, 0.1);
        String what = pasteWhat;
        Ui.text(g, what, x + 8, y + 7, Ui.withAlpha(Ui.LINE, inner));
        Ui.right(g, Math.round(drawn * 100) + "%", x + w - 8, y + 7, Ui.withAlpha(Ui.CYAN, inner));
        Ui.bar(g, x + 8, y + 19, w - 16, 6, drawn, t, inner);
    }

    private static void progress(Minecraft mc, GuiGraphicsExtractor g) {
        Placement p = Placements.active();
        Verifier v = p == null || !p.locked ? null : GhostRenderer.verifierOf(p);
        boolean show = v != null && !GhostRenderer.hidden && (Placements.mode() != Placements.Mode.IDLE || near(mc, p, 96));
        // a menu over the game has the middle of the screen to itself; the wheel and the chat leave it on show
        net.minecraft.client.gui.screens.Screen menu = mc.gui.screen();
        boolean covered = menu != null && !(menu instanceof WheelScreen) && !(menu instanceof net.minecraft.client.gui.screens.ChatScreen);
        float a = Motion.follow("hud#progress", show && !covered ? 1f : 0f, covered ? 0.05 : 0.15);
        // what the verifier says, every frame, whether or not the panel is on show: the done sound belongs to the moment the
        // build is finished, not to the moment the panel appears, and never to a verifier that has only just been made
        Verifier.Phase phase = v == null ? Verifier.Phase.CHECKING : v.phase();
        if (v != lastVerifier) {
            lastVerifier = v;
            wasDone = phase == Verifier.Phase.DONE && v.counts().extra() == 0;
        }
        // not finished for the eye while something still has to be taken away
        boolean done = phase == Verifier.Phase.DONE && v.counts().extra() == 0;
        if (done && !wasDone && show) {
            doneAtNs = System.nanoTime();
            Sfx.play(Sfx.COMPLETE);
        } else if (done && !wasDone) {
            doneAtNs = System.nanoTime() - 10_000_000_000L;
        }
        wasDone = done;
        if (v == null || a < 0.02f) return;
        Counts c = v.counts();
        boolean layers = p.layered();
        String side = p.sizeX() + " x " + p.sizeY() + " x " + p.sizeZ();
        if (layers) {
            int lo = Math.max(0, p.layerLo) + 1, hi = (p.layerHi < 0 ? p.sizeY() - 1 : Math.min(p.sizeY() - 1, p.layerHi)) + 1;
            side = (lo == hi ? "Layer " + lo : "Layers " + lo + "-" + hi) + " of " + p.sizeY();
        }
        String status = switch (phase) {
            case CHECKING -> "Checking the world...";
            case EMPTY -> c.extra() > 0 ? String.format(java.util.Locale.ROOT, "%,d %s to remove", c.extra(), c.extra() == 1 ? "block" : "blocks")
                : c.unloaded() > 0 ? c.unloaded() + " blocks not loaded" : "Nothing to build";
            case DONE -> c.extra() > 0 ? String.format(java.util.Locale.ROOT, "Built. %,d %s to remove", c.extra(), c.extra() == 1 ? "block" : "blocks")
                : String.format(java.util.Locale.ROOT, "All %,d blocks in place", c.judged());
            case BUILDING -> String.format(java.util.Locale.ROOT, "%,d", c.todo()) + " to go" + (c.extra() > 0 ? String.format(java.util.Locale.ROOT, ", %,d to remove", c.extra()) : "")
                + (c.unloaded() > 0 ? "   (" + c.unloaded() + " not loaded)" : "");
        };
        // a little wider for a long name or line, by whole pixels on both sides
        int want = Math.max(196, Math.min(248, Ui.font().width(p.name) + Ui.font().width(side) + 26));
        want = Math.max(want, Math.min(300, Ui.font().width(status) + 50));
        int w = Math.round(Motion.follow("hud#w", want, 0.07) / 2) * 2, h = 44, middle = (g.guiWidth() - w) / 2, y = 6 - (int) Math.round((1 - a) * 12);
        // on a small screen it moves over for the auto-placing badge
        int room = autoLeft == Integer.MAX_VALUE ? 0 : Math.min(0, Math.max(4 - middle, autoLeft - 4 - w - middle));
        int x = middle + Math.round(Motion.follow("hud#aside", room, 0.08));
        double t = System.nanoTime() / 1e9;
        float inner = Ui.card(g, x, y, w, h, a, !show || covered);
        if (inner < 0.05f) return;
        Ui.right(g, side, x + w - 8, y + 7, Ui.withAlpha(layers ? Ui.CYAN : Ui.DIM, inner));
        Ui.text(g, Ui.fit(p.name, w - 24 - Ui.font().width(side)), x + 8, y + 7, Ui.withAlpha(Ui.LINE, inner));
        double fraction = switch (phase) {
            case CHECKING -> v.scanFraction();
            case EMPTY -> 0;
            case BUILDING -> v.progress();
            case DONE -> 1;
        };
        // the number is that of the bar as it is drawn, so the two always agree
        float drawn = Motion.follow("hud#bar", (float) Math.max(0, Math.min(1, fraction)), 0.12);
        Ui.bar(g, x + 8, y + 19, w - 16, 8, drawn, t, inner);
        int percent = fraction < 1 ? Math.min(99, Math.round(drawn * 100)) : Math.round(drawn * 100);
        // the words on the left, the share on the right, where the stamp comes down when it is finished
        Ui.text(g, status, x + 8, y + 31, Ui.withAlpha(done ? Ui.GOOD : phase == Verifier.Phase.DONE ? Ui.LINE : phase == Verifier.Phase.BUILDING ? Ui.LINE : Ui.DIM, inner));
        if (phase == Verifier.Phase.CHECKING || phase == Verifier.Phase.BUILDING) Ui.right(g, percent + "%", x + w - 8, y + 31, Ui.withAlpha(Ui.CYAN, inner));
        stamp(g, done, x, y, w, h, t);
    }

    /** The "done" moment: a sound, a ring of small sparkles, and a stamped mark over the corner of the panel. */
    private static void stamp(GuiGraphicsExtractor g, boolean done, int x, int y, int w, int h, double t) {
        if (!done) return;
        double since = (System.nanoTime() - doneAtNs) / 1e9;
        if (since > 600) return;
        Ui.stamp(g, "DONE", x + w - 18, y + h + 2, Ui.GOOD, since, 1f);
    }

    private static boolean near(Minecraft mc, Placement p, double range) {
        double dx = mc.player.getX() - p.centerX(), dz = mc.player.getZ() - p.centerZ();
        return dx * dx + dz * dz < range * range;
    }
}
