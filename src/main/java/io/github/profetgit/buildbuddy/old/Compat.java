package io.github.profetgit.buildbuddy.old;

//? if <1.21.9 {
/*import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

/^* Small calls the older versions spell another way; the renames send the newer spelling here. ^/
public final class Compat {
    private Compat() {
    }

    /^* What is drawn next lies over everything drawn so far. Here the interface is depth tested, so the depth is wiped. ^/
    public static void nextLayer(GuiGraphics g) {
        g.flush();
        RenderSystem.clear(256, Minecraft.ON_OSX);
    }

    /^* An item picture. It is drawn 150 in front of the panel in these versions: the layer keeps later text and fades over it. ^/
    public static void item(GuiGraphics g, ItemStack stack, int x, int y) {
        g.renderItem(stack, x, y);
        nextLayer(g);
    }

    private static int swap(int c) {
        return c & 0xFF00FF00 | (c & 0xFF) << 16 | c >> 16 & 0xFF;
    }

    /^* ARGB, as the newer versions give it; the picture itself is ABGR. ^/
    public static int pixel(NativeImage img, int x, int y) {
        return swap(img.getPixelRGBA(x, y));
    }

    public static void setPixel(NativeImage img, int x, int y, int argb) {
        img.setPixelRGBA(x, y, swap(argb));
    }
}
*///?}
