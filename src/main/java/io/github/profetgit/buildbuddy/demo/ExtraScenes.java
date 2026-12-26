package io.github.profetgit.buildbuddy.demo;

import static io.github.profetgit.buildbuddy.demo.Director.G;
import static io.github.profetgit.buildbuddy.demo.Director.act;
import static io.github.profetgit.buildbuddy.demo.Director.camera;
import static io.github.profetgit.buildbuddy.demo.Director.check;
import static io.github.profetgit.buildbuddy.demo.Director.shot;
import static io.github.profetgit.buildbuddy.demo.Director.until;
import static io.github.profetgit.buildbuddy.demo.Director.waitTicks;

import io.github.profetgit.buildbuddy.command.DevCommands;
import io.github.profetgit.buildbuddy.ghost.GhostRenderer;
import io.github.profetgit.buildbuddy.interaction.ExtraHighlight;
import io.github.profetgit.buildbuddy.interaction.Interaction;
import io.github.profetgit.buildbuddy.placement.Orientation;
import io.github.profetgit.buildbuddy.placement.Placement;
import io.github.profetgit.buildbuddy.placement.Placements;
import io.github.profetgit.buildbuddy.ui.Settings;
import io.github.profetgit.buildbuddy.verify.Verifier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** Blocks standing where the blueprint has air: a finished hut with things in its empty cells. */
final class ExtraScenes {
    private ExtraScenes() {
    }

    private static final int Y = G + 1, Z = 6;
    static Placement hut;

    static void extras() {
        Director.clean();
        act(() -> Director.hideHud(Minecraft.getInstance(), false));
        VerifyScenes.cmd("fill -3 " + Y + " 2 15 " + (Y + 7) + " 18 air");
        act(() -> {
            hut = new Placement("Hut", Samples.hutWithYard(), "buildbuddy:hut.litematic", Director.DIM, new BlockPos(0, Y, Z), Orientation.NONE);
            hut.locked = true;
            Placements.add(hut);
            Placements.setMode(Placements.Mode.IDLE);
        });
        camera(5.5, G + 8, -3, 0, 30);
        until("extras/compared with the world", 400, () -> GhostRenderer.verifierOf(hut) != null && GhostRenderer.verifierOf(hut).settled());
        build();
        clutter();
        until("extras/the hut is counted", 200, () -> GhostRenderer.verifierOf(hut).settled() && GhostRenderer.verifierOf(hut).counts().todo() == 0);
        act(() -> check("extras/the hut itself is finished", GhostRenderer.verifierOf(hut).counts().done(), GhostRenderer.verifierOf(hut).counts().toString()));
        waitTicks(30);
        shot("extras_1_front");
        camera(5.5, G + 14, 3, 0, 55);
        waitTicks(30);
        shot("extras_2_above");
        act(() -> {
            check("extras/14 blocks are in the way", extra() == 14, "extra " + extra());
            check("extras/all of them are marked", ExtraHighlight.shown() == 14, "marked " + ExtraHighlight.shown());
            Verifier v = GhostRenderer.verifierOf(hut);
            check("extras/short grass, snow and water are not", v.statusAt(8, Y, Z + 1) == Verifier.NONE && v.statusAt(10, Y, Z + 2) == Verifier.NONE && v.statusAt(2, Y, Z + 3) == Verifier.NONE,
                v.statusAt(8, Y, Z + 1) + " " + v.statusAt(10, Y, Z + 2) + " " + v.statusAt(2, Y, Z + 3));
        });
        camera(5.5, G + 8, -3, 0, 30);

        act(() -> DevCommands.run("/buildbuddy layer 1"));
        waitTicks(20);
        act(() -> check("extras/the layer window limits the marks", ExtraHighlight.shown() == 5, "marked " + ExtraHighlight.shown()));
        shot("extras_3_layer");
        act(() -> DevCommands.run("/buildbuddy layer all"));

        act(() -> hut.visible = false);
        waitTicks(10);
        act(() -> check("extras/a hidden placement has no marks", ExtraHighlight.shown() == 0, "marked " + ExtraHighlight.shown()));
        act(() -> hut.visible = true);
        until("extras/shown again", 400, () -> GhostRenderer.verifierInPlace(hut) != null && GhostRenderer.verifierInPlace(hut).settled() && ExtraHighlight.shown() == 14);

        act(() -> {
            Settings.get().showExtras = false;
            Settings.changed();
        });
        waitTicks(25);
        act(() -> check("extras/switched off: no marks, no count", ExtraHighlight.shown() == 0 && extra() == 0, "marked " + ExtraHighlight.shown() + ", extra " + extra()));
        shot("extras_4_off");
        act(() -> {
            Settings.get().showExtras = true;
            Settings.changed();
        });

        act(() -> {
            hut.origin = hut.origin.offset(0, 0, 1);
            hut.lastMoveNs = System.nanoTime();
        });
        until("extras/moved: looked at where it is now", 400, () -> GhostRenderer.verifierInPlace(hut) != null && GhostRenderer.verifierInPlace(hut).settled() && GhostRenderer.verifierInPlace(hut).originZ == Z + 1);
        waitTicks(20);
        act(() -> check("extras/moved: the marks are counted anew", extra() != 14 && ExtraHighlight.shown() == extra(), "extra " + extra() + ", marked " + ExtraHighlight.shown()));
        act(() -> {
            hut.origin = hut.origin.offset(0, 0, -1);
            hut.lastMoveNs = System.nanoTime();
        });
        until("extras/moved back", 400, () -> GhostRenderer.verifierInPlace(hut) != null && GhostRenderer.verifierInPlace(hut).settled() && extra() == 14);

        Placement[] shed = new Placement[1];
        act(() -> {
            shed[0] = new Placement("Shed", Samples.uniform(2, 2, 2), "buildbuddy:shed.litematic", Director.DIM, new BlockPos(8, Y, Z + 3), Orientation.NONE);
            shed[0].locked = true;
            Placements.add(shed[0]);
            Placements.select(hut);
        });
        until("extras/what another placement wants there is not extra", 400, () -> extra() == 6);
        act(() -> Placements.remove(shed[0]));
        until("extras/and is again once it is gone", 400, () -> extra() == 14);

        // moving it gave it a fresh look at a finished hut: one block of work, so that it is a build that gets finished
        set(0, 0, 0, "air");
        until("extras/a hole in the floor", 100, () -> GhostRenderer.verifierOf(hut).counts().todo() == 1);
        set(0, 0, 0, "stone_bricks");
        until("extras/mended", 100, () -> GhostRenderer.verifierOf(hut).counts().done());
        act(() -> Interaction.keepFinished = false);
        set(3, 2, 0, "air");
        until("extras/breaking one is seen", 100, () -> extra() == 13);
        waitTicks(60);
        act(() -> check("extras/the finished ghost stays while blocks are in the way", Placements.all().contains(hut), String.valueOf(Placements.all().size())));
        fill(4, 1, 4, 4, 2, 4, "air");
        fill(8, 0, 3, 9, 1, 4, "air");
        until("extras/only the pillar left", 100, () -> extra() == 3 && ExtraHighlight.shown() == 3);
        shot("extras_5_pillar_left");
        fill(8, 0, 6, 8, 2, 6, "air");
        until("extras/cleared: the ghost goes like any finished one", 200, () -> !Placements.all().contains(hut));
        waitTicks(10);
        act(() -> check("extras/no marks remain", ExtraHighlight.shown() == 0, "marked " + ExtraHighlight.shown()));
        act(() -> Interaction.keepFinished = true);
        // the hut stays standing in the middle of the sunk build: the ground under its floor must not shine through it

        // a build with nothing but air, sunk into the ground: every block of one layer of grass is in the way
        act(() -> {
            hut = new Placement("Cellar", Samples.empty(72, 1, 72), "buildbuddy:cellar.litematic", Director.DIM, new BlockPos(-33, G, Z), Orientation.NONE);
            hut.locked = true;
            Placements.add(hut);
        });
        until("extras/sunk: looked at", 600, () -> GhostRenderer.verifierOf(hut) != null && GhostRenderer.verifierOf(hut).settled() && ExtraHighlight.shown() == 4000);
        act(() -> check("extras/sunk: all counted, the marks capped", extra() == 72 * 72, "extra " + extra() + ", marked " + ExtraHighlight.shown()));
        waitTicks(30);
        shot("extras_6_sunk");
        Director.measure("extras, 4000 marks");

        // one block walled in on every side: still found, through the walls
        act(() -> Placements.remove(hut));
        VerifyScenes.cmd("fill 3 " + Y + " " + Z + " 5 " + (Y + 2) + " " + (Z + 2) + " stone");
        act(() -> {
            hut = new Placement("Shell", Samples.shell(3, 1), "buildbuddy:shell.litematic", Director.DIM, new BlockPos(3, Y, Z), Orientation.NONE);
            hut.locked = true;
            Placements.add(hut);
        });
        camera(5.5, Y + 4, Z - 4, 10, 30);
        until("extras/buried: looked at", 400, () -> GhostRenderer.verifierOf(hut) != null && GhostRenderer.verifierOf(hut).settled() && ExtraHighlight.shown() == 1);
        waitTicks(30);
        act(() -> check("extras/buried: all six sides of a walled in block show", ExtraHighlight.faces() == 6, "faces " + ExtraHighlight.faces()));
        shot("extras_7_buried");
        act(() -> Placements.remove(hut));
        VerifyScenes.cmd("fill -3 " + Y + " 2 15 " + (Y + 7) + " 18 air");
        act(() -> Director.hideHud(Minecraft.getInstance(), true));
    }

    private static int extra() {
        Verifier v = GhostRenderer.verifierOf(hut);
        return v == null ? -1 : v.counts().extra();
    }

    private static void fill(int x0, int y0, int z0, int x1, int y1, int z1, String block) {
        VerifyScenes.cmd("fill " + x0 + " " + (Y + y0) + " " + (Z + z0) + " " + x1 + " " + (Y + y1) + " " + (Z + z1) + " " + block);
    }

    private static void set(int x, int y, int z, String block) {
        VerifyScenes.cmd("setblock " + x + " " + (Y + y) + " " + (Z + z) + " " + block);
    }

    private static void build() {
        fill(0, 0, 0, 6, 0, 6, "stone_bricks");
        fill(0, 1, 0, 6, 3, 6, "oak_planks");
        fill(1, 1, 1, 5, 3, 5, "air");
        set(3, 2, 0, "air");
        set(2, 0, 3, "air");
    }

    /** 14 blocks in the way (yard 8 dirt and 3 cobblestone, 1 in the window, 2 inside), and three things that must not count. */
    private static void clutter() {
        fill(8, 0, 3, 9, 1, 4, "dirt");
        fill(8, 0, 6, 8, 2, 6, "cobblestone");
        set(3, 2, 0, "stone");
        fill(4, 0 + 1, 4, 4, 2, 4, "dirt");
        set(8, 0, 1, "short_grass");
        set(10, 0, 2, "snow");
        set(2, 0, 3, "water");
    }
}
