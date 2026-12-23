package io.github.profetgit.buildbuddy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class BuildBuddy {
    public static final String MOD_ID = "buildbuddy";
    public static final Logger LOG = LoggerFactory.getLogger("Build Buddy");

    private BuildBuddy() {
    }

    /** Called once by the loader's entry class, on the client. */
    /** fabric (Quilt too), neoforge or forge. */
    public static String loader = "fabric";

    public static void init(String loader) {
        BuildBuddy.loader = loader;
        io.github.profetgit.buildbuddy.ui.Settings.load();
        LOG.info("Build Buddy ready ({})", loader);
    }
}
