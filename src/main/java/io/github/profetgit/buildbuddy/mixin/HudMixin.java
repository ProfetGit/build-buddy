package io.github.profetgit.buildbuddy.mixin;

//? if >=26.1 {
import io.github.profetgit.buildbuddy.ui.BuildBuddyHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class HudMixin {
    /** The mod's panel and chips go on top of the game's own HUD. */
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    //? if >=26.4 {
    /*private void buildbuddy$hud(GuiGraphicsExtractor graphics, CallbackInfo ci) {
    *///?} else {
    private void buildbuddy$hud(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
    //?}
        BuildBuddyHud.draw(Minecraft.getInstance(), graphics);
    }
}
//?} elif >=1.21 {
/*import io.github.profetgit.buildbuddy.ghost.GhostRenderer;
import io.github.profetgit.buildbuddy.old.Gizmos;
import io.github.profetgit.buildbuddy.platform.ShaderPacks;
import io.github.profetgit.buildbuddy.old.Frame;
import io.github.profetgit.buildbuddy.ui.BuildBuddyHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^* The older versions: some loaders swap the HUD class for their own, so the hook is where the renderer has just drawn it. ^/
@Mixin(GameRenderer.class)
public abstract class HudMixin {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V", shift = At.Shift.AFTER))
    private void buildbuddy$hud(CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        BuildBuddyHud.draw(mc, g);
        g.flush();
    }

    /^* The world is finished (a shader pack's last pass included): the tools' lines and labels go over it, under the hand. With a shader pack the ghost too. ^/
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V", shift = At.Shift.AFTER))
    private void buildbuddy$gizmos(CallbackInfo ci) {
        if (ShaderPacks.inUse()) GhostRenderer.render(Minecraft.getInstance(), Frame.camera, Minecraft.getInstance().getMainRenderTarget());
        Gizmos.draw(Frame.camera);
    }
}
*///?} else {
/*import io.github.profetgit.buildbuddy.ghost.GhostRenderer;
import io.github.profetgit.buildbuddy.old.Gizmos;
import io.github.profetgit.buildbuddy.platform.ShaderPacks;
import io.github.profetgit.buildbuddy.old.Frame;
import io.github.profetgit.buildbuddy.ui.BuildBuddyHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^* The older versions: some loaders swap the HUD class for their own, so the hook is where the renderer has just drawn it. ^/
@Mixin(GameRenderer.class)
public abstract class HudMixin {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;render(Lnet/minecraft/client/gui/GuiGraphics;F)V", shift = At.Shift.AFTER))
    private void buildbuddy$hud(CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        BuildBuddyHud.draw(mc, g);
        g.flush();
    }

    /^* The world is finished (a shader pack's last pass included): the tools' lines and labels go over it, under the hand. With a shader pack the ghost too. ^/
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/vertex/PoseStack;FJZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;)V", shift = At.Shift.AFTER))
    private void buildbuddy$gizmos(CallbackInfo ci) {
        if (ShaderPacks.inUse()) GhostRenderer.render(Minecraft.getInstance(), Frame.camera, Minecraft.getInstance().getMainRenderTarget());
        Gizmos.draw(Frame.camera);
    }
}
*///?}
