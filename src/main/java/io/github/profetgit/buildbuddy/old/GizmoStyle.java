package io.github.profetgit.buildbuddy.old;

//? if <1.21.9 {
/*/^* Stands in for the class the game has since 1.21.11. ^/
public record GizmoStyle(int stroke, float strokeWidth, int fill) {
    public static GizmoStyle stroke(int argb, float width) {
        return new GizmoStyle(argb, width, 0);
    }

    public static GizmoStyle fill(int argb) {
        return new GizmoStyle(0, 0, argb);
    }

    public static GizmoStyle strokeAndFill(int stroke, float strokeWidth, int fill) {
        return new GizmoStyle(stroke, strokeWidth, fill);
    }
}
*///?}
