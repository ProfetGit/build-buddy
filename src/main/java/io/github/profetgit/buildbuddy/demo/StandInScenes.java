package io.github.profetgit.buildbuddy.demo;

import static io.github.profetgit.buildbuddy.demo.Director.G;
import static io.github.profetgit.buildbuddy.demo.Director.act;
import static io.github.profetgit.buildbuddy.demo.Director.camera;
import static io.github.profetgit.buildbuddy.demo.Director.check;
import static io.github.profetgit.buildbuddy.demo.Director.shot;
import static io.github.profetgit.buildbuddy.demo.Director.until;
import static io.github.profetgit.buildbuddy.demo.Director.waitTicks;

import io.github.profetgit.buildbuddy.ghost.GhostRenderer;
import io.github.profetgit.buildbuddy.interaction.GhostAim;
import io.github.profetgit.buildbuddy.placement.Orientation;
import io.github.profetgit.buildbuddy.placement.Placement;
import io.github.profetgit.buildbuddy.placement.Placements;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** Blocks the game draws without a block model (chests, banners, heads), picking a ghost block and the "Should be" hint. */
final class StandInScenes {
    private StandInScenes() {
    }

    private static final int Y = G + 1, Z = 6;
    static Placement shelf;

    private static String held() {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(Minecraft.getInstance().player.getMainHandItem().getItem()).toString();
    }

    private static void pickKey(Minecraft mc) {
        net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(mc.options.keyPickItem.saveString()));
    }

    static void standins() {
        Director.clean();
        VerifyScenes.cmd("fill -3 " + Y + " 2 15 " + (Y + 5) + " 12 air");
        act(() -> {
            shelf = new Placement("Shelf", Samples.standins(), "buildbuddy:shelf.litematic", Director.DIM, new BlockPos(0, Y, Z), Orientation.NONE);
            shelf.locked = true;
            Placements.add(shelf);
            Placements.setMode(Placements.Mode.IDLE);
        });
        camera(5.5, Y + 2.5, Z - 6, 0, 22);
        until("standins/compared with the world", 400, () -> GhostRenderer.verifierOf(shelf) != null && GhostRenderer.verifierOf(shelf).settled() && GhostRenderer.settled());
        waitTicks(30);
        shot("standins_1_front");

        // a wrong block where the spruce stairs go: the hint names it; the pick key on it takes the stairs
        VerifyScenes.cmd("gamemode creative @a");
        VerifyScenes.cmd("setblock 10 " + Y + " " + Z + " dirt");
        camera(10.5, Y + 1, Z - 2.2, 0, 41);
        act(() -> Director.hideHud(Minecraft.getInstance(), false));
        waitTicks(30);
        act(() -> check("standins/the hint names what belongs there", GhostAim.shown().equals("Spruce Stairs, facing north"), "'" + GhostAim.shown() + "'"));
        shot("standins_2_hint");
        act(() -> Director.hideHud(Minecraft.getInstance(), true));
        act(() -> pickKey(Minecraft.getInstance()));
        waitTicks(10);
        act(() -> check("standins/pick on a wrong block takes the wanted item", held().equals("minecraft:spruce_stairs"), held()));
        camera(0.5, Y, Z - 2.5, 0, 22);
        waitTicks(20);
        act(() -> pickKey(Minecraft.getInstance()));
        waitTicks(10);
        act(() -> check("standins/pick on an empty ghost cell takes its item", held().equals("minecraft:chest"), held()));
        camera(0.5, Y, Z - 2.5, 180, 50);
        waitTicks(20);
        act(() -> pickKey(Minecraft.getInstance()));
        waitTicks(10);
        act(() -> check("standins/away from the ghost the game picks as ever", held().equals("minecraft:grass_block"), held()));
    }
}
