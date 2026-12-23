package io.github.profetgit.buildbuddy.ui;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * A picture of the mod's own, registered with the game under an id: smooth (previews, the wheel) or sharp (pixel art). Everything
 * that differs between game versions about textures and drawing them on the interface is in this class.
 */
public final class GuiTex {
    public final Identifier id;
    private NativeImage pixels;
    //? if >=26.4 {
    /*private final net.minecraft.client.renderer.texture.TextureResources gpu;
    *///?} else {
    private final Held gpu;

    private static final class Held extends net.minecraft.client.renderer.texture.DynamicTexture {
        //? if >=26.1 {
        Held(String label, NativeImage image, boolean smooth, boolean repeat) {
            super(() -> label, image);
            var filter = smooth ? com.mojang.renderpearl.api.textures.FilterMode.LINEAR : com.mojang.renderpearl.api.textures.FilterMode.NEAREST;
            this.sampler = repeat ? RenderSystem.getSamplerCache().getRepeat(filter) : RenderSystem.getSamplerCache().getClampToEdge(filter);
        }
        //?} else {
        /*private final boolean smooth, repeat;

        Held(String label, NativeImage image, boolean smooth, boolean repeat) {
            super(image);
            this.smooth = smooth;
            this.repeat = repeat;
            upload();
        }

        // an upload puts the sharp filter back on the texture
        @Override
        public void upload() {
            super.upload();
            setFilter(smooth, false);
            int wrap = repeat ? 10497 : 33071;
            com.mojang.blaze3d.platform.GlStateManager._texParameter(3553, 10242, wrap);
            com.mojang.blaze3d.platform.GlStateManager._texParameter(3553, 10243, wrap);
        }
        *///?}
    }
    //?}

    /** Takes over the image: it is closed with the texture. */
    public GuiTex(Identifier id, String label, NativeImage image, boolean smooth, boolean repeat) {
        this.id = id;
        this.pixels = image;
        //? if >=26.4 {
        /*var filter = smooth ? com.mojang.renderpearl.api.textures.FilterMode.LINEAR : com.mojang.renderpearl.api.textures.FilterMode.NEAREST;
        var cache = RenderSystem.getSamplerCache();
        gpu = net.minecraft.client.renderer.texture.TextureResources.from2dImage(() -> label, image, repeat ? cache.getRepeat(filter) : cache.getClampToEdge(filter));
        Minecraft.getInstance().getTextureManager().registerProvider(id, new net.minecraft.client.renderer.texture.ExternalTextureProvider(gpu));
        *///?} else {
        gpu = new Held(label, image, smooth, repeat);
        Minecraft.getInstance().getTextureManager().register(id, gpu);
        //?}
    }

    /** The picture in memory: change it, then {@link #upload}. Null once closed. */
    public NativeImage pixels() {
        return pixels;
    }

    public void upload() {
        if (pixels == null) return;
        //? if >=26.4 {
        /*pixels.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), gpu.texture());
        *///?} else {
        gpu.upload();
        //?}
    }

    /** Takes the texture out of the game and frees it. */
    public void close() {
        if (pixels == null) return;
        NativeImage image = pixels;
        pixels = null;
        Minecraft.getInstance().getTextureManager().release(id);
        //? if >=26.4 {
        /*gpu.close();
        image.close();
        *///?} else {
        gpu.close();
        //?}
    }

    /** Draws a part of a texture ({@code u, v, srcW, srcH} in texels of a {@code texW} x {@code texH} picture) over a rectangle, multiplied by an ARGB colour. */
    public static void blit(GuiGraphicsExtractor g, Identifier id, int x, int y, float u, float v, int w, int h, int srcW, int srcH, int texW, int texH, int color) {
        //? if >=26.4 {
        /*g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, id, x, y, u, v, w, h, srcW, srcH, texW, texH, color);
        *///?} elif >=26.1 {
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, id, x, y, u, v, w, h, srcW, srcH, texW, texH, color);
        //?} elif >=1.21 {
        /*float u0 = u / texW, u1 = (u + srcW) / texW, v0 = v / texH, v1 = (v + srcH) / texH;
        g.flush();
        RenderSystem.setShaderTexture(0, id);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        org.joml.Matrix4f m = g.pose().last().pose();
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader);
        var b = com.mojang.blaze3d.vertex.Tesselator.getInstance().begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX_COLOR);
        b.addVertex(m, x, y, 0).setUv(u0, v0).setColor(color);
        b.addVertex(m, x, y + h, 0).setUv(u0, v1).setColor(color);
        b.addVertex(m, x + w, y + h, 0).setUv(u1, v1).setColor(color);
        b.addVertex(m, x + w, y, 0).setUv(u1, v0).setColor(color);
        com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.disableBlend();
        *///?} else {
        /*float u0 = u / texW, u1 = (u + srcW) / texW, v0 = v / texH, v1 = (v + srcH) / texH;
        g.flush();
        RenderSystem.setShaderTexture(0, id);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        org.joml.Matrix4f m = g.pose().last().pose();
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader);
        var b = com.mojang.blaze3d.vertex.Tesselator.getInstance().getBuilder();
        b.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX_COLOR);
        b.vertex(m, x, y, 0).uv(u0, v0).color(color).endVertex();
        b.vertex(m, x, y + h, 0).uv(u0, v1).color(color).endVertex();
        b.vertex(m, x + w, y + h, 0).uv(u1, v1).color(color).endVertex();
        b.vertex(m, x + w, y, 0).uv(u1, v0).color(color).endVertex();
        com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(b.end());
        RenderSystem.disableBlend();
        *///?}
    }

    /** The whole texture over a rectangle. */
    public void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, int texW, int texH) {
        blit(g, id, x, y, 0f, 0f, w, h, texW, texH, texW, texH, -1);
    }

    /** Copies a picture in the image's own byte order into its top left corner, row after row of width w. */
    public static void fill(NativeImage img, int[] abgr, int w, int h) {
        //? if >=1.21.9 {
        img.getPixelBytes().order(java.nio.ByteOrder.nativeOrder()).asIntBuffer().put(abgr, 0, w * h);
        //?} else {
        /*for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) img.setPixelRGBA(x, y, abgr[y * w + x]);
        *///?}
    }
}
