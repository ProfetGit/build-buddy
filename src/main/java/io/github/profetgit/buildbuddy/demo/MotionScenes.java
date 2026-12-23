package io.github.profetgit.buildbuddy.demo;

import static io.github.profetgit.buildbuddy.demo.Director.act;
import static io.github.profetgit.buildbuddy.demo.Director.camera;
import static io.github.profetgit.buildbuddy.demo.Director.cmd;
import static io.github.profetgit.buildbuddy.demo.Director.film;
import static io.github.profetgit.buildbuddy.demo.Director.until;
import static io.github.profetgit.buildbuddy.demo.Director.waitTicks;

import io.github.profetgit.buildbuddy.ghost.GhostRenderer;
import io.github.profetgit.buildbuddy.interaction.Interaction;
import io.github.profetgit.buildbuddy.placement.Orientation;
import io.github.profetgit.buildbuddy.placement.Placement;
import io.github.profetgit.buildbuddy.placement.Placements;
import io.github.profetgit.buildbuddy.ui.Ui;
import io.github.profetgit.buildbuddy.ui.WheelScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** The interface in motion, every frame kept (run it with FPS=60): the wheel, a panel, and a build being finished. */
final class MotionScenes {
    private MotionScenes() {
    }

    static void motion() {
        UiScenes.setup();
        film("wheel");
        waitTicks(4);
        act(() -> {
            WheelScreen.testHeld = true;
            Interaction.testMainDown = true;
        });
        waitTicks(16);
        for (int seg : new int[]{0, 1, 2, 4}) {
            act(() -> Ui.testMouse = UiScenes.segmentPoint(seg));
            waitTicks(8);
        }
        // let go on Materials: the wheel closes and the list opens
        act(() -> {
            WheelScreen.testHeld = false;
            Interaction.testMainDown = false;
        });
        waitTicks(20);
        act(() -> Minecraft.getInstance().gui.setScreen(null));
        waitTicks(12);
        film(null);
        act(() -> Ui.testMouse = null);

        Director.clean();
        int g = Director.G;
        Placement[] small = new Placement[1];
        cmd("fill -2 " + (g + 1) + " 3 14 " + (g + 12) + " 22 air");
        act(() -> {
            small[0] = new Placement("Garden shed", Samples.uniform(5, 3, 5), "buildbuddy:shed.litematic", Director.DIM, new BlockPos(0, g + 1, 6), Orientation.NONE);
            small[0].locked = true;
            Placements.add(small[0]);
            Placements.setMode(Placements.Mode.EDIT);
        });
        camera(2.5, g + 3, -5, 0, 10);
        until("motion/compared", 400, () -> GhostRenderer.verifierOf(small[0]) != null && GhostRenderer.verifierOf(small[0]).settled());
        waitTicks(20);
        film("done");
        waitTicks(4);
        cmd("fill 0 " + (g + 1) + " 6 4 " + (g + 1) + " 10 stone_bricks");
        waitTicks(20);
        cmd("fill 0 " + (g + 2) + " 6 4 " + (g + 3) + " 10 stone_bricks");
        until("motion/finished", 200, () -> GhostRenderer.verifierOf(small[0]).counts().done());
        waitTicks(70);
        film(null);
        // left alone for a while the hints open up to all of them, and a move of the view tucks them away again
        act(() -> Placements.setMode(Placements.Mode.IDLE));
        waitTicks(30);
        act(() -> Placements.setMode(Placements.Mode.EDIT));
        film("hints");
        waitTicks(150);
        film(null);
        cmd("fill -2 " + (g + 1) + " 3 14 " + (g + 8) + " 22 air");
        Director.clean();
    }
}
