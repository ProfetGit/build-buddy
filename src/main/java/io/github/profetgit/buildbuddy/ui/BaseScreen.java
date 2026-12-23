package io.github.profetgit.buildbuddy.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
//? if <1.21.9 {
/*import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
*///?}

/** Every screen of the mod: what the game calls to draw a screen and to hand it input differs between versions, what the screens implement does not. */
public abstract class BaseScreen extends Screen {
    protected BaseScreen(Component title) {
        super(title);
    }

    /** What lies under the screen: a shade over the world. */
    protected abstract void drawBackground(GuiGraphicsExtractor g);

    protected abstract void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial);

    /** Draws one of the game's own widgets (the text boxes). */
    protected static void widget(GuiGraphicsExtractor g, AbstractWidget w, int mouseX, int mouseY, float partial) {
        //? if >=26.4 {
        /*w.extractRenderState(g);
        *///?} elif >=26.1 {
        w.extractRenderState(g, mouseX, mouseY, partial);
        //?} else {
        /*w.render(g, mouseX, mouseY, partial);
        *///?}
    }

    //? if >=26.4 {
    /*@Override
    public final void extractBackground(GuiGraphicsExtractor g) {
        drawBackground(g);
    }

    @Override
    public final void extractRenderState(GuiGraphicsExtractor g) {
        draw(g, g.mouseX(), g.mouseY(), g.partialTicks());
    }
    *///?} elif >=26.1 {
    @Override
    public final void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        drawBackground(g);
    }

    @Override
    public final void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        draw(g, mouseX, mouseY, partial);
    }
    //?} else {
    /*@Override
    public final void render(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        drawBackground(g);
        draw(g, mouseX, mouseY, partial);
    }
    *///?}

    //? if <1.21.9 {
    /*private double pressX, pressY;
    private long pressNs;
    private int pressButton = -1;

    private static int modifiers() {
        return (hasShiftDown() ? 1 : 0) | (hasControlDown() ? 2 : 0) | (hasAltDown() ? 4 : 0);
    }

    private static MouseButtonEvent event(double x, double y, int button) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(button, modifiers()));
    }

    @Override
    public final boolean mouseClicked(double x, double y, int button) {
        long now = System.nanoTime();
        boolean twice = button == pressButton && now - pressNs < 250_000_000L && Math.abs(x - pressX) < 2 && Math.abs(y - pressY) < 2;
        pressButton = twice ? -1 : button;
        pressNs = now;
        pressX = x;
        pressY = y;
        return mouseClicked(event(x, y, button), twice);
    }

    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return super.mouseClicked(event.x(), event.y(), event.button());
    }

    @Override
    public final boolean mouseReleased(double x, double y, int button) {
        return mouseReleased(event(x, y, button));
    }

    public boolean mouseReleased(MouseButtonEvent event) {
        return super.mouseReleased(event.x(), event.y(), event.button());
    }

    @Override
    public final boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return mouseDragged(event(x, y, button), dx, dy);
    }

    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return super.mouseDragged(event.x(), event.y(), event.button(), dx, dy);
    }

    @Override
    public final boolean keyPressed(int key, int scancode, int modifiers) {
        return keyPressed(new KeyEvent(key, scancode, modifiers));
    }

    public boolean keyPressed(KeyEvent event) {
        return super.keyPressed(event.key(), event.keycode(), event.modifiers());
    }

    @Override
    public final boolean charTyped(char c, int modifiers) {
        return charTyped(new CharacterEvent(c));
    }

    public boolean charTyped(CharacterEvent event) {
        return super.charTyped((char) event.codepoint(), modifiers());
    }
    *///?}

    //? if <1.21 {
    /*@Override
    public final boolean mouseScrolled(double x, double y, double scroll) {
        return mouseScrolled(x, y, 0, scroll);
    }

    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        return super.mouseScrolled(x, y, scrollY);
    }
    *///?}
}
