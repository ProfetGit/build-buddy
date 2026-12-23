package io.github.profetgit.buildbuddy.old;

//? if <1.21.9 {
/*/^* Stands in for the class the game has since 1.21.9: a mouse button pressed or released on a screen. ^/
public record MouseButtonEvent(double x, double y, MouseButtonInfo buttonInfo) {
    public int button() {
        return buttonInfo.button();
    }

    public int input() {
        return buttonInfo.button();
    }

    public int modifiers() {
        return buttonInfo.modifiers();
    }

    public boolean hasShiftDown() {
        return (modifiers() & 1) != 0;
    }

    public boolean hasControlDown() {
        return (modifiers() & 2) != 0;
    }

    public boolean hasAltDown() {
        return (modifiers() & 4) != 0;
    }
}
*///?}
