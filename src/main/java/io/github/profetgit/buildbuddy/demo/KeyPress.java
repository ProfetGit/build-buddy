package io.github.profetgit.buildbuddy.demo;

import net.minecraft.client.input.KeyEvent;

final class KeyPress {
    private KeyPress() {}

    static KeyEvent event(int key, int scancode, int modifiers) {
        //? if >=26.4 {
        /*return new KeyEvent(key, scancode, modifiers, false);
        *///?} else {
        return new KeyEvent(key, scancode, modifiers);
        //?}
    }
}
