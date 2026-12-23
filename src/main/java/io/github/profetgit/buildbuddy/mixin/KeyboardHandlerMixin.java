package io.github.profetgit.buildbuddy.mixin;

import io.github.profetgit.buildbuddy.interaction.Interaction;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
    /** The Esc that ended a tool is still held: its key repeats must not open the pause menu. */
    @Unique
    private boolean buildbuddy$escapeUsed;

    @Unique
    private static boolean buildbuddy$debugHeld(Minecraft mc) {
        //? if >=1.21.9 {
        return mc.options.keyDebugModifier.isDown();
        //?} else {
        /*return org.lwjgl.glfw.GLFW.glfwGetKey(mc.getWindow().getWindow(), 292) == 1;
        *///?}
    }

    /** Esc leaves the tool in use, as it leaves a screen; with no tool in use it is the game's. */
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    //? if >=1.21.9 {
    private void buildbuddy$escape(long handle, int action, KeyEvent event, CallbackInfo ci) {
    //?} else {
    /*private void buildbuddy$escape(long handle, int key, int scancode, int action, int modifiers, CallbackInfo ci) {
        KeyEvent event = new KeyEvent(key, scancode, modifiers);
    *///?}
        Minecraft mc = Minecraft.getInstance();
        if (!event.isEscape() || handle == 0L || handle != mc.getWindow().handle()) return;
        if (action == 0) {
            buildbuddy$escapeUsed = false;
            return;
        }
        if (action == 1) buildbuddy$escapeUsed = mc.gui.screen() == null && mc.gui.overlay() == null && !buildbuddy$debugHeld(mc) && Interaction.onEscape(mc);
        if (buildbuddy$escapeUsed) ci.cancel();
    }
}
