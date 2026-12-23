package io.github.profetgit.buildbuddy.mixin;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;

/** The older versions sort the Controls screen by a fixed table of categories and fail on one that is not in it. */
@Mixin(KeyMapping.class)
public interface KeyMappingAccessor {
    //? if <1.21.9 {
    /*@org.spongepowered.asm.mixin.gen.Accessor("CATEGORY_SORT_ORDER")
    static java.util.Map<String, Integer> buildbuddy$order() {
        throw new AssertionError();
    }
    *///?}
}
