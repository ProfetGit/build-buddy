package io.github.profetgit.buildbuddy.interaction;

import io.github.profetgit.buildbuddy.auto.AutoBuilder;
import io.github.profetgit.buildbuddy.ghost.GhostRenderer;
import io.github.profetgit.buildbuddy.placement.Placement;
import io.github.profetgit.buildbuddy.placement.Placements;
import io.github.profetgit.buildbuddy.ui.Chips;
import io.github.profetgit.buildbuddy.ui.Materials;
import io.github.profetgit.buildbuddy.verify.Verifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The ghost block under the crosshair: the pick-block key takes its item, and a wrong block says what belongs there. */
public final class GhostAim {
    private static final double REACH = 8;
    private static String shown = "";

    private record Aim(BlockState wanted, byte status, BlockState actual) {
    }

    private GhostAim() {
    }

    private static @Nullable Aim aim(Minecraft mc) {
        if (mc.level == null || mc.player == null || GhostRenderer.hidden) return null;
        Vec3 eye = mc.player.getEyePosition(), look = mc.player.getLookAngle();
        BlockHitResult real = mc.level.clip(new ClipContext(eye, eye.add(look.scale(REACH)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        boolean hit = real.getType() == HitResult.Type.BLOCK;
        double limit = hit ? real.getLocation().distanceTo(eye) : REACH;
        BlockPos last = null;
        for (double t = 0; t <= limit; t += 0.05) {
            BlockPos c = BlockPos.containing(eye.add(look.scale(t)));
            if (c.equals(last) || hit && c.equals(real.getBlockPos())) continue;
            last = c;
            Aim a = at(mc, c, false);
            if (a != null) return a;
        }
        return hit ? at(mc, real.getBlockPos(), true) : null;
    }

    /** What a placement wants in a cell that does not have it: an empty ghost cell, or (for the block looked at) a wrong one. */
    private static @Nullable Aim at(Minecraft mc, BlockPos c, boolean solid) {
        for (Placement p : Placements.all()) {
            Verifier v = p.locked && p.visible && p.ready() ? GhostRenderer.verifierOf(p) : null;
            if (v == null) continue;
            int layer = c.getY() - v.originY;
            if (layer < Math.max(0, p.layerLo) || p.layerHi >= 0 && layer > p.layerHi) continue;
            byte st = v.statusAt(c.getX(), c.getY(), c.getZ());
            if (solid ? st == Verifier.WRONG || st == Verifier.OFF : st == Verifier.MISSING) {
                return new Aim(v.expectedAt(c.getX(), c.getY(), c.getZ()), st, mc.level.getBlockState(c));
            }
        }
        return null;
    }

    /** The pick-block key. True when it was aimed at a ghost block and so is the mod's. */
    public static boolean pick(Minecraft mc) {
        if (mc.gui.screen() != null || mc.player == null || mc.player.isSpectator()) return false;
        Aim a = aim(mc);
        if (a == null) return false;
        Materials.Cost cost = Materials.costOf(a.wanted);
        // the upper half of a door or the head of a bed: the same item as the other half
        var item = cost != null ? cost.item() : a.wanted.getBlock().asItem();
        if (item == net.minecraft.world.item.Items.AIR) return false;
        if (!AutoBuilder.take(mc, item)) {
            Interaction.say(mc, "You have no " + a.wanted.getBlock().getName().getString());
        }
        return true;
    }

    /** Each frame outside the tools: a chip saying what the wrong block under the crosshair should be. */
    static void frame(Minecraft mc) {
        Aim a = mc.gui.screen() == null ? aim(mc) : null;
        shown = a != null && a.status != Verifier.MISSING ? describe(a.wanted, a.actual) : "";
        if (!shown.isEmpty()) Interaction.chips(mc, new Chips.Chip(mc.options.keyPickItem.getTranslatedKeyMessage().getString(), "Should be: " + shown));
    }

    /** Dev demo: the words of the hint on show, or empty. */
    public static String shown() {
        return shown;
    }

    private static String describe(BlockState wanted, BlockState actual) {
        boolean same = wanted.getBlock() == actual.getBlock();
        List<String> words = new ArrayList<>();
        for (Property<?> property : wanted.getProperties()) {
            String name = property.getName();
            // of the same block only what differs is worth saying; of another block, which way it goes
            if (same ? !actual.hasProperty(property) || wanted.getValue(property).equals(actual.getValue(property)) : !name.equals("facing") && !name.equals("axis")) continue;
            String value = wanted.getValue(property).toString().toLowerCase(Locale.ROOT);
            switch (name) {
                case "facing" -> words.add("facing " + value);
                case "rotation" -> words.add("turned to " + (int) (Integer.parseInt(value) * 22.5) + " degrees");
                case "axis" -> words.add("lying " + (value.equals("y") ? "upright" : value.equals("x") ? "east-west" : "north-south"));
                case "half" -> words.add(value + " half");
                case "type" -> words.add(value);
                case "open" -> words.add(value.equals("true") ? "open" : "closed");
                case "delay" -> words.add("delay " + value);
                case "mode" -> words.add(value + " mode");
                case "layers", "candles", "pickles", "eggs" -> words.add(value + " " + name);
                default -> {
                }
            }
        }
        if (same && words.isEmpty()) return "";
        String block = wanted.getBlock().getName().getString();
        return words.isEmpty() ? block : block + ", " + String.join(", ", words);
    }
}
