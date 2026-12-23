package io.github.profetgit.buildbuddy.demo;

import static io.github.profetgit.buildbuddy.demo.Director.G;
import static io.github.profetgit.buildbuddy.demo.Director.act;
import static io.github.profetgit.buildbuddy.demo.Director.camera;
import static io.github.profetgit.buildbuddy.demo.Director.check;
import static io.github.profetgit.buildbuddy.demo.Director.cmd;
import static io.github.profetgit.buildbuddy.demo.Director.until;
import static io.github.profetgit.buildbuddy.demo.Director.waitTicks;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.profetgit.buildbuddy.command.DevCommands;
import io.github.profetgit.buildbuddy.ghost.GhostRenderer;
import io.github.profetgit.buildbuddy.interaction.Interaction;
import io.github.profetgit.buildbuddy.interaction.Keys;
import io.github.profetgit.buildbuddy.interaction.Selecting;
import io.github.profetgit.buildbuddy.mixin.KeyboardHandlerInvoker;
import io.github.profetgit.buildbuddy.paste.Paste;
import io.github.profetgit.buildbuddy.paste.PasteJob;
import io.github.profetgit.buildbuddy.placement.Placement;
import io.github.profetgit.buildbuddy.placement.PlacementStore;
import io.github.profetgit.buildbuddy.placement.Placements;
import io.github.profetgit.buildbuddy.placement.Placements.Mode;
import io.github.profetgit.buildbuddy.placement.Session;
import io.github.profetgit.buildbuddy.ui.PlacedScreen;
import io.github.profetgit.buildbuddy.ui.Tool;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;

/** The awkward moments: leaving in the middle of something, changing your mind, portals, the top of the world. */
final class EdgeScenes {
    private static Placement a, b;
    private static BlockPos was;

    private EdgeScenes() {
    }

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    private static String state() {
        Placement p = Placements.active();
        return Placements.mode() + ", active " + (p == null ? "none" : p.name) + ", " + Placements.all().size() + " placed, screen " + (mc().gui.screen() == null ? "none" : mc().gui.screen().getClass().getSimpleName());
    }

    private static long unlocked() {
        return Placements.all().stream().filter(p -> !p.locked).count();
    }

    /** Presses, holds and lets go of Esc through the game's keyboard handler. */
    private static void escape() {
        act(() -> {
            KeyboardHandlerInvoker keys = (KeyboardHandlerInvoker) mc().keyboardHandler;
            KeyEvent esc = new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0);
            long w = mc().getWindow().handle();
            Press.raw(keys, w, 1, esc);
            // the repeats of a key held a moment too long
            if (mc().gui.screen() == null) Press.raw(keys, w, 2, esc);
            Press.raw(keys, w, 0, esc);
        });
        waitTicks(4);
    }

    private static void closeScreen() {
        act(() -> mc().gui.setScreen(null));
        waitTicks(4);
    }

    /** Two builds side by side, the first in front of the player, the second far to the right, both put down. */
    private static void two() {
        Director.clean();
        act(() -> {
            Placements.clear();
            DevCommands.run("/buildbuddy sample");
        });
        until("edges/blueprint loaded", 200, () -> DevCommands.loadedBlueprint() != null);
        act(() -> {
            DevCommands.run("/buildbuddy place 0 " + (G + 1) + " 6");
            a = Placements.active();
            DevCommands.run("/buildbuddy place 60 " + (G + 1) + " 6");
            b = Placements.active();
        });
        camera(5.5, G + 6, -16, 0, 12);
        until("edges/baked", 600, () -> GhostRenderer.verifierOf(a) != null && GhostRenderer.verifierOf(a).settled() && GhostRenderer.verifierOf(b) != null && GhostRenderer.verifierOf(b).settled());
        waitTicks(4);
    }

    private static void takeInHand() {
        act(() -> DevCommands.run("/buildbuddy place"));
        waitTicks(4);
    }

    static void edges() {
        placing();
        rejoin();
        placedList();
        escapes();
        height();
        portal();
        pastes();
        act(() -> {
            Placements.clear();
            PlacementStore.markDirty();
        });
        waitTicks(4);
    }

    private static void placing() {
        two();
        act(() -> {
            Placements.select(a);
            Placements.remember(a);
            a.set(a.origin.north(2), a.orientation);
        });
        takeInHand();
        act(() -> check("edges/a third ghost is in the hand", Placements.mode() == Mode.PLACING && unlocked() == 1, state()));
        PlaceScenes.ctrlTap(Keys.UNDO, false);
        act(() -> {
            check("edges/Ctrl+Z while placing puts the ghost away", unlocked() == 0 && Placements.all().size() == 2 && Placements.mode() == Mode.IDLE, state());
            check("edges/and leaves the other builds alone", a.origin.getZ() == 4, "z " + a.origin.getZ());
            check("edges/and the build worked on before is the one again", Placements.active() == a, state());
        });
        takeInHand();
        act(() -> PlaceScenes.tap(Keys.REMOVE));
        waitTicks(4);
        act(() -> check("edges/Delete while placing puts the ghost away", unlocked() == 0 && Placements.mode() == Mode.IDLE, state()));
        act(() -> Placements.clear());
        two();
        takeInHand();
        act(() -> Placements.select(a));
        waitTicks(4);
        act(() -> check("edges/picking another build while placing leaves no stuck ghost", unlocked() == 0 && Placements.all().size() == 2, state()));
        takeInHand();
        act(() -> Interaction.enterEdit(mc()));
        waitTicks(4);
        act(() -> check("edges/Edit while placing edits a build that is there", unlocked() == 0 && Placements.mode() == Mode.EDIT && Placements.active() != null && Placements.active().locked, state()));
        act(() -> Placements.setMode(Mode.IDLE));
        // holding it in the hand: history and the build keep apart
        act(() -> {
            Placements.select(a);
            Placements.setMode(Mode.EDIT);
        });
        camera(2.5, G + 1, -12, 0, 0.6f);
        waitTicks(10);
        act(() -> {
            Placements.remember(b);
            b.set(b.origin.north(3), b.orientation);
            PlaceScenes.hold(mc().options.keyAttack);
        });
        waitTicks(4);
        act(() -> check("edges/the build is being carried", Interaction.grabbing(), state()));
        PlaceScenes.ctrlTap(Keys.UNDO, false);
        act(() -> check("edges/Ctrl+Z while carrying moves nothing else", b.origin.getZ() == 3 && Placements.active() == a && Interaction.grabbing(), "b z " + b.origin.getZ() + ", " + state()));
        act(() -> PlaceScenes.release(mc().options.keyAttack));
        waitTicks(4);
    }

    /** What leaving and coming back does: the file is written, forgotten and read again. */
    private static void rejoin() {
        two();
        act(() -> Placements.select(a));
        takeInHand();
        act(() -> {
            Placements.select(a);
            Placements.setMode(Mode.IDLE);
        });
        waitTicks(3);
        takeInHand();
        String[] name = new String[1];
        act(() -> {
            name[0] = a.name;
            PlacementStore.markDirty();
            PlacementStore.flush(true);
            Placements.clear();
            GhostRenderer.clear();
            PlacementStore.load(Session.key());
        });
        until("edges/rejoin: blueprints back", 300, () -> !Placements.all().isEmpty() && Placements.all().stream().allMatch(Placement::ready));
        waitTicks(4);
        act(() -> check("edges/rejoin: a ghost that was only being aimed is not left behind", Placements.all().size() == 2 && unlocked() == 0, state()));
        two();
        act(() -> {
            Placements.select(a);
            name[0] = a.name;
        });
        waitTicks(2);
        act(() -> {
            PlacementStore.markDirty();
            PlacementStore.flush(true);
            Placements.clear();
            GhostRenderer.clear();
            PlacementStore.load(Session.key());
        });
        until("edges/rejoin: ready again", 300, () -> !Placements.all().isEmpty() && Placements.all().stream().allMatch(Placement::ready));
        until("edges/rejoin: compared with the world", 400, () -> Placements.all().stream().allMatch(p -> GhostRenderer.verifierOf(p) != null));
        waitTicks(4);
        act(() -> {
            check("edges/rejoin: the build being worked on is still the one", Placements.active() != null && Placements.active().name.equals(name[0]), state());
            check("edges/rejoin: Layers can be used at once", Tool.LAYERS.why(mc()).isEmpty(), "\"" + Tool.LAYERS.why(mc()) + "\"");
        });
    }

    private static void placedList() {
        two();
        // the crosshair is on the first build; the list is asked for the second one, which is hidden
        act(() -> {
            Placements.select(a);
            b.visible = false;
            mc().gui.setScreen(new PlacedScreen());
        });
        waitTicks(12);
        act(() -> {
            UiScenes.click(((PlacedScreen) mc().gui.screen()).anchor("edit:1"));
        });
        waitTicks(6);
        act(() -> check("edges/Edit in the list edits the build of that row, and shows it", Placements.active() == b && Placements.mode() == Mode.EDIT && b.visible, state() + ", visible " + b.visible));
        // hiding what is being edited
        act(() -> {
            was = b.origin;
            b.visible = false;
        });
        waitTicks(4);
        act(() -> PlaceScenes.scroll(mc(), 1));
        waitTicks(3);
        act(() -> check("edges/a hidden build is not moved by the scroll wheel", b.origin.equals(was) && Placements.mode() == Mode.IDLE, state() + ", moved " + !b.origin.equals(was)));
    }

    private static void escapes() {
        two();
        takeInHand();
        escape();
        act(() -> check("edges/Esc while placing cancels it, no menu", unlocked() == 0 && Placements.mode() == Mode.IDLE && mc().gui.screen() == null, state()));
        closeScreen();
        act(() -> {
            Placements.select(a);
            Placements.setMode(Mode.EDIT);
            was = a.origin;
        });
        camera(2.5, G + 1, -12, 0, 0.6f);
        waitTicks(10);
        act(() -> PlaceScenes.hold(mc().options.keyAttack));
        waitTicks(3);
        act(() -> {
            mc().player.setYRot(20);
            mc().player.yRotO = 20;
        });
        waitTicks(4);
        act(() -> check("edges/carried away", Interaction.grabbing() && !a.origin.equals(was), a.origin.toShortString()));
        escape();
        act(() -> {
            check("edges/Esc while carrying puts it back", a.origin.equals(was) && !Interaction.grabbing() && mc().gui.screen() == null, a.origin.toShortString() + ", " + state());
            PlaceScenes.release(mc().options.keyAttack);
        });
        closeScreen();
        act(() -> {
            Placements.select(a);
            Placements.setMode(Mode.EDIT);
        });
        waitTicks(3);
        escape();
        act(() -> check("edges/Esc ends editing, no menu", Placements.mode() == Mode.IDLE && mc().gui.screen() == null, state()));
        closeScreen();
        act(() -> Selecting.start(mc()));
        waitTicks(3);
        escape();
        act(() -> check("edges/Esc leaves the Save box, no menu", Placements.mode() == Mode.IDLE && mc().gui.screen() == null, state()));
        closeScreen();
        act(() -> Placements.setMode(Mode.IDLE));
        escape();
        act(() -> check("edges/Esc with no tool opens the menu as always", mc().gui.screen() != null, state()));
        closeScreen();
    }

    private static void height() {
        two();
        act(() -> {
            Placements.select(a);
            Placements.setMode(Mode.EDIT);
            a.set(new BlockPos(0, mc().level.getMinY() + 2, 6), a.orientation);
            mc().player.setXRot(90);
            mc().player.xRotO = 90;
        });
        waitTicks(6);
        for (int i = 0; i < 6; i++) {
            act(() -> PlaceScenes.scroll(mc(), 1));
            waitTicks(1);
        }
        act(() -> check("edges/a build cannot be pushed out through the bottom of the world", a.origin.getY() == mc().level.getMinY(), "y " + a.origin.getY() + ", bottom " + mc().level.getMinY()));
        act(() -> {
            Placements.setMode(Mode.IDLE);
            DevCommands.run("/buildbuddy place");
            Interaction.testModifiers = 1;
        });
        camera(5.5, G + 6, -16, 0, 12);
        waitTicks(6);
        for (int i = 0; i < 8; i++) {
            act(() -> PlaceScenes.scroll(mc(), 60));
            waitTicks(2);
        }
        act(() -> {
            Interaction.testModifiers = -1;
            Placement p = Placements.active();
            check("edges/an aimed build stays under the top of the world", p.origin.getY() + p.sizeY() <= mc().level.getMaxY() + 1, "top " + (p.origin.getY() + p.sizeY()) + ", world " + (mc().level.getMaxY() + 1));
        });
        waitTicks(4);
        act(() -> PlaceScenes.tap(Keys.REMOVE));
        waitTicks(4);
        // a corner of the Save box on ground 90 blocks away
        act(() -> {
            if (Placements.mode() != Mode.IDLE) Interaction.enterEdit(mc());
            Placements.clear();
        });
        camera(-20.5, G + 1, -30, 0, 1.0f);
        waitTicks(6);
        act(() -> Selecting.start(mc()));
        waitTicks(3);
        act(() -> Selecting.onAttack(mc()));
        waitTicks(2);
        act(() -> {
            mc().player.setXRot(30);
            mc().player.xRotO = 30;
        });
        waitTicks(4);
        act(() -> {
            Selecting.onAttack(mc());
            int d = Selecting.box() == null ? 0 : Selecting.box().sizeZ();
            check("edges/a Save box corner reaches ground 90 blocks away", d > 70, "box is " + d + " deep");
            Selecting.cancel(mc());
        });
    }

    private static void portal() {
        two();
        act(() -> {
            Placements.select(a);
            Placements.setMode(Mode.EDIT);
            was = a.origin;
        });
        waitTicks(3);
        cmd("execute in minecraft:the_nether run tp Builder 0 200 0");
        until("edges/portal: in the Nether", 600, () -> mc().level != null && mc().level.dimension().identifier().getPath().equals("the_nether") && mc().gui.screen() == null);
        waitTicks(10);
        act(() -> {
            PlaceScenes.scroll(mc(), 1);
            PlaceScenes.scroll(mc(), 1);
        });
        waitTicks(3);
        act(() -> {
            check("edges/portal: the scroll wheel is the player's again", Placements.mode() == Mode.IDLE && a.origin.equals(was), state() + ", moved " + !a.origin.equals(was));
            check("edges/portal: the tools say where the build is", Tool.LAYERS.why(mc()).contains("Overworld"), "\"" + Tool.LAYERS.why(mc()) + "\"");
            DevCommands.run("/buildbuddy place");
        });
        waitTicks(5);
        cmd("execute in minecraft:overworld run tp Builder 5.5 " + (G + 6) + " -16 0 12");
        until("edges/portal: back", 600, () -> mc().level != null && mc().level.dimension().identifier().getPath().equals("overworld") && mc().gui.screen() == null);
        waitTicks(20);
        act(() -> {
            Placement p = Placements.active();
            check("edges/portal: a ghost in the hand comes along", p != null && !p.locked && p.dimension.equals(Director.DIM), state() + (p == null ? "" : ", " + p.dimension));
            PlaceScenes.tap(Keys.MAIN);
        });
        waitTicks(5);
    }

    private static void pastes() {
        two();
        cmd("gamemode creative Builder");
        waitTicks(6);
        for (int i = 0; i < 2; i++) {
            int n = i;
            until("edges/pastes: ready " + (n + 1), 300, () -> Paste.ready(n == 0 ? a : b) && !Paste.busy());
            act(() -> Paste.start(mc(), n == 0 ? a : b));
            until("edges/pastes: pasted " + (n + 1), 600, () -> Paste.job() != null && Paste.job().state() == PasteJob.State.DONE && Paste.lastReport.startsWith("Pasted"));
            act(() -> Paste.lastReport = "");
            waitTicks(6);
        }
        act(() -> check("edges/pastes: both ghosts went", Placements.all().isEmpty(), state()));
        // straight after each other, the second before the first is through
        act(() -> {
            Interaction.undo(mc());
            Interaction.undo(mc());
        });
        until("edges/pastes: undone", 900, () -> !Paste.busy() && Paste.job() != null && Paste.job().state() == PasteJob.State.UNDONE);
        waitTicks(10);
        act(() -> {
            check("edges/pastes: undoing both brings both ghosts back", Placements.all().containsAll(List.of(a, b)), state());
            int left = 0;
            for (Placement p : List.of(a, b)) for (BlockPos q : BlockPos.betweenClosed(p.origin, p.origin.offset(p.sizeX() - 1, p.sizeY() - 1, p.sizeZ() - 1))) if (!mc().level.getBlockState(q).isAir()) left++;
            check("edges/pastes: and both builds are out of the world", left == 0, left + " blocks left");
        });
    }
}
