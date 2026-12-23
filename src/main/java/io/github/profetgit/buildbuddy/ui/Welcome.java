package io.github.profetgit.buildbuddy.ui;

import io.github.profetgit.buildbuddy.interaction.Keys;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The first-run hello: once, a few seconds after the player first stands in a world with the mod, a small card says which
 * key opens everything. It leaves by itself, or at once when the player presses the tool key or the lessons key.
 */
public final class Welcome {
    private static final double DELAY_S = 3, SHOWN_S = 16;
    private static double waited, shown;
    private static long lastNs;

    private Welcome() {
    }

    /** Dev demo: the card is on screen. */
    public static boolean showing() {
        return !Settings.get().welcomed && waited >= DELAY_S && shown > 0.5 && shown < SHOWN_S;
    }

    /** Dev demo: starts the first-run clock over. */
    public static void restart() {
        waited = 0;
        shown = 0;
        lastNs = 0;
    }

    public static void draw(Minecraft mc, GuiGraphicsExtractor g) {
        if (Settings.get().welcomed) return;
        long now = System.nanoTime();
        double dt = lastNs == 0 ? 0 : Math.min(0.1, (now - lastNs) / 1e9);
        lastNs = now;
        if (mc.gui.screen() != null) return;
        if (Keys.MAIN.isDown() || Keys.HELP.isDown()) {
            finish();
            return;
        }
        if (waited < DELAY_S) {
            waited += dt;
            return;
        }
        shown += dt;
        if (shown > SHOWN_S + 1) {
            finish();
            return;
        }
        float a = Motion.follow("hud#welcome", shown < SHOWN_S ? 1f : 0f, 0.12);
        if (a < 0.02f) return;
        String hold = Ui.keyName(Keys.MAIN), help = Ui.keyName(Keys.HELP);
        int w = 214, h = 66, x = (g.guiWidth() - w) / 2, y = 22;
        float inner = Ui.card(g, x, y, w, h, a, shown >= SHOWN_S);
        if (inner < 0.05f) return;
        Ui.centered(g, "Build Buddy is ready", g.guiWidth() / 2, y + 9, Ui.withAlpha(Ui.CYAN, inner));
        line(g, "Hold", hold, "for the tool wheel", y + 23, Ui.LINE, inner);
        line(g, "Press", help, "for lessons on every tool", y + 42, Ui.DIM, inner);
    }

    /** A sentence with a key in it, the key drawn as its cap, in the middle of the screen. */
    private static void line(GuiGraphicsExtractor g, String before, String key, String after, int y, int color, float a) {
        int bw = Ui.font().width(before) + 4, kw = ChipIcons.capWidth(key) + 5;
        int x = (g.guiWidth() - bw - kw - Ui.font().width(after)) / 2;
        Ui.text(g, before, x, y + 4, Ui.withAlpha(color, a));
        ChipIcons.cap(g, key, x + bw, y, a);
        Ui.text(g, after, x + bw + kw, y + 4, Ui.withAlpha(color, a));
    }

    private static void finish() {
        Settings.get().welcomed = true;
        Settings.changed();
    }
}
