package io.github.profetgit.buildbuddy.ui;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * A small panel that asks one thing: a few big choices with an icon, a name and a sentence each, and an optional switch
 * under them. It is where the wheel sends the tools that need a choice (Build: how it should help; Save: pick a build or
 * select a box), so the wheel itself stays six icons. Enter or a click takes the focused choice and closes the panel; Esc
 * closes it; the arrow keys and Tab move the focus.
 */
public final class ChoiceScreen extends Screen {
    /** One choice. {@code selected} marks the one that is on now (a radio); a choice that is not enabled is dim and does nothing. */
    public record Choice(String icon, String label, String desc, boolean enabled, boolean selected, Runnable run, String lesson) {
        public Choice(String icon, String label, String desc, boolean enabled, boolean selected, Runnable run) {
            this(icon, label, desc, enabled, selected, run, null);
        }
    }

    /** A switch under the choices, changed in place without closing. */
    public record Toggle(String label, String desc, BooleanSupplier get, Consumer<Boolean> set) {
    }

    private static final int ROW_H = 40, ROW_GAP = 4;

    private final String icon, title, subtitle;
    private final List<Choice> choices;
    private final Toggle toggle;
    private final long openedNs = System.nanoTime();
    private int focus;
    private String down = "";

    public ChoiceScreen(String icon, String title, String subtitle, List<Choice> choices, Toggle toggle) {
        super(Component.literal(title));
        this.icon = icon;
        this.title = title;
        this.subtitle = subtitle;
        this.choices = choices;
        this.toggle = toggle;
        // the focus starts on what is selected, else on the first one that works
        int first = -1;
        for (int i = 0; i < choices.size(); i++) {
            if (choices.get(i).selected) focus = i;
            if (first < 0 && choices.get(i).enabled) first = i;
        }
        if (!choices.get(focus).enabled && first >= 0) focus = first;
    }

    @Override
    protected void init() {
        Sfx.play(Sfx.OPEN);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float a) {
        g.fillGradient(0, 0, width, height, 0x30000000, 0x70000000);
    }

    private int pw() {
        return Math.min(width - 24, 300);
    }

    /** The line or two under the title. */
    private List<String> intro() {
        return Ui.wrap(subtitle, pw() - 20, 2);
    }

    private int rowsTop() {
        return 32 + intro().size() * 10;
    }

    private int ph() {
        return rowsTop() + choices.size() * (ROW_H + ROW_GAP) - ROW_GAP + (toggle != null ? 38 : 10);
    }

    private int px() {
        return (width - pw()) / 2;
    }

    private int py() {
        return (height - ph()) / 2;
    }

    private int rowY(int i) {
        return py() + rowsTop() + i * (ROW_H + ROW_GAP);
    }

    private int toggleY() {
        return py() + rowsTop() + choices.size() * (ROW_H + ROW_GAP) + 5;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int rawX, int rawY, float partial) {
        Motion.frame();
        int mx = Ui.mx(rawX), my = Ui.my(rawY);
        double open = Motion.reduced() ? 1 : Math.min(1, (System.nanoTime() - openedNs) / 1e9 / 0.2);
        int px = px(), py = py(), pw = pw(), ph = ph();
        float inner = Ui.panelOpening(g, px, py, pw, ph, open);
        if (inner < 0.05f) return;
        double t = System.nanoTime() / 1e9;
        Ui.title(g, icon, title, px + 10, py + 6, inner);
        int sy = py + 27;
        for (String line : intro()) {
            Ui.text(g, line, px + 10, sy, Ui.withAlpha(Ui.DIM, inner));
            sy += 10;
        }
        for (int i = 0; i < choices.size(); i++) {
            Choice c = choices.get(i);
            int y = rowY(i), x = px + 10, w = pw - 20;
            boolean over = c.enabled && Ui.inside(mx, my, x, y, w, ROW_H);
            String key = "ch#" + i;
            float hv = Motion.hover(key, over), pr = Motion.press(key, over && down.equals("c" + i));
            Ui.blit(g, c.enabled ? "button_0" : "button_off", x, y, w, ROW_H, inner);
            Ui.blit(g, "button_1", x, y, w, ROW_H, hv * inner);
            Ui.blit(g, "button_2", x, y, w, ROW_H, pr * inner);
            int sink = Math.round(pr);
            boolean dark = pr > 0.5f;
            Ui.icon(g, c.icon, x + 9, y + (ROW_H - 16) / 2 - 1 + sink, dark, 16, c.enabled ? inner : inner * 0.4f);
            int tc = !c.enabled ? Ui.OFF : dark ? Ui.DEEP : Ui.WHITE, dc = !c.enabled ? Ui.mixColor(Ui.OFF, Ui.DIM, 0.6f) : dark ? Ui.NAVY : Ui.mixColor(Ui.DIM, 0xFFD6E8FF, hv);
            // the name and its sentence sit as one block in the middle of the row, whether the sentence takes one line or two
            List<String> desc = Ui.wrap(c.desc, descWidth(c, w), 2);
            int dy = y + (ROW_H - 2 - (10 + desc.size() * 9)) / 2 + 1 + sink;
            Ui.text(g, c.label, x + 33, dy, Ui.withAlpha(tc, inner));
            dy += 11;
            for (String line : desc) {
                Ui.text(g, line, x + 33, dy, Ui.withAlpha(dc, inner));
                dy += 9;
            }
            if (c.lesson != null) {
                // a ? opens the lesson of this choice
                int hx = helpX(i), hy = helpY(i);
                boolean overHelp = Ui.inside(mx, my, hx, hy, 16, 16);
                float hh = Motion.hover(key + "#help", overHelp);
                Ui.icon(g, "help", hx, hy, false, 16, inner * (0.55f + 0.45f * hh));
                if (overHelp) Ui.tooltip(g, mx, my, "How it works");
            }
            if (c.selected) {
                // the one that is on: a lit dot at the right
                Ui.icon(g, "check", x + w - 24 - (c.lesson != null ? 20 : 0), y + (ROW_H - 16) / 2 - 1 + sink, dark, 16, inner);
            }
            if (i == focus && c.enabled) Ui.marching(g, x - 2, y - 2, w + 4, ROW_H + 4, Ui.withAlpha(Ui.CYAN, inner), t);
        }
        if (toggle != null) {
            int y = toggleY(), x = px + 10;
            boolean on = toggle.get.getAsBoolean();
            boolean over = Ui.inside(mx, my, x, y, pw - 20, 24);
            Ui.checkbox(g, "ch#toggle", x, y, on, over);
            Ui.text(g, toggle.label, x + 16, y + 1, Ui.withAlpha(over ? Ui.WHITE : Ui.LINE, inner));
            Ui.text(g, Ui.fit(toggle.desc, pw - 40), x + 16, y + 12, Ui.withAlpha(Ui.DIM, inner));
            if (focus == choices.size()) Ui.marching(g, x - 4, y - 4, pw - 12, 29, Ui.withAlpha(Ui.CYAN, inner), t);
        }
        Ui.tooltips(g);
    }

    /** What is left for a choice's sentence beside its icon, its tick and its ?. */
    private static int descWidth(Choice c, int w) {
        return w - 33 - 8 - (c.lesson != null ? 20 : 0) - (c.selected ? 20 : 0);
    }

    private int helpX(int i) {
        return px() + pw() - 10 - 24;
    }

    private int helpY(int i) {
        return rowY(i) + (ROW_H - 16) / 2 - 1;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int mx = (int) event.x(), my = (int) event.y();
        for (int i = 0; i < choices.size(); i++) {
            if (choices.get(i).lesson != null && Ui.inside(mx, my, helpX(i), helpY(i), 16, 16)) {
                Sfx.play(Sfx.RELEASE);
                if (!io.github.profetgit.buildbuddy.ponder.Lessons.open(minecraft, choices.get(i).lesson, this)) Sfx.play(Sfx.ERROR);
                return true;
            }
        }
        for (int i = 0; i < choices.size(); i++) {
            if (Ui.inside(mx, my, px() + 10, rowY(i), pw() - 20, ROW_H)) {
                if (choices.get(i).enabled) {
                    down = "c" + i;
                    focus = i;
                    Sfx.play(Sfx.PRESS);
                } else {
                    Sfx.play(Sfx.ERROR, 0.8f);
                }
                return true;
            }
        }
        if (toggle != null && Ui.inside(mx, my, px() + 10, toggleY(), pw() - 20, 24)) {
            flip();
            focus = choices.size();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        int mx = (int) event.x(), my = (int) event.y();
        String was = down;
        down = "";
        for (int i = 0; i < choices.size(); i++) {
            if (was.equals("c" + i) && Ui.inside(mx, my, px() + 10, rowY(i), pw() - 20, ROW_H)) {
                take(i);
                return true;
            }
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int n = choices.size() + (toggle != null ? 1 : 0);
        if (event.isEscape()) {
            Sfx.play(Sfx.CLOSE);
            onClose();
            return true;
        }
        if (event.isLeft() || event.input() == InputConstants.KEY_UP) {
            focus = (focus + n - 1) % n;
            Sfx.play(Sfx.PRESS, 1.1f);
            return true;
        }
        if (event.isRight() || event.input() == InputConstants.KEY_DOWN || event.input() == InputConstants.KEY_TAB) {
            focus = (focus + 1) % n;
            Sfx.play(Sfx.PRESS, 1.1f);
            return true;
        }
        if (event.isConfirmation() || event.input() == InputConstants.KEY_SPACE) {
            if (focus < choices.size()) take(focus);
            else flip();
            return true;
        }
        return super.keyPressed(event);
    }

    private void flip() {
        toggle.set.accept(!toggle.get.getAsBoolean());
        Sfx.play(Sfx.PRESS, toggle.get.getAsBoolean() ? 1.2f : 0.9f);
    }

    private void take(int i) {
        Choice c = choices.get(i);
        if (!c.enabled) return;
        Sfx.play(Sfx.RELEASE);
        onClose();
        c.run.run();
    }

    // ---- for the demo

    /** Dev demo: the middle of a choice row, or of the switch under them (index = number of choices). */
    public int[] anchor(int i) {
        if (i >= choices.size()) return new int[]{px() + 14, toggleY() + 5};
        return new int[]{px() + pw() / 2, rowY(i) + ROW_H / 2};
    }

    public int count() {
        return choices.size();
    }

    /** Dev demo: the middle of the ? of a choice row, or null when the row has no lesson. */
    public int @org.jspecify.annotations.Nullable [] helpAnchor(int i) {
        return choices.get(i).lesson == null ? null : new int[]{helpX(i) + 8, helpY(i) + 8};
    }

    public String heading() {
        return title;
    }
}
