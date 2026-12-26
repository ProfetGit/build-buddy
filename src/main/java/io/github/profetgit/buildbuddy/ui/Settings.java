package io.github.profetgit.buildbuddy.ui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import io.github.profetgit.buildbuddy.BuildBuddy;
import io.github.profetgit.buildbuddy.ghost.GhostRenderer;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * The player's settings, in {@code config/buildbuddy.json}. Every one has a default that works; the Settings screen is the
 * only place that needs to know the file exists. Changes apply at once and are written a moment later.
 */
public final class Settings {
    /** The defaults are the field initialisers. A field missing from the file keeps its default. */
    public static final class Data {
        // Appearance
        public boolean chips = true;
        public boolean reduceMotion = false;
        public float sounds = 1.0f;
        public int wheelHoldMs = 200;
        // Ghost
        public float opacity = 0.6f;
        public int range = 192;
        public boolean fade = true;
        public boolean verify = true;
        /** Mark blocks standing where the build has air. */
        public boolean showExtras = true;
        /** Where new builds are saved (and downloads and dropped files go): the game's schematics folder, which Litematica reads too; off = config/buildbuddy/blueprints. */
        public boolean saveToSchematics = true;
        // Materials
        public boolean groupVariants = false;
        // Auto-place
        public int autoRate = io.github.profetgit.buildbuddy.auto.Rate.DEFAULT;
        public boolean autoTurn = false;
        // Lessons ("How it works"): shown the first time a tool is used; the ids already seen
        public boolean lessons = true;
        public java.util.List<String> lessonsSeen = new java.util.ArrayList<>();
        /** The first-run hello has been shown (or the player already used the tool key). */
        public boolean welcomed = false;
        // Advanced
        public boolean showNames = true;
        /** The author last typed on the Save screen; empty = the player's name. */
        public String author = "";
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final long SAVE_DELAY_MS = 600;
    private static Data data = new Data();
    private static volatile long dirtyAt;

    private Settings() {
    }

    public static Data get() {
        return data;
    }

    public static Path file() {
        return io.github.profetgit.buildbuddy.platform.Dirs.config().resolve("buildbuddy.json");
    }

    public static void load() {
        Path f = file();
        if (!Files.isRegularFile(f)) {
            apply();
            return;
        }
        try {
            Data read = GSON.fromJson(Files.readString(f), Data.class);
            if (read != null) data = read;
        } catch (IOException | JsonSyntaxException e) {
            BuildBuddy.LOG.warn("Cannot read {} (using the defaults): {}", f, e.getMessage());
        }
        clamp();
        apply();
    }

    private static void clamp() {
        data.sounds = Math.max(0f, Math.min(1f, data.sounds));
        data.opacity = Math.max(0.05f, Math.min(1f, data.opacity));
        data.range = Math.max(32, Math.min(512, data.range));
        data.wheelHoldMs = Math.max(80, Math.min(600, data.wheelHoldMs));
        data.autoRate = io.github.profetgit.buildbuddy.auto.Rate.clamp(data.autoRate);
        if (data.lessonsSeen == null) data.lessonsSeen = new java.util.ArrayList<>();
    }

    /** Pushes the settings into the parts that use them. */
    public static void apply() {
        GhostRenderer.range = data.range;
        GhostRenderer.verifyEnabled = data.verify;
        GhostRenderer.fadeEnabled = data.fade;
        io.github.profetgit.buildbuddy.verify.Verifier.markExtras = data.showExtras;
    }

    /** Call after changing a field: applies it and schedules a save. */
    public static void changed() {
        clamp();
        apply();
        dirtyAt = System.currentTimeMillis();
    }

    /** Writes a pending change once it has been quiet for a moment. */
    public static void tick() {
        long at = dirtyAt;
        if (at != 0 && System.currentTimeMillis() - at >= SAVE_DELAY_MS) {
            dirtyAt = 0;
            save();
        }
    }

    /** Writes a pending change now (the Settings screen closing). */
    public static void flush() {
        if (dirtyAt != 0) {
            dirtyAt = 0;
            save();
        }
    }

    /** Back to the defaults. */
    public static void reset() {
        data = new Data();
        changed();
    }

    public static void save() {
        Path f = file();
        try {
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(data));
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            BuildBuddy.LOG.error("Cannot save {}", f, e);
        }
    }
}
