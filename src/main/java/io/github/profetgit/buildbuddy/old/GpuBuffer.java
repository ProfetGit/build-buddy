package io.github.profetgit.buildbuddy.old;

//? if <1.21.9 {
/*import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.joml.Matrix4f;

/^*
 * A ghost mesh on the graphics card, for the versions before the game got its own buffer objects. The vertices are written by
 * the mod itself ({@code POSITION_COLOR_TEX_LIGHTMAP}), so no other mod changes their layout.
 ^/
public final class GpuBuffer implements AutoCloseable {
    public static final VertexFormat FORMAT = com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP;
    /^* Bytes of one vertex: position 12, colour 4, texture 8, light 4. ^/
    public static final int STRIDE = 28;
    private static final int ARRAY_BUFFER = 34962, STATIC_DRAW = 35044, TRIANGLES = 4, FLOAT = 5126, UNSIGNED_BYTE = 5121, SHORT = 5122;

    /^* One draw: a range of a buffer's quads with its own place and colour. ^/
    public record Item(GpuBuffer buffer, int q0, int q1, GpuBufferSlice look) {
    }

    private int vertices, layout;
    private final int quads;

    public GpuBuffer(ByteBuffer data, int quads) {
        this.quads = quads;
        BufferUploader.invalidate();
        vertices = GlStateManager._glGenBuffers();
        layout = GlStateManager._glGenVertexArrays();
        GlStateManager._glBindVertexArray(layout);
        GlStateManager._glBindBuffer(ARRAY_BUFFER, vertices);
        // not FORMAT.setupBufferState(): a shader pack's mod swaps the layout behind it for a longer one while it is on
        for (int i = 0; i < 4; i++) GlStateManager._enableVertexAttribArray(i);
        GlStateManager._vertexAttribPointer(0, 3, FLOAT, false, STRIDE, 0);
        GlStateManager._vertexAttribPointer(1, 4, UNSIGNED_BYTE, true, STRIDE, 12);
        GlStateManager._vertexAttribPointer(2, 2, FLOAT, false, STRIDE, 16);
        GlStateManager._vertexAttribIPointer(3, 2, SHORT, STRIDE, 24);
        RenderSystem.glBufferData(ARRAY_BUFFER, data, STATIC_DRAW);
        RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS).bind(quads * 6);
        GlStateManager._glBindVertexArray(0);
        GlStateManager._glBindBuffer(ARRAY_BUFFER, 0);
    }

    @Override
    public void close() {
        if (layout == 0) return;
        RenderSystem.glDeleteBuffers(vertices);
        RenderSystem.glDeleteVertexArrays(layout);
        vertices = layout = 0;
    }

    /^* The distances in the picture before the water went in (only kept while a shader pack is on). ^/
    private static com.mojang.blaze3d.pipeline.TextureTarget before;
    private static boolean kept;

    public static boolean hasDepth() {
        return kept;
    }

    public static void forgetDepth() {
        kept = false;
    }

    public static void keepDepth() {
        var main = Minecraft.getInstance().getMainRenderTarget();
        int drawing = GlStateManager._getInteger(36006), reading = GlStateManager._getInteger(36010);
        if (before == null || before.width != main.width || before.height != main.height) {
            if (before != null) before.destroyBuffers();
            before = new com.mojang.blaze3d.pipeline.TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        }
        before.copyDepthFrom(main);
        GlStateManager._glBindFramebuffer(36009, drawing);
        GlStateManager._glBindFramebuffer(36008, reading);
        kept = true;
    }

    /^* Draws the items on the game's main picture, like translucent blocks; {@code view} is the camera's rotation. ^/
    public static boolean draw(List<Item> items, Matrix4f view, boolean beforeWater) {
        Minecraft mc = Minecraft.getInstance();
        if (beforeWater) {
            before.bindWrite(false);
            GlStateManager._glFramebufferTexture2D(36160, 36064, 3553, mc.getMainRenderTarget().getColorTextureId(), 0);
        } else {
            mc.getMainRenderTarget().bindWrite(false);
        }
        RenderSystem.setShader(GameRenderer::getPositionColorTexLightmapShader);
        ShaderInstance shader = RenderSystem.getShader();
        if (shader == null) return false;
        mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).setFilter(false, true);
        RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
        mc.gameRenderer.lightTexture().turnOnLightLayer();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(515);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        var index = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
        BufferUploader.invalidate();
        try {
            for (Item it : items) {
                GpuBufferSlice l = it.look;
                RenderSystem.setShaderColor(l.r(), l.g(), l.b(), l.a());
                Draw.uniforms(shader, new Matrix4f(view).translate(l.x(), l.y(), l.z()), projection);
                shader.apply();
                GlStateManager._glBindVertexArray(it.buffer.layout);
                index.bind(it.buffer.quads * 6);
                GlStateManager._drawElements(TRIANGLES, (it.q1 - it.q0) * 6, index.type().asGLType, (long) it.q0 * 6 * index.type().bytes);
            }
        } finally {
            shader.clear();
            GlStateManager._glBindVertexArray(0);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            RenderSystem.disableBlend();
            mc.gameRenderer.lightTexture().turnOffLightLayer();
            if (beforeWater) mc.getMainRenderTarget().bindWrite(false);
        }
        return true;
    }
}
*///?}
