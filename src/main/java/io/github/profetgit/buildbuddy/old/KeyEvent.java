package io.github.profetgit.buildbuddy.old;

//? if <1.21.9 {
/*/^* Stands in for the class the game has since 1.21.9: a key pressed on a screen (these versions use GLFW's key numbers). ^/
public record KeyEvent(int key, int keycode, int modifiers) {
    public int input() {
        return key;
    }

    public boolean isConfirmation() {
        return key == 257 || key == 335;
    }

    public boolean isSelection() {
        return isConfirmation() || key == 32;
    }

    public boolean isEscape() {
        return key == 256;
    }

    public boolean isLeft() {
        return key == 263;
    }

    public boolean isRight() {
        return key == 262;
    }

    public boolean isUp() {
        return key == 265;
    }

    public boolean isDown() {
        return key == 264;
    }

    public boolean hasShiftDown() {
        return (modifiers & 1) != 0;
    }

    public boolean hasControlDown() {
        return (modifiers & 2) != 0;
    }

    public boolean hasAltDown() {
        return (modifiers & 4) != 0;
    }
}
*///?}
