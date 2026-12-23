package io.github.profetgit.buildbuddy.platform.forge;

//? forge {
/*import io.github.profetgit.buildbuddy.BuildBuddy;
import io.github.profetgit.buildbuddy.platform.Dirs;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

@Mod("buildbuddy")
public final class ForgeEntry {
    public ForgeEntry() {
        if (!FMLEnvironment.dist.isClient()) return;
        Dirs.set(FMLPaths.GAMEDIR.get(), FMLPaths.CONFIGDIR.get());
        BuildBuddy.init("forge");
    }
}
*///?}
