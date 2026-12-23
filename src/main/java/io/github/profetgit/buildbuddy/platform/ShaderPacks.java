package io.github.profetgit.buildbuddy.platform;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;

/** Whether a shader pack draws the world right now (Iris, or Oculus, which has the same interface). */
public final class ShaderPacks {
    private static MethodHandle inUse;
    private static boolean looked;

    private ShaderPacks() {
    }

    public static boolean inUse() {
        if (!looked) {
            looked = true;
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                Object instance = api.getMethod("getInstance").invoke(null);
                inUse = MethodHandles.publicLookup().unreflect(api.getMethod("isShaderPackInUse")).bindTo(instance);
            } catch (ReflectiveOperationException | LinkageError e) {
                inUse = null;
            }
        }
        if (inUse == null) return false;
        try {
            return (boolean) inUse.invoke();
        } catch (Throwable e) {
            return false;
        }
    }
}
