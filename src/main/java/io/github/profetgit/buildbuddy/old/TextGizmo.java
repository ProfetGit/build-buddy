package io.github.profetgit.buildbuddy.old;

//? if <1.21.9 {
/*/^* Stands in for the class the game has since 1.21.11. ^/
public final class TextGizmo {
    private TextGizmo() {
    }

    public record Style(int color, float scale) {
        public static Style forColorAndCentered(int argb) {
            return new Style(argb, 0.32f);
        }

        public Style withScale(float scale) {
            return new Style(color, scale);
        }
    }
}
*///?}
