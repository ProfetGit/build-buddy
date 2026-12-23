package io.github.profetgit.buildbuddy.mixin;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Before 1.21.9 a key press reaches only one of the functions bound to the key: with P the game's own social screen, and
 * Build Buddy's paste never heard it. Whoever shares a key with Build Buddy gets the press too, as the newer versions do it.
 * Forge and NeoForge hand it to all of them on their own.
 */
@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
    //? if <1.21.9 {
    /*@org.spongepowered.asm.mixin.Shadow
    @org.spongepowered.asm.mixin.Final
    private static java.util.Map<String, KeyMapping> ALL;

    @org.spongepowered.asm.mixin.Shadow
    private int clickCount;

    @org.spongepowered.asm.mixin.Shadow
    protected com.mojang.blaze3d.platform.InputConstants.Key key;

    @org.spongepowered.asm.mixin.Unique
    private static java.util.List<KeyMapping> buildbuddy$shared = java.util.List.of();

    @org.spongepowered.asm.mixin.Unique
    private static int[] buildbuddy$before = {};

    @org.spongepowered.asm.mixin.Unique
    private static boolean buildbuddy$ours(KeyMapping m) {
        return "key.category.buildbuddy.buildbuddy".equals(m.getCategory());
    }

    @org.spongepowered.asm.mixin.Unique
    private static int buildbuddy$clicks(KeyMapping m) {
        return ((KeyMappingMixin) (Object) m).clickCount;
    }

    /^* Every function on this key when Build Buddy is one of several, else nobody. ^/
    @org.spongepowered.asm.mixin.Unique
    private static java.util.List<KeyMapping> buildbuddy$sharing(com.mojang.blaze3d.platform.InputConstants.Key k) {
        if (!io.github.profetgit.buildbuddy.BuildBuddy.loader.equals("fabric") || k.equals(com.mojang.blaze3d.platform.InputConstants.UNKNOWN)) return java.util.List.of();
        java.util.List<KeyMapping> out = new java.util.ArrayList<>();
        boolean ours = false;
        for (KeyMapping m : ALL.values()) {
            if (!k.equals(((KeyMappingMixin) (Object) m).key)) continue;
            out.add(m);
            ours |= buildbuddy$ours(m);
        }
        return ours && out.size() > 1 ? out : java.util.List.of();
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "click", at = @org.spongepowered.asm.mixin.injection.At("HEAD"))
    private static void buildbuddy$countBefore(com.mojang.blaze3d.platform.InputConstants.Key k, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        buildbuddy$shared = buildbuddy$sharing(k);
        buildbuddy$before = buildbuddy$shared.stream().mapToInt(KeyMappingMixin::buildbuddy$clicks).toArray();
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "click", at = @org.spongepowered.asm.mixin.injection.At("TAIL"))
    private static void buildbuddy$clickAll(com.mojang.blaze3d.platform.InputConstants.Key k, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        for (int i = 0; i < buildbuddy$shared.size(); i++) {
            KeyMapping m = buildbuddy$shared.get(i);
            if (buildbuddy$clicks(m) == buildbuddy$before[i]) ((KeyMappingMixin) (Object) m).clickCount++;
        }
        buildbuddy$shared = java.util.List.of();
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "set", at = @org.spongepowered.asm.mixin.injection.At("TAIL"))
    private static void buildbuddy$setAll(com.mojang.blaze3d.platform.InputConstants.Key k, boolean down, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        // a toggled key (sneak, sprint) would switch back when told twice
        for (KeyMapping m : buildbuddy$sharing(k)) if (!(m instanceof net.minecraft.client.ToggleKeyMapping)) m.setDown(down);
    }
    *///?}
}
