package io.github.profetgit.buildbuddy.demo;

import static io.github.profetgit.buildbuddy.demo.Director.G;
import static io.github.profetgit.buildbuddy.demo.Director.act;
import static io.github.profetgit.buildbuddy.demo.Director.camera;
import static io.github.profetgit.buildbuddy.demo.Director.check;
import static io.github.profetgit.buildbuddy.demo.Director.cmd;
import static io.github.profetgit.buildbuddy.demo.Director.film;
import static io.github.profetgit.buildbuddy.demo.Director.until;
import static io.github.profetgit.buildbuddy.demo.Director.waitTicks;

import io.github.profetgit.buildbuddy.command.DevCommands;
import io.github.profetgit.buildbuddy.ghost.GhostRenderer;
import io.github.profetgit.buildbuddy.interaction.Interaction;
import io.github.profetgit.buildbuddy.placement.Placement;
import io.github.profetgit.buildbuddy.placement.Placements;
import java.util.Locale;
import net.minecraft.client.Minecraft;

/** A build being aimed or carried stays on the ground the player looks at: it never comes to the player by itself. */
final class AimScenes {
    private static double nearest;

    private AimScenes() {
    }

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    /** How far the middle of the build is from the player, sideways. */
    private static double away(Placement p) {
        return Math.hypot(p.centerX() - mc().player.getX(), p.centerZ() - mc().player.getZ());
    }

    /** Turns the view evenly from one pitch to another, a little each tick, keeping the nearest the build came. */
    private static void sweep(float from, float to, int ticks) {
        for (int i = 0; i <= ticks; i++) {
            float pitch = from + (to - from) * i / ticks;
            act(() -> {
                mc().player.setXRot(pitch);
                mc().player.xRotO = pitch;
                if (Placements.active() != null) nearest = Math.min(nearest, away(Placements.active()));
            });
            waitTicks(1);
        }
    }

    static void aim() {
        Director.clean();
        cmd("fill -20 " + (G + 1) + " -20 40 " + (G + 12) + " 40 air");
        act(() -> DevCommands.run("/buildbuddy sample"));
        until("aim/blueprint loaded", 200, () -> DevCommands.loadedBlueprint() != null);
        camera(5.5, G + 1, -10, 0, 5);
        waitTicks(15);
        act(() -> DevCommands.run("/buildbuddy place"));
        waitTicks(20);
        // from the ground 18 blocks off, up over the horizon to the sky and back
        film("aim");
        act(() -> nearest = 1e9);
        sweep(5, -25, 40);
        waitTicks(4);
        act(() -> {
            Placement p = Placements.active();
            check("aim/looking up at the sky: the build does not come to the player", away(p) > 14 && nearest > 14, String.format(Locale.ROOT, "%.0f away, nearest %.0f", away(p), nearest));
            check("aim/and it stands on the ground", p.origin.getY() == G + 1, "y " + p.origin.getY() + ", ground " + (G + 1));
        });
        sweep(-25, 5, 40);
        waitTicks(6);
        film(null);
        act(() -> {
            mc().player.setXRot(1.0f);
            mc().player.xRotO = 1.0f;
        });
        waitTicks(4);
        act(() -> {
            Placement p = Placements.active();
            check("aim/ground 90 blocks away is still the ground looked at", away(p) > 80 && away(p) < 100 && p.origin.getY() == G + 1, String.format(Locale.ROOT, "%.0f away, y %d", away(p), p.origin.getY()));
        });
        // grass and flowers right in front of the player are not what is aimed at
        cmd("fill 3 " + (G + 1) + " -8 8 " + (G + 1) + " -6 short_grass");
        act(() -> {
            mc().player.setXRot(4.5f);
            mc().player.xRotO = 4.5f;
        });
        waitTicks(8);
        act(() -> {
            mc().player.setXRot(12f);
            mc().player.xRotO = 12f;
        });
        waitTicks(6);
        act(() -> {
            Placement p = Placements.active();
            check("aim/grass in front of the player does not catch the build", away(p) > 6 && p.origin.getY() == G + 1, String.format(Locale.ROOT, "%.1f away, y %d", away(p), p.origin.getY()));
        });
        cmd("fill 3 " + (G + 1) + " -8 8 " + (G + 1) + " -6 air");

        // carrying: taken by the wall at eye height, then the view goes down to the ground in front of it and up again
        UiScenes.setup();
        act(() -> Placements.setMode(Placements.Mode.EDIT));
        until("aim/baked and drawn", 600, () -> GhostRenderer.settled() && GhostRenderer.drawn(Placements.active()));
        camera(2.5, G + 1, -12, 0, 0.6f);
        waitTicks(15);
        act(() -> PlaceScenes.hold(mc().options.keyAttack));
        waitTicks(4);
        act(() -> {
            check("aim/the wall is picked up", Interaction.grabbing(), "grabbing " + Interaction.grabbing());
            nearest = 1e9;
        });
        double[] first = new double[1];
        act(() -> first[0] = Placements.active().origin.getZ() - mc().player.getZ());
        film("carry");
        sweep(0.6f, 9, 40);
        waitTicks(6);
        act(() -> {
            // the eye is 1.62 up: nine degrees down is ground 10.2 blocks ahead
            double front = Placements.active().origin.getZ() - mc().player.getZ();
            check("aim/carried: the wall stands on the ground looked at", Math.abs(front - 10.2) < 1.6, String.format(Locale.ROOT, "%.1f blocks ahead, was %.1f", front, first[0]));
        });
        sweep(9, -25, 45);
        waitTicks(6);
        act(() -> {
            double front = Placements.active().origin.getZ() - mc().player.getZ();
            check("aim/carried: looking up does not bring it to the player", front > 10, String.format(Locale.ROOT, "%.1f blocks ahead", front));
        });
        film(null);
        act(() -> PlaceScenes.release(mc().options.keyAttack));
        waitTicks(4);
        UiScenes.teardown();
    }
}
