package io.github.profetgit.buildbuddy.mixin;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Demo scenes press keys through the game's own handler; it is private on 26.2. */
@Mixin(KeyboardHandler.class)
public interface KeyboardHandlerInvoker {
    @Invoker("keyPress")
    //? if >=1.21.9 {
    void buildbuddy$keyPress(long handle, int action, KeyEvent event);
    //?} else {
    /*void buildbuddy$keyPress(long handle, int key, int scancode, int action, int modifiers);
    *///?}
}
