package io.github.profetgit.buildbuddy.compat;

//? if >=26.4 {
/*import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/^*
 * 26.4 dropped the game's DynamicTexture: textures are handed to the TextureManager through providers. This keeps the old
 * shape (pixels you can change, upload, a sampler set by a subclass) so the mod's code is the same on every version.
 * Releasing its id in the TextureManager no longer closes it (the manager hands the same texture back after a resource
 * reload), so the owner closes it.
 ^/
public class DynamicTexture implements AutoCloseable {
    protected GpuSampler sampler = RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST);
    private final Supplier<String> label;
    private final NativeImage pixels;
    private TextureResources resources;
    private boolean closed;

    public DynamicTexture(Supplier<String> label, NativeImage image) {
        this.label = label;
        this.pixels = image;
    }

    private TextureResources resources() {
        if (resources == null) resources = TextureResources.from2dImage(label, pixels, sampler);
        return resources;
    }

    public NativeImage getPixels() {
        return pixels;
    }

    public void upload() {
        if (closed) return;
        if (resources == null) resources();
        else pixels.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), resources.texture());
    }

    /^* Puts this texture in the game's TextureManager under the id (was TextureManager.register). ^/
    public void register(Identifier id) {
        TextureResources res = resources();
        Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(res));
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        if (resources != null) resources.close();
        pixels.close();
    }
}
*///?}
