package io.github.profetgit.buildbuddy.mixin;

import io.github.profetgit.buildbuddy.interaction.GhostAim;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class PickBlockMixin {
    //? if >=26.1 {
    @Inject(method = "pickBlockOrEntity", at = @At("HEAD"), cancellable = true)
    //?} else {
    /*@Inject(method = "pickBlock", at = @At("HEAD"), cancellable = true)
    *///?}
    private void buildbuddy$pick(CallbackInfo ci) {
        if (GhostAim.pick((Minecraft) (Object) this)) ci.cancel();
    }
}
