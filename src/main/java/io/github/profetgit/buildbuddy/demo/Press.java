package io.github.profetgit.buildbuddy.demo;

import io.github.profetgit.buildbuddy.mixin.KeyboardHandlerInvoker;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/** Keys and clicks for whatever screen is open, vanilla ones too. */
final class Press {
    private Press() {
    }

    static boolean key(Screen s, KeyEvent e) {
        //? if >=1.21.9 {
        return s.keyPressed(e);
        //?} else {
        /*return s.keyPressed(e.key(), e.keycode(), e.modifiers());
        *///?}
    }

    static boolean click(Screen s, MouseButtonEvent e) {
        //? if >=1.21.9 {
        return s.mouseClicked(e, false);
        //?} else {
        /*return s.mouseClicked(e.x(), e.y(), e.button());
        *///?}
    }

    static boolean release(Screen s, MouseButtonEvent e) {
        //? if >=1.21.9 {
        return s.mouseReleased(e);
        //?} else {
        /*return s.mouseReleased(e.x(), e.y(), e.button());
        *///?}
    }

    /** Through the keyboard handler, as a real key goes. */
    static void raw(KeyboardHandlerInvoker keys, long window, int action, KeyEvent e) {
        //? if >=1.21.9 {
        keys.buildbuddy$keyPress(window, action, e);
        //?} else {
        /*keys.buildbuddy$keyPress(window, e.key(), e.keycode(), action, e.modifiers());
        *///?}
    }
}
