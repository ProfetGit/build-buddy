package io.github.profetgit.buildbuddy.verify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.profetgit.buildbuddy.blueprint.Blueprint;
import io.github.profetgit.buildbuddy.blueprint.PaletteEntry;
import io.github.profetgit.buildbuddy.blueprint.Region;
import io.github.profetgit.buildbuddy.ghost.OrientedRegion;
import io.github.profetgit.buildbuddy.placement.Orientation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class VerifierTest {
    @BeforeAll
    static void boot() {
        io.github.profetgit.buildbuddy.TestBootstrap.init();
    }

    /** A world that is a map of blocks, with chunks that can be unloaded. */
    static final class FakeWorld implements WorldView {
        final Map<Long, BlockState> blocks = new HashMap<>();
        final Set<Long> unloaded = new HashSet<>();

        void set(int x, int y, int z, BlockState s) {
            blocks.put(BlockPos.asLong(x, y, z), s);
        }

        @Override
        public BlockState get(int x, int y, int z) {
            return blocks.getOrDefault(BlockPos.asLong(x, y, z), Blocks.AIR.defaultBlockState());
        }

        @Override
        public boolean loaded(int cx, int cz) {
            return !unloaded.contains(((long) cx << 32) | (cz & 0xFFFFFFFFL));
        }
    }

    private static Blueprint blueprint(int sx, int sy, int sz, java.util.function.BiFunction<int[], Integer, BlockState> fill) {
        List<PaletteEntry> palette = new ArrayList<>(List.of(PaletteEntry.AIR));
        Map<BlockState, Integer> index = new HashMap<>();
        short[] blocks = new short[sx * sy * sz];
        for (int y = 0; y < sy; y++) {
            for (int z = 0; z < sz; z++) {
                for (int x = 0; x < sx; x++) {
                    BlockState s = fill.apply(new int[]{x, y, z}, 0);
                    if (s == null || s.isAir()) continue;
                    int id = index.computeIfAbsent(s, k -> {
                        palette.add(PaletteEntry.of(k));
                        return palette.size() - 1;
                    });
                    blocks[(y * sz + z) * sx + x] = (short) id;
                }
            }
        }
        Region r = new Region("main", 0, 0, 0, sx, sy, sz, palette.toArray(new PaletteEntry[0]), blocks, new ArrayList<>());
        return new Blueprint(Blueprint.Metadata.of("t"), List.of(r));
    }

    private static Verifier verifier(Blueprint bp, Orientation o, int ox, int oy, int oz) {
        List<OrientedRegion> regions = new ArrayList<>();
        for (Region r : bp.regions) regions.add(OrientedRegion.of(bp, r, o));
        return new Verifier(regions, ox, oy, oz, Matcher.LENIENT);
    }

    private static void run(Verifier v, WorldView w) {
        for (int i = 0; i < 100000 && v.process(w, 50_000_000L, 0, 0, 0); i++) {
            // keep going until nothing is left
        }
    }

    /** Builds the whole placement into the fake world exactly as the blueprint says. */
    private static void buildAll(Verifier v, FakeWorld w) {
        for (Verifier.Part p : v.parts) {
            OrientedRegion r = p.region;
            for (int y = 0; y < r.sy; y++) for (int z = 0; z < r.sz; z++) for (int x = 0; x < r.sx; x++) {
                BlockState s = r.state(x, y, z);
                if (!s.isAir()) w.set(p.wx + x, p.wy + y, p.wz + z, s);
            }
        }
    }

    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), PLANKS = Blocks.OAK_PLANKS.defaultBlockState(), DIRT = Blocks.DIRT.defaultBlockState();

    @Test
    void rightBlockInAnotherStateIsOffAndCountsAsBuilt() {
        BlockState north = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
        BlockState south = north.setValue(StairBlock.FACING, Direction.SOUTH);
        Blueprint bp = blueprint(2, 1, 1, (c, k) -> north);
        Verifier v = verifier(bp, Orientation.NONE, 100, 64, -50);
        FakeWorld w = new FakeWorld();
        w.set(100, 64, -50, north);
        w.set(101, 64, -50, south);
        run(v, w);
        Counts c = v.counts();
        assertEquals(1, c.correct());
        assertEquals(1, c.off());
        assertEquals(0, c.wrong());
        assertEquals(0, c.todo());
        assertEquals(Verifier.OFF, v.statusAt(101, 64, -50));
        assertEquals(1.0, c.progress(), 1e-9);
    }

    @Test
    void aSingleSlabWhereADoubleIsWantedIsStillToDo() {
        BlockState dbl = Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE);
        BlockState bottom = dbl.setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        BlockState top = dbl.setValue(SlabBlock.TYPE, SlabType.TOP);
        Blueprint bp = blueprint(3, 1, 1, (c, k) -> dbl);
        Verifier v = verifier(bp, Orientation.NONE, 100, 64, -50);
        FakeWorld w = new FakeWorld();
        w.set(100, 64, -50, dbl);
        w.set(101, 64, -50, bottom);
        w.set(102, 64, -50, top);
        run(v, w);
        Counts c = v.counts();
        assertEquals(1, c.correct());
        assertEquals(0, c.off());
        assertEquals(2, c.wrong());
        assertEquals(2, c.todo());
        assertEquals(Verifier.WRONG, v.statusAt(101, 64, -50));
    }

    @Test
    void aSlabOfTheWrongHalfIsOffNotToDo() {
        BlockState bottom = Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        BlockState top = bottom.setValue(SlabBlock.TYPE, SlabType.TOP);
        Blueprint bp = blueprint(1, 1, 1, (c, k) -> bottom);
        Verifier v = verifier(bp, Orientation.NONE, 100, 64, -50);
        FakeWorld w = new FakeWorld();
        w.set(100, 64, -50, top);
        run(v, w);
        assertEquals(1, v.counts().off());
        assertEquals(0, v.counts().todo());
    }

    @Test
    void countsMissingWrongAndCorrect() {
        // a 4 x 3 x 4 box: stone floor (16), planks column at (1,1,1) and (1,2,1)
        Blueprint bp = blueprint(4, 3, 4, (c, k) -> c[1] == 0 ? STONE : (c[0] == 1 && c[2] == 1 ? PLANKS : null));
        Verifier v = verifier(bp, Orientation.NONE, 100, 64, -50);
        FakeWorld w = new FakeWorld();
        for (int x = 0; x < 4; x++) for (int z = 0; z < 4; z++) w.set(100 + x, 64, -50 + z, STONE);
        w.set(101, 65, -49, PLANKS);          // right
        w.set(101, 66, -49, DIRT);            // wrong: something else stands where planks belong
        // remove one floor block and put water in another: both are "missing" (water can be built over)
        w.set(100, 64, -50, Blocks.AIR.defaultBlockState());
        w.set(102, 64, -50, Blocks.WATER.defaultBlockState());
        run(v, w);
        Counts c = v.counts();
        assertEquals(16 - 2 + 1, c.correct());
        assertEquals(2, c.missing());
        assertEquals(1, c.wrong());
        assertEquals(0, c.unknown());
        assertEquals(3, c.todo());
        assertEquals(14 / 18.0 + 1 / 18.0, c.progress(), 1e-9);
        assertFalse(c.done());
        assertEquals(Verifier.MISSING, v.statusAt(100, 64, -50));
        assertEquals(Verifier.MISSING, v.statusAt(102, 64, -50));
        assertEquals(Verifier.CORRECT, v.statusAt(101, 65, -49));
        assertEquals(Verifier.WRONG, v.statusAt(101, 66, -49));
        assertEquals(Verifier.NONE, v.statusAt(103, 66, -47), "air in the blueprint is not part of the build");
        assertEquals(Verifier.NONE, v.statusAt(0, 0, 0), "outside the placement");
        // layers add up
        assertEquals(14, v.layerCount(0, Verifier.CORRECT));
        assertEquals(2, v.layerCount(0, Verifier.MISSING));
        assertEquals(1, v.layerCount(1, Verifier.CORRECT));
        assertEquals(1, v.layerCount(2, Verifier.WRONG));
    }

    @Test
    void aChangeIsPickedUpAtOnceAndOnlyBumpsItsSection() {
        // two sections wide: x 0..31
        Blueprint bp = blueprint(32, 2, 4, (c, k) -> c[1] == 0 ? STONE : null);
        Verifier v = verifier(bp, Orientation.NONE, 0, 0, 0);
        FakeWorld w = new FakeWorld();
        buildAll(v, w);
        run(v, w);
        assertTrue(v.counts().done());
        int left = v.version(0, 0), right = v.version(0, 1);
        // break a block in the right-hand section
        w.set(20, 0, 2, Blocks.AIR.defaultBlockState());
        v.markDirty(BlockPos.asLong(20, 0, 2));
        run(v, w);
        assertEquals(1, v.counts().missing());
        assertEquals(left, v.version(0, 0), "the left section did not change");
        assertEquals(right + 1, v.version(0, 1));
        // mending it brings it back
        w.set(20, 0, 2, STONE);
        v.markDirty(BlockPos.asLong(20, 0, 2));
        run(v, w);
        assertTrue(v.counts().done());
        // a change outside the placement costs nothing
        v.markDirty(BlockPos.asLong(500, 0, 2));
        assertTrue(v.settled());
    }

    @Test
    void theScanIsDoneInSlicesAndNearestFirst() {
        Blueprint bp = blueprint(64, 1, 16, (c, k) -> STONE);
        Verifier v = verifier(bp, Orientation.NONE, 0, 0, 0);
        FakeWorld w = new FakeWorld();
        buildAll(v, w);
        // a budget of nothing still makes progress: at least one section per call, the player's own first
        assertTrue(v.process(w, 0, 60, 0, 8));
        assertTrue(v.ready(0, 3), "the section the player stands over is checked first");
        assertFalse(v.ready(0, 0));
        int calls = 1;
        while (v.process(w, 0, 60, 0, 8)) calls++;
        // the call that does the last section reports nothing left, so three more calls returned true
        assertEquals(3, calls, "one section per call, four sections");
        assertTrue(v.counts().done());
    }

    @Test
    void unloadedChunksAreNotHeldAgainstTheBuilder() {
        Blueprint bp = blueprint(32, 1, 16, (c, k) -> STONE);
        Verifier v = verifier(bp, Orientation.NONE, 0, 0, 0);
        FakeWorld w = new FakeWorld();
        buildAll(v, w);
        w.unloaded.add((1L << 32) | 0);    // chunk column x = 1, z = 0
        run(v, w);
        assertEquals(256, v.counts().correct());
        assertEquals(256, v.counts().unloaded());
        assertFalse(v.counts().done(), "unloaded blocks mean it cannot be called done");
        assertEquals(1.0, v.counts().progress(), 1e-9, "but nothing judged is wrong");
        // the chunk arrives: the poll notices and the section is looked at again
        w.unloaded.clear();
        for (int i = 0; i < 40; i++) v.process(w, 50_000_000L, 0, 0, 0);
        assertEquals(512, v.counts().correct());
        assertEquals(0, v.counts().unloaded());
        assertTrue(v.counts().done());
    }

    @Test
    void unknownBlocksCanNeverBeCorrect() {
        List<PaletteEntry> palette = List.of(PaletteEntry.AIR, PaletteEntry.read(unknownTag()));
        Region r = new Region("main", 0, 0, 0, 2, 1, 1, palette.toArray(new PaletteEntry[0]), new short[]{1, 1}, new ArrayList<>());
        Blueprint bp = new Blueprint(Blueprint.Metadata.of("t"), List.of(r));
        Verifier v = verifier(bp, Orientation.NONE, 0, 0, 0);
        FakeWorld w = new FakeWorld();
        w.set(0, 0, 0, Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState());   // looks like the stand-in, is not it
        run(v, w);
        assertEquals(2, v.counts().unknown());
        assertEquals(0, v.counts().correct());
        assertEquals(0, v.counts().todo());
    }

    private static net.minecraft.nbt.CompoundTag unknownTag() {
        net.minecraft.nbt.CompoundTag t = new net.minecraft.nbt.CompoundTag();
        t.putString("Name", "othermod:gadget");
        return t;
    }

    @Test
    void aTurnedPlacementIsJudgedInItsOwnCoordinates() {
        // an asymmetric build: stairs, a door, a slab, and a block in each corner of a 3 x 2 x 5 box
        Blueprint bp = blueprint(3, 2, 5, (c, k) -> {
            if (c[0] == 0 && c[2] == 0) return STONE;
            if (c[0] == 2 && c[2] == 4) return PLANKS;
            if (c[0] == 1 && c[1] == 0 && c[2] == 2) return Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
            if (c[0] == 2 && c[1] == 1 && c[2] == 1) return Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
            return null;
        });
        for (Rotation rot : Rotation.values()) {
            for (Mirror mir : Mirror.values()) {
                Verifier v = verifier(bp, new Orientation(rot, mir), 10, 70, 20);
                FakeWorld w = new FakeWorld();
                buildAll(v, w);
                run(v, w);
                assertTrue(v.counts().done(), rot + " " + mir + ": " + v.counts());
                assertEquals(6, v.counts().correct(), rot + " " + mir);
                // and one block taken out shows as missing, in the turned coordinates
                Verifier.Part p = v.parts.get(0);
                int hit = -1;
                for (int i = 0; i < p.status.length && hit < 0; i++) if (p.status[i] == Verifier.CORRECT) hit = i;
                int lx = hit % p.region.sx, lz = (hit / p.region.sx) % p.region.sz, ly = hit / (p.region.sx * p.region.sz);
                w.set(p.wx + lx, p.wy + ly, p.wz + lz, Blocks.AIR.defaultBlockState());
                v.markDirty(BlockPos.asLong(p.wx + lx, p.wy + ly, p.wz + lz));
                run(v, w);
                assertEquals(1, v.counts().missing(), rot + " " + mir);
                assertEquals(5, v.counts().correct(), rot + " " + mir);
            }
        }
    }

    @Test
    void nextTargetBuildsBottomUpNearestFirst() {
        Blueprint bp = blueprint(6, 3, 6, (c, k) -> STONE);
        Verifier v = verifier(bp, Orientation.NONE, 0, 0, 0);
        FakeWorld w = new FakeWorld();
        buildAll(v, w);
        // layer 0 has a hole at (5,0,5), layer 1 a hole at (0,1,0)
        w.blocks.remove(BlockPos.asLong(5, 0, 5));
        w.blocks.remove(BlockPos.asLong(0, 1, 0));
        run(v, w);
        assertEquals(BlockPos.asLong(5, 0, 5), v.nextTarget(0, 5, 0, -1, -1), "the lowest unfinished layer first, wherever the player is");
        assertEquals(BlockPos.asLong(0, 1, 0), v.nextTarget(0, 5, 0, 1, -1), "limited to layers 1 and up");
        assertEquals(Verifier.NO_TARGET, v.nextTarget(0, 5, 0, 2, 2), "layer 2 is complete");
        // two holes in the bottom layer: the nearer to the player
        w.blocks.remove(BlockPos.asLong(0, 0, 3));
        v.markDirty(BlockPos.asLong(0, 0, 3));
        run(v, w);
        assertEquals(BlockPos.asLong(0, 0, 3), v.nextTarget(0, 1, 3, -1, -1));
        assertEquals(BlockPos.asLong(5, 0, 5), v.nextTarget(6, 1, 6, -1, -1));
    }

    @Test
    void aBlockWhereTheBlueprintHasAirIsExtraUntilItIsBroken() {
        // a stone floor with two layers of air over it
        Blueprint bp = blueprint(4, 3, 4, (c, k) -> c[1] == 0 ? STONE : null);
        Verifier v = verifier(bp, Orientation.NONE, 0, 0, 0);
        FakeWorld w = new FakeWorld();
        buildAll(v, w);
        w.set(1, 1, 1, DIRT);
        w.set(2, 2, 2, Blocks.TORCH.defaultBlockState());
        w.set(4, 1, 1, DIRT); // beside the box: not looked at
        run(v, w);
        assertEquals(2, v.counts().extra());
        assertEquals(Verifier.EXTRA, v.statusAt(1, 1, 1));
        assertEquals(0, v.counts().todo(), "extra blocks are neither missing nor wrong");
        assertEquals(16, v.counts().judged());
        assertEquals(1.0, v.progress(), 1e-9);
        int version = v.version(0, 0);
        w.set(1, 1, 1, Blocks.AIR.defaultBlockState());
        v.markDirty(BlockPos.asLong(1, 1, 1));
        run(v, w);
        assertEquals(1, v.counts().extra());
        assertEquals(version, v.version(0, 0), "the ghost has nothing to bake again");
        w.set(2, 2, 2, Blocks.AIR.defaultBlockState());
        v.markDirty(BlockPos.asLong(2, 2, 2));
        run(v, w);
        assertEquals(0, v.counts().extra());
        assertEquals(Verifier.NONE, v.statusAt(2, 2, 2));
    }

    @Test
    void whatCanBeBuiltOverIsNotExtra() {
        Blueprint bp = blueprint(5, 1, 1, (c, k) -> null);
        Verifier v = verifier(bp, Orientation.NONE, 0, 0, 0);
        FakeWorld w = new FakeWorld();
        w.set(0, 0, 0, Blocks.WATER.defaultBlockState());
        w.set(1, 0, 0, Blocks.LAVA.defaultBlockState());
        w.set(2, 0, 0, Blocks.SHORT_GRASS.defaultBlockState());
        w.set(3, 0, 0, Blocks.SNOW.defaultBlockState());
        run(v, w);
        assertEquals(0, v.counts().extra());
    }

    @Test
    void withTheMarksOffNothingIsExtra() {
        Blueprint bp = blueprint(2, 1, 1, (c, k) -> c[0] == 0 ? STONE : null);
        Verifier v = verifier(bp, Orientation.NONE, 0, 0, 0);
        FakeWorld w = new FakeWorld();
        w.set(1, 0, 0, DIRT);
        Verifier.markExtras = false;
        try {
            run(v, w);
            assertEquals(0, v.counts().extra());
            assertEquals(1, v.counts().missing());
        } finally {
            Verifier.markExtras = true;
        }
        assertEquals(1, v.counts().extra(), "switched on again it is there without looking again");
    }

    @Test
    void whatAnotherPlacementWantsIsNotExtra() {
        Blueprint air = blueprint(3, 1, 1, (c, k) -> null);
        Verifier v = verifier(air, Orientation.NONE, 0, 0, 0);
        FakeWorld w = new FakeWorld();
        w.set(1, 0, 0, STONE);
        w.set(2, 0, 0, DIRT);
        run(v, w);
        assertEquals(2, v.counts().extra());
        Blueprint other = blueprint(2, 1, 1, (c, k) -> c[0] == 0 ? STONE : null);
        v.setClaims(List.of(new Verifier.Claim(OrientedRegion.of(other, other.regions.get(0), Orientation.NONE), 1, 0, 0)));
        run(v, w);
        assertEquals(1, v.counts().extra(), "the stone is wanted there; its air cell claims nothing");
        v.setClaims(List.of());
        run(v, w);
        assertEquals(2, v.counts().extra());
    }

    @Test
    void lenientMatchingIgnoresWhatPlayersAndTheGameChange() {
        Matcher m = Matcher.LENIENT;
        BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState();
        assertTrue(m.matches(stairs.setValue(StairBlock.SHAPE, StairsShape.INNER_LEFT), stairs), "the corner shape follows the neighbours");
        assertFalse(m.matches(stairs.setValue(StairBlock.FACING, Direction.SOUTH), stairs), "facing is the build");
        BlockState door = Blocks.OAK_DOOR.defaultBlockState();
        assertTrue(m.matches(door.setValue(DoorBlock.OPEN, true), door), "doors get opened");
        BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState();
        assertTrue(m.matches(leaves.setValue(LeavesBlock.DISTANCE, 5), leaves));
        BlockState slab = Blocks.OAK_SLAB.defaultBlockState();
        assertFalse(m.matches(slab.setValue(SlabBlock.TYPE, SlabType.TOP), slab.setValue(SlabBlock.TYPE, SlabType.BOTTOM)), "top or bottom is the build");
        assertTrue(m.matches(Blocks.OAK_FENCE.defaultBlockState().setValue(net.minecraft.world.level.block.FenceBlock.NORTH, true), Blocks.OAK_FENCE.defaultBlockState()), "fences connect by themselves");
        assertTrue(m.matches(Blocks.AIR.defaultBlockState(), Blocks.CAVE_AIR.defaultBlockState()));
        assertFalse(m.matches(STONE, Blocks.COBBLESTONE.defaultBlockState()));
        assertTrue(m.matches(Blocks.WATER.defaultBlockState(), Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 3)));
        // strict wants every property
        assertFalse(Matcher.STRICT.matches(door.setValue(DoorBlock.OPEN, true), door));
    }

    // ---- the headline numbers: honest while checking, not fooled by what already stood, done only when it has stayed done

    @Test
    void aNewVerifierSaysNothingUntilItHasLookedAtTheWorld() {
        Blueprint bp = blueprint(4, 3, 4, (c, k) -> c[1] == 0 ? STONE : null);
        Verifier v = verifier(bp, Orientation.NONE, 0, 64, 0);
        // before any work every count is zero, which must not read as "done" (it used to: a build that was moved or turned
        // got a new verifier, and the new one said "complete" with its sound until it had looked)
        assertEquals(Verifier.Phase.CHECKING, v.phase());
        assertFalse(v.done());
        assertEquals(0.0, v.progress(), 1e-9);
        assertEquals(0.0, v.scanFraction(), 1e-9);
        assertTrue(v.summary().startsWith("checking"));
        FakeWorld w = new FakeWorld();
        v.process(w, 50_000_000L, 0, 0, 0);
        v.process(w, 50_000_000L, 0, 0, 0);
        assertTrue(v.scanned());
        assertEquals(Verifier.Phase.BUILDING, v.phase());
    }

    @Test
    void whatAlreadyStoodRightBeforeAnythingWasPlacedIsNotProgress() {
        // the world already has stone where a third of the floor goes (the placement overlaps natural blocks)
        Blueprint bp = blueprint(6, 1, 6, (c, k) -> STONE);
        Verifier v = verifier(bp, Orientation.NONE, 0, 64, 0);
        FakeWorld w = new FakeWorld();
        for (int x = 0; x < 6; x++) for (int z = 0; z < 2; z++) w.set(x, 64, z, STONE);
        run(v, w);
        assertEquals(12, v.counts().correct());
        assertEquals(24, v.counts().todo());
        assertEquals(0.0, v.progress(), 1e-9, "nothing has been placed: 0%, not 33%");
        for (int x = 0; x < 6; x++) w.set(x, 64, 2, STONE);
        for (int x = 0; x < 6; x++) v.markDirty(BlockPos.asLong(x, 64, 2));
        run(v, w);
        assertEquals(6 / 24.0, v.progress(), 1e-9, "six of the 24 that were to place");
        assertFalse(v.done());
    }

    @Test
    void doneNeedsTheScanTheHoldAndNothingWaiting() {
        Verifier.doneHoldNs = 0;
        try {
            Blueprint bp = blueprint(4, 1, 4, (c, k) -> STONE);
            Verifier v = verifier(bp, Orientation.NONE, 0, 64, 0);
            FakeWorld w = new FakeWorld();
            run(v, w);
            assertFalse(v.done());
            buildAll(v, w);
            for (int x = 0; x < 4; x++) for (int z = 0; z < 4; z++) v.markDirty(BlockPos.asLong(x, 64, z));
            run(v, w);
            assertTrue(v.done());
            assertEquals(Verifier.Phase.DONE, v.phase());
            assertEquals(1.0, v.progress(), 1e-9);
            // breaking one block takes it back out of done at once
            w.set(1, 64, 1, Blocks.AIR.defaultBlockState());
            v.markDirty(BlockPos.asLong(1, 64, 1));
            run(v, w);
            assertFalse(v.done());
            assertEquals(Verifier.Phase.BUILDING, v.phase());
            assertTrue(v.progress() < 1.0 && v.progress() >= 0.0);
            // a new verifier for the same finished build (the placement was moved over it) is not done until it has looked
            Verifier again = verifier(bp, Orientation.NONE, 0, 64, 0);
            assertFalse(again.done());
            assertEquals(Verifier.Phase.CHECKING, again.phase());
        } finally {
            Verifier.doneHoldNs = 500_000_000L;
        }
    }

    @Test
    void aFinishedBuildMustStayFinishedForAMomentToBeCalledDone() {
        Blueprint bp = blueprint(2, 1, 2, (c, k) -> STONE);
        Verifier v = verifier(bp, Orientation.NONE, 0, 64, 0);
        FakeWorld w = new FakeWorld();
        buildAll(v, w);
        run(v, w);
        assertEquals(4, v.counts().correct());
        assertFalse(v.done(), "the instant it is right it is not yet 'done'");
        assertEquals(Verifier.Phase.BUILDING, v.phase(), "it is held back as building for that moment");
    }

    @Test
    void unloadedChunksKeepItFromBeingDone() {
        Verifier.doneHoldNs = 0;
        try {
            Blueprint bp = blueprint(4, 1, 4, (c, k) -> STONE);
            Verifier v = verifier(bp, Orientation.NONE, 0, 64, 0);
            FakeWorld w = new FakeWorld();
            buildAll(v, w);
            w.unloaded.add(0L);
            run(v, w);
            assertTrue(v.scanned());
            assertFalse(v.done());
        } finally {
            Verifier.doneHoldNs = 500_000_000L;
        }
    }
}
