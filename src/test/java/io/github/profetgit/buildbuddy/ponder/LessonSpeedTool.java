package io.github.profetgit.buildbuddy.ponder;

import io.github.profetgit.buildbuddy.TestBootstrap;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** How long the real lessons take to draw, picture by picture (LESSON_SPEED=ids or all). */
@EnabledIfEnvironmentVariable(named = "LESSON_SPEED", matches = ".+")
class LessonSpeedTool {
    @Test
    void measure() throws Exception {
        TestBootstrap.init();
        String which = System.getenv("LESSON_SPEED");
        StageRaster r = new StageRaster();
        StageRaster.Looks looks = JarLooks.INSTANCE;
        for (String id : (which.equals("all") ? "place,edit,layers,build,auto,materials,pick,box,paste" : which).split(",")) {
            Scene s = SceneReader.read(Files.readString(Path.of("src/main/resources/assets/buildbuddy/ponders/" + id + ".json")));
            double[] ms = new double[120];
            for (int round = 0; round < 2; round++) {
                for (int i = 0; i < ms.length; i++) {
                    Snapshot snap = Evaluator.at(s, s.duration * i / ms.length);
                    long t0 = System.nanoTime();
                    r.render(s, snap, looks, 2160, 1215, 4);
                    ms[i] = (System.nanoTime() - t0) / 1e6;
                }
            }
            double[] sorted = ms.clone();
            Arrays.sort(sorted);
            int worst = 0;
            for (int i = 0; i < ms.length; i++) if (ms[i] > ms[worst]) worst = i;
            System.out.printf("SPEED %s: median %.1f ms, p90 %.1f, worst %.1f at %.1f s%n", id, sorted[60], sorted[108], ms[worst], s.duration * worst / ms.length);
        }
    }
}
