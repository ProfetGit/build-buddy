package io.github.profetgit.buildbuddy.platform.fabric;

//? fabric {
import io.github.profetgit.buildbuddy.BuildBuddy;
import io.github.profetgit.buildbuddy.platform.Dirs;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;

/** Fabric and Quilt (Quilt loads the Fabric jar). */
public final class FabricEntry implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Dirs.set(FabricLoader.getInstance().getGameDir(), FabricLoader.getInstance().getConfigDir());
        BuildBuddy.init("fabric");
    }
}
//?}
