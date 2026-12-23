package io.github.profetgit.buildbuddy.platform;

import java.nio.file.Path;

/** Where the game keeps its files, as the mod loader says: set by the loader's entry class before anything else runs. */
public final class Dirs {
    private static Path game = Path.of("."), config = Path.of("config");

    private Dirs() {
    }

    public static void set(Path game, Path config) {
        Dirs.game = game;
        Dirs.config = config;
    }

    public static Path game() {
        return game;
    }

    public static Path config() {
        return config;
    }
}
