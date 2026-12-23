package io.github.profetgit.buildbuddy.ui;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import io.github.profetgit.buildbuddy.BuildBuddy;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * The interface art: one atlas of pixel art, one texel per GUI unit (dev/ui/skin.lua), and the icons beside it
 * (dev/ui/icons.lua), both sampled without smoothing so every line is a whole number of screen pixels, plus one small tile
 * that repeats (the progress hatch). Sprites are drawn by name at any size; the ones with a slice are cut into nine pieces
 * and the edges and middle are stretched.
 */
public final class Skin {
    /** A rectangle of the atlas: texels in the file, and the size it has in GUI units. */
    record Sprite(int x, int y, int w, int h, int lw, int lh, int slice) {
    }

    /** A dynamic texture the game samples smoothly (the game's own ones are sharp when shrunk). */
    public static final class Smooth extends DynamicTexture {
        public Smooth(String label, NativeImage image, boolean repeat) {
            super(() -> label, image);
            this.sampler = repeat ? RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR) : RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        }
    }

    /** A texture sampled with no smoothing: pixel art stays square at any GUI scale. */
    public static final class Crisp extends DynamicTexture {
        public Crisp(String label, NativeImage image, boolean repeat) {
            super(() -> label, image);
            this.sampler = repeat ? RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST) : RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        }
    }

    private static final Identifier PIXEL = Identifier.fromNamespaceAndPath(BuildBuddy.MOD_ID, "skin/pixel");
    private static final Map<String, int[]> PIXELS = new HashMap<>();
    private static int pixelW, pixelH;
    private static boolean pixelLoaded, pixelFailed;

    private static final Identifier ATLAS = Identifier.fromNamespaceAndPath(BuildBuddy.MOD_ID, "skin/atlas"),
        HATCH = Identifier.fromNamespaceAndPath(BuildBuddy.MOD_ID, "skin/hatch");
    private static final Map<String, Sprite> SPRITES = new HashMap<>();
    private static int texW, texH, density = 1, hatchPx;
    private static boolean loaded, failed;

    private Skin() {
    }

    private static void load() {
        if (loaded || failed) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            JsonObject meta;
            try (InputStream in = open("ui/atlas.json")) {
                meta = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), JsonObject.class);
            }
            density = meta.get("r").getAsInt();
            JsonObject sprites = meta.getAsJsonObject("sprites");
            for (String name : sprites.keySet()) {
                JsonObject s = sprites.getAsJsonObject(name);
                SPRITES.put(name, new Sprite(s.get("x").getAsInt(), s.get("y").getAsInt(), s.get("w").getAsInt(), s.get("h").getAsInt(),
                    s.get("lw").getAsInt(), s.get("lh").getAsInt(), s.get("slice").getAsInt()));
            }
            NativeImage atlas = image("ui/atlas.png");
            texW = atlas.getWidth();
            texH = atlas.getHeight();
            mc.getTextureManager().register(ATLAS, new Crisp("Build Buddy atlas", atlas, false));
            NativeImage hatch = image("ui/hatch.png");
            hatchPx = hatch.getWidth();
            mc.getTextureManager().register(HATCH, new Crisp("Build Buddy hatch", hatch, true));
            loaded = true;
        } catch (IOException | RuntimeException e) {
            failed = true;
            BuildBuddy.LOG.error("Cannot load the interface art", e);
        }
    }

    private static void loadPixel() {
        if (pixelLoaded || pixelFailed) return;
        try {
            JsonObject meta;
            try (InputStream in = open("ui/pixel.json")) {
                meta = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), JsonObject.class);
            }
            JsonObject sprites = meta.getAsJsonObject("sprites");
            for (String name : sprites.keySet()) {
                JsonObject o = sprites.getAsJsonObject(name);
                PIXELS.put(name, new int[]{o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("w").getAsInt(), o.get("h").getAsInt()});
            }
            NativeImage sheet = image("ui/pixel.png");
            pixelW = sheet.getWidth();
            pixelH = sheet.getHeight();
            Minecraft.getInstance().getTextureManager().register(PIXEL, new Crisp("Build Buddy pixels", sheet, false));
            pixelLoaded = true;
        } catch (IOException | RuntimeException e) {
            pixelFailed = true;
            BuildBuddy.LOG.error("Cannot load the pixel icons", e);
        }
    }

    /** Whether a pixel icon of this name exists. */
    public static boolean hasPixel(String name) {
        loadPixel();
        return PIXELS.containsKey(name);
    }

    /** The size of a pixel sprite: {width, height}. */
    public static int[] pixelSize(String name) {
        loadPixel();
        int[] s = PIXELS.get(name);
        return s == null ? new int[]{16, 16} : new int[]{s[2], s[3]};
    }

    /** Draws a pixel sprite at a size; use a whole multiple of its own (16 gives one icon pixel per GUI unit) so the pixels stay square. */
    public static void pixel(GuiGraphicsExtractor g, String name, int x, int y, int w, int h, float alpha) {
        loadPixel();
        int[] s = PIXELS.get(name);
        if (s == null || w <= 0 || h <= 0 || alpha <= 0.003f) return;
        g.blit(RenderPipelines.GUI_TEXTURED, PIXEL, x, y, s[0], s[1], w, h, s[2], s[3], pixelW, pixelH, white(alpha));
    }

    /**
     * Draws a pixel sprite stretched to a width and height with the border of {@code slice} pixels kept as it is and the
     * middle repeated (the key caps: any width, the same corners).
     */
    public static void pixelSlice(GuiGraphicsExtractor g, String name, int x, int y, int w, int h, int slice, float alpha) {
        loadPixel();
        int[] s = PIXELS.get(name);
        if (s == null || w <= 0 || h <= 0 || alpha <= 0.003f) return;
        int b = Math.min(slice, Math.min(w, h) / 2);
        int[] sx = {s[0], s[0] + slice, s[0] + s[2] - b}, sw = {b, s[2] - 2 * slice, b};
        int[] sy = {s[1], s[1] + slice, s[1] + s[3] - b}, sh = {b, s[3] - 2 * slice, b};
        int[] dx = {x, x + b, x + w - b}, dw = {b, w - 2 * b, b};
        int[] dy = {y, y + b, y + h - b}, dh = {b, h - 2 * b, b};
        for (int j = 0; j < 3; j++) {
            for (int i = 0; i < 3; i++) {
                if (dw[i] <= 0 || dh[j] <= 0) continue;
                g.blit(RenderPipelines.GUI_TEXTURED, PIXEL, dx[i], dy[j], sx[i], sy[j], dw[i], dh[j], sw[i], sh[j], pixelW, pixelH, white(alpha));
            }
        }
    }

    private static InputStream open(String path) throws IOException {
        return Minecraft.getInstance().getResourceManager().getResourceOrThrow(Identifier.fromNamespaceAndPath(BuildBuddy.MOD_ID, path)).open();
    }

    private static NativeImage image(String path) throws IOException {
        try (InputStream in = open(path)) {
            return NativeImage.read(in);
        }
    }

    public static boolean has(String name) {
        load();
        return SPRITES.containsKey(name);
    }

    private static int white(float alpha) {
        return ((int) (Math.max(0, Math.min(1, alpha)) * 255) << 24) | 0xFFFFFF;
    }

    /** Draws a sprite at a size, with an opacity. */
    public static void blit(GuiGraphicsExtractor g, String name, int x, int y, int w, int h, float alpha) {
        blit(g, name, x, y, w, h, white(alpha));
    }

    /** Draws a sprite at a size; {@code color} multiplies it (ARGB, white leaves it as drawn). */
    public static void blit(GuiGraphicsExtractor g, String name, int x, int y, int w, int h, int color) {
        load();
        Sprite s = SPRITES.get(name);
        if (s == null || w <= 0 || h <= 0) return;
        if (s.slice() == 0) {
            g.blit(RenderPipelines.GUI_TEXTURED, ATLAS, x, y, s.x(), s.y(), w, h, s.w(), s.h(), texW, texH, color);
            return;
        }
        int b = s.slice(), bt = b * density;
        // smaller than its two borders, a nine-slice shows only the outer part of each: the corners are never squashed
        int cb = Math.min(b, Math.min(w, h) / 2), ct = cb * density;
        int[] sx = {s.x(), s.x() + bt, s.x() + s.w() - ct}, sw = {ct, s.w() - 2 * bt, ct};
        int[] sy = {s.y(), s.y() + bt, s.y() + s.h() - ct}, sh = {ct, s.h() - 2 * bt, ct};
        int[] dx = {x, x + cb, x + w - cb}, dw = {cb, w - 2 * cb, cb};
        int[] dy = {y, y + cb, y + h - cb}, dh = {cb, h - 2 * cb, cb};
        for (int j = 0; j < 3; j++) {
            for (int i = 0; i < 3; i++) {
                if (dw[i] <= 0 || dh[j] <= 0) continue;
                g.blit(RenderPipelines.GUI_TEXTURED, ATLAS, dx[i], dy[j], sx[i], sy[j], dw[i], dh[j], sw[i], sh[j], texW, texH, color);
            }
        }
    }

    /** The progress hatch over a rectangle, drifting by {@code shiftUnits} GUI units along it, always by whole screen pixels. */
    public static void hatch(GuiGraphicsExtractor g, int x, int y, int w, int h, double shiftUnits, float alpha) {
        load();
        if (!loaded || w <= 0 || h <= 0 || alpha <= 0.003f) return;
        double scale = Minecraft.getInstance().getWindow().getGuiScale();
        float u = (float) (Math.floorMod(Math.round(shiftUnits * scale), Math.round(hatchPx * scale)) / scale);
        g.blit(RenderPipelines.GUI_TEXTURED, HATCH, x, y, u, 0f, w, h, w, h, hatchPx, hatchPx, white(alpha));
    }
}
