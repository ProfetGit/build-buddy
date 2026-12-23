package io.github.profetgit.buildbuddy.interaction;

/** Where a placement goes when it is turned or aimed. Whole blocks only. */
public final class Moves {
    private Moves() {
    }

    /** The origin that keeps the centre of the footprint in place when the box goes from {@code osx × osz} to {@code nsx × nsz}. */
    public static int[] keepCenter(int ox, int oz, int osx, int osz, int nsx, int nsz) {
        double cx = ox + osx / 2.0, cz = oz + osz / 2.0;
        return new int[]{(int) Math.floor(cx - nsx / 2.0 + 0.5), (int) Math.floor(cz - nsz / 2.0 + 0.5)};
    }

    /** The height nearest to {@code y} at which the whole build is inside the world; a build taller than the world stands on its bottom. */
    public static int clampY(int y, int sy, int minY, int maxY) {
        return Math.max(minY, Math.min(maxY + 1 - sy, y));
    }

    /** The origin that centres a {@code sx × sz} footprint on a target cell. */
    public static int[] centerOn(int tx, int tz, int sx, int sz) {
        return new int[]{tx - Math.floorDiv(sx, 2), tz - Math.floorDiv(sz, 2)};
    }
}
