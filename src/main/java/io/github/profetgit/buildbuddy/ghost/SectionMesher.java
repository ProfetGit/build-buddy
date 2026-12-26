package io.github.profetgit.buildbuddy.ghost;

//? if >=26.1 {
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import io.github.profetgit.buildbuddy.verify.Verifier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Turns one box of a placed region into vertices, with vanilla's own block renderer: its face culling against the
 * neighbours inside the placement, its tints and offsets, its models. Runs on a worker thread. The result is block-format
 * vertices relative to the box's min corner, one mesh per section (see {@link Ghost}), with the quads in layer order so
 * that a range of layers is a range of quads.
 *
 * <p>With a status mask (from the verifier) the blocks that are already right are left out, and the wrong ones are tinted
 * red and drawn a hair larger so they do not fight the real block they overlap.
 */
final class SectionMesher {
    /**
     * The result and the memory behind it; close both once the mesh is uploaded. {@code layerQuads} counts the dry quads up to
     * the end of each layer; {@code wetQuads} (null when nothing stands in water) is the same for the quads that come after them
     * and belong to blocks standing in water, which are drawn before the water is.
     */
    record Baked(MeshData mesh, ByteBufferBuilder bytes, VertexFormat format, int quads, int[] layerQuads, int[] wetQuads) implements AutoCloseable {
        @Override
        public void close() {
            mesh.close();
            bytes.close();
        }

        int size() {
            return mesh.vertexBuffer().remaining();
        }

        int indexCount() {
            return mesh.drawState().indexCount();
        }

        GpuBuffer upload(String label) {
            GpuBuffer made = RenderSystem.getDevice().createBuffer(() -> label, GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
            //? if >=26.3 {
            RenderSystem.getSequentialBuffer(renderType().primitiveTopology()).requestIndexCount(indexCount());
            //?} else {
            /*RenderSystem.getSequentialBuffer(renderType().primitiveTopology()).getBuffer(indexCount());
            *///?}
            return made;
        }
    }

    /** A cap mesh: the quads of one layer that the layer next to it hides in the whole build. */
    record BakedCap(MeshData mesh, ByteBufferBuilder bytes, VertexFormat format, int quads) implements AutoCloseable {
        @Override
        public void close() {
            mesh.close();
            bytes.close();
        }

        int size() {
            return mesh.vertexBuffer().remaining();
        }

        int indexCount() {
            return mesh.drawState().indexCount();
        }

        GpuBuffer upload(String label) {
            GpuBuffer made = RenderSystem.getDevice().createBuffer(() -> label, GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
            //? if >=26.3 {
            RenderSystem.getSequentialBuffer(renderType().primitiveTopology()).requestIndexCount(indexCount());
            //?} else {
            /*RenderSystem.getSequentialBuffer(renderType().primitiveTopology()).getBuffer(indexCount());
            *///?}
            return made;
        }
    }

    private static final int WRONG_TINT = 0xFFFF4A4A, OFF_TINT = 0xFFFF8C00;
    private static final float WRONG_GROW = 1.012f;

    private SectionMesher() {
    }

    /** The vertex layout a mesh drawn now must have (a shader pack changes it). */
    static VertexFormat layout() {
        return renderType().format();
    }

    static RenderType renderType() {
        return RenderTypes.translucentMovingBlock();
    }

    /**
     * @param region the placed region; the box {@code x0..x0+w} etc. is in its own turned coordinates
     * @param wx world position of the region's min corner
     * @param mask the verifier's states of the box (y, then z, then x), or null to draw every block
     * @param wet which blocks of the box stand in water (same order), or null when none does: their quads come last, in layer order too
     * @param format the vertex layout the draw will expect (a shader pack changes it): decided on the render thread when the bake starts
     * @return null when the box has nothing to draw
     */
    static Baked bake(OrientedRegion region, int wx, int wy, int wz, int x0, int y0, int z0, int w, int h, int d, ClientLevel level, byte[] mask, byte[] wet, VertexFormat format) {
        Minecraft mc = Minecraft.getInstance();
        PlacementView view = new PlacementView(region, wx, wy, wz, level);
        ModelBlockRenderer renderer = new ModelBlockRenderer(false, true, mc.getBlockColors());
        RenderType type = renderType();
        ByteBufferBuilder bytes = new ByteBufferBuilder(1 << 16);
        BufferBuilder builder = new BufferBuilder(bytes, type.primitiveTopology(), format);
        PoseStack ps = new PoseStack();
        int[] quads = new int[1];
        int[] tint = new int[1];
        BlockQuadOutput out = (x, y, z, quad, instance) -> {
            instance.setLightCoords(LightCoordsUtil.FULL_BRIGHT);
            ps.pushPose();
            ps.translate(x, y, z);
            if (tint[0] != 0) {
                instance.multiplyColor(tint[0]);
                ps.translate(0.5f, 0.5f, 0.5f);
                ps.scale(WRONG_GROW, WRONG_GROW, WRONG_GROW);
                ps.translate(-0.5f, -0.5f, -0.5f);
            }
            builder.putBakedQuad(ps.last(), quad, instance);
            ps.popPose();
            quads[0]++;
        };
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        var models = mc.getModelManager().getBlockStateModelSet();
        int[] layerQuads = new int[h + 1];
        int[] wetQuads = wet == null ? null : new int[h + 1];
        // the dry blocks first, then the ones standing in water: both in layer order
        for (int pass = 0; pass < (wet == null ? 1 : 2); pass++) {
            if (pass == 1) wetQuads[0] = quads[0];
            for (int y = y0; y < y0 + h; y++) {
                for (int z = z0; z < z0 + d; z++) {
                    for (int x = x0; x < x0 + w; x++) {
                        int cell = ((y - y0) * d + (z - z0)) * w + (x - x0);
                        if (wet != null && (wet[cell] != 0) != (pass == 1)) continue;
                        byte status = mask == null ? Verifier.MISSING : mask[cell];
                        if (status == Verifier.CORRECT) continue;
                        BlockState state = region.state(x, y, z);
                        if (state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE) continue;
                        tint[0] = status == Verifier.WRONG ? WRONG_TINT : status == Verifier.OFF ? OFF_TINT : 0;
                        pos.set(wx + x, wy + y, wz + z);
                        BlockStateModel model = models.get(state);
                        if (hasQuads(model)) renderer.tesselateBlock(out, x - x0, y - y0, z - z0, view, pos, state, model, state.getSeed(pos));
                        else quads[0] += standIn(builder, ps, models, StandIn.of(state, view, pos), x - x0, y - y0, z - z0, tint[0]);
                    }
                }
                (pass == 0 ? layerQuads : wetQuads)[y - y0 + 1] = quads[0];
            }
        }
        MeshData mesh = builder.build();
        if (mesh == null) {
            bytes.close();
            return null;
        }
        return new Baked(mesh, bytes, format, quads[0], layerQuads, wetQuads != null && wetQuads[h] > wetQuads[0] ? wetQuads : null);
    }

    private static boolean hasQuads(BlockStateModel model) {
        var parts = new java.util.ArrayList<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart>();
        model.collectParts(net.minecraft.util.RandomSource.create(0), parts);
        for (var part : parts) {
            if (!part.getQuads(null).isEmpty()) return true;
            for (var side : net.minecraft.core.Direction.values()) if (!part.getQuads(side).isEmpty()) return true;
        }
        return false;
    }

    private static int standIn(BufferBuilder builder, PoseStack ps, net.minecraft.client.renderer.block.BlockStateModelSet models, StandIn.Shape shape, int x, int y, int z, int tint) {
        int made = 0;
        var instance = new com.mojang.blaze3d.vertex.QuadInstance();
        var parts = new java.util.ArrayList<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart>();
        for (StandIn.Box box : shape.boxes()) {
            parts.clear();
            models.get(box.skin()).collectParts(net.minecraft.util.RandomSource.create(0), parts);
            ps.pushPose();
            ps.translate(x + 0.5f, y + 0.5f, z + 0.5f);
            ps.rotateAround(com.mojang.math.Axis.YP.rotationDegrees(shape.yaw()), 0, 0, 0);
            ps.translate(box.x0() / 16 - 0.5f, box.y0() / 16 - 0.5f, box.z0() / 16 - 0.5f);
            ps.scale((box.x1() - box.x0()) / 16, (box.y1() - box.y0()) / 16, (box.z1() - box.z0()) / 16);
            for (var part : parts) {
                for (var side : net.minecraft.core.Direction.values()) {
                    int grey = switch (side) {
                        case UP -> 255;
                        case DOWN -> 128;
                        case NORTH, SOUTH -> 204;
                        default -> 153;
                    };
                    for (BakedQuad quad : part.getQuads(side)) {
                        instance.setLightCoords(LightCoordsUtil.FULL_BRIGHT);
                        int r = grey, g = grey, b = grey;
                        if (tint != 0) {
                            r = r * (tint >> 16 & 255) / 255;
                            g = g * (tint >> 8 & 255) / 255;
                            b = b * (tint & 255) / 255;
                        }
                        instance.setColor(0xFF000000 | r << 16 | g << 8 | b);
                        builder.putBakedQuad(ps.last(), quad, instance);
                        made++;
                    }
                }
            }
            ps.popPose();
        }
        return made;
    }

    /**
     * The faces of one layer of a box that vanilla's culling leaves out because the block above (or below) has a face
     * against them: with the layers above cut away by the Layers tool those faces are open air and must be drawn. Each block
     * of the layer is meshed twice, as the build is and with its neighbour above (or below) read as air; the quads only the
     * second pass makes are the cap.
     *
     * @param ly the layer, counted from the box's bottom
     * @param top true for the faces that point up (the layer above is cut away), false for those that point down
     * @return null when the layer has no such faces
     */
    static BakedCap bakeCap(OrientedRegion region, int wx, int wy, int wz, int x0, int y0, int z0, int w, int h, int d, int ly, boolean top, ClientLevel level, byte[] mask, VertexFormat format) {
        Minecraft mc = Minecraft.getInstance();
        PlacementView view = new PlacementView(region, wx, wy, wz, level);
        ModelBlockRenderer renderer = new ModelBlockRenderer(false, true, mc.getBlockColors());
        RenderType type = renderType();
        ByteBufferBuilder bytes = new ByteBufferBuilder(1 << 12);
        BufferBuilder builder = new BufferBuilder(bytes, type.primitiveTopology(), format);
        PoseStack ps = new PoseStack();
        int[] quads = new int[1];
        int[] tint = new int[1];
        java.util.Set<BakedQuad> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        BlockQuadOutput collect = (x, y, z, quad, instance) -> seen.add(quad);
        BlockQuadOutput out = (x, y, z, quad, instance) -> {
            if (seen.contains(quad)) return;
            instance.setLightCoords(LightCoordsUtil.FULL_BRIGHT);
            ps.pushPose();
            ps.translate(x, y, z);
            if (tint[0] != 0) {
                instance.multiplyColor(tint[0]);
                ps.translate(0.5f, 0.5f, 0.5f);
                ps.scale(WRONG_GROW, WRONG_GROW, WRONG_GROW);
                ps.translate(-0.5f, -0.5f, -0.5f);
            }
            builder.putBakedQuad(ps.last(), quad, instance);
            ps.popPose();
            quads[0]++;
        };
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        var models = mc.getModelManager().getBlockStateModelSet();
        int y = y0 + ly;
        for (int z = z0; z < z0 + d; z++) {
            for (int x = x0; x < x0 + w; x++) {
                byte status = mask == null ? Verifier.MISSING : mask[((y - y0) * d + (z - z0)) * w + (x - x0)];
                if (status == Verifier.CORRECT) continue;
                BlockState state = region.state(x, y, z);
                if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) continue;
                // nothing to uncover when the neighbour is air already
                if (region.state(x, y + (top ? 1 : -1), z).isAir()) continue;
                tint[0] = status == Verifier.WRONG ? WRONG_TINT : status == Verifier.OFF ? OFF_TINT : 0;
                pos.set(wx + x, wy + y, wz + z);
                BlockStateModel model = models.get(state);
                long seed = state.getSeed(pos);
                seen.clear();
                renderer.tesselateBlock(collect, x - x0, y - y0, z - z0, view, pos, state, model, seed);
                view.hide(top ? pos.above() : pos.below());
                renderer.tesselateBlock(out, x - x0, y - y0, z - z0, view, pos, state, model, seed);
                view.unhide();
            }
        }
        MeshData mesh = builder.build();
        if (mesh == null) {
            bytes.close();
            return null;
        }
        return new BakedCap(mesh, bytes, format, quads[0]);
    }
}
//?} else {
/*import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import io.github.profetgit.buildbuddy.verify.Verifier;
import java.nio.ByteBuffer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.system.MemoryUtil;

/^*
 * Turns one box of a placed region into vertices, on a worker thread. The same job as on the newer versions, done by hand: the
 * faces a neighbour of the same build hides are left out, the rest get the game's own shading per side and full light.
 ^/
final class SectionMesher {
    private static final int WRONG_TINT = 0xFFFF4A4A, OFF_TINT = 0xFFFF8C00;
    private static final float WRONG_GROW = 1.012f;
    private static final Direction[] SIDES = Direction.values();

    /^* A finished mesh in memory of its own. ^/
    private interface Vertices extends AutoCloseable {
        ByteBuffer data();

        int quads();

        default int size() {
            return data().remaining();
        }

        default int indexCount() {
            return quads() * 6;
        }

        default VertexFormat format() {
            return GpuBuffer.FORMAT;
        }

        default GpuBuffer upload(String label) {
            return new GpuBuffer(data(), quads());
        }

        @Override
        default void close() {
            MemoryUtil.memFree(data());
        }
    }

    /^* One box's mesh; see the newer versions for the two counts. ^/
    record Baked(ByteBuffer data, int quads, int[] layerQuads, int[] wetQuads) implements Vertices {
    }

    record BakedCap(ByteBuffer data, int quads) implements Vertices {
    }

    private SectionMesher() {
    }

    static VertexFormat layout() {
        return GpuBuffer.FORMAT;
    }

    /^* Writes the faces of single blocks, one after the other, into a buffer that grows. ^/
    private static final class Writer {
        private final PlacementView view;
        private final BlockModelShaper models = Minecraft.getInstance().getModelManager().getBlockModelShaper();
        private final BlockColors colors = Minecraft.getInstance().getBlockColors();
        private final RandomSource random = RandomSource.create();
        private final BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
        private ByteBuffer out;
        int quads;
        /^* When set, faces are only remembered here instead of written; when {@code skip} is set, the remembered ones are left out. ^/
        java.util.Set<BakedQuad> seen;
        boolean skip;

        Writer(PlacementView view, int bytes) {
            this.view = view;
            out = MemoryUtil.memAlloc(bytes);
        }

        void block(BlockState state, BlockPos pos, int x, int y, int z, int tint) {
            BakedModel model = models.getBlockModel(state);
            long seed = state.getSeed(pos);
            if (!hasQuads(model, state, seed)) {
                standIn(StandIn.of(state, view, pos), x, y, z, tint);
                return;
            }
            Vec3 off = state.getOffset(view, pos);
            float ox = (float) (x + off.x), oy = (float) (y + off.y), oz = (float) (z + off.z);
            for (Direction side : SIDES) {
                random.setSeed(seed);
                List<BakedQuad> faces = model.getQuads(state, side, random);
                if (faces.isEmpty()) continue;
                next.setWithOffset(pos, side);
                if (Block.shouldRenderFace(state, view, pos, side, next)) faces(faces, state, pos, ox, oy, oz, tint);
            }
            random.setSeed(seed);
            faces(model.getQuads(state, null, random), state, pos, ox, oy, oz, tint);
        }

        private boolean hasQuads(BakedModel model, BlockState state, long seed) {
            random.setSeed(seed);
            if (!model.getQuads(state, null, random).isEmpty()) return true;
            for (Direction side : SIDES) {
                random.setSeed(seed);
                if (!model.getQuads(state, side, random).isEmpty()) return true;
            }
            return false;
        }

        private void standIn(StandIn.Shape shape, int x, int y, int z, int tint) {
            if (seen != null && !skip) return;
            double turn = Math.toRadians(shape.yaw());
            float cos = (float) Math.cos(turn), sin = (float) Math.sin(turn);
            for (StandIn.Box box : shape.boxes()) {
                BakedModel skin = models.getBlockModel(box.skin());
                for (Direction side : SIDES) {
                    random.setSeed(0);
                    float shade = side == Direction.UP ? 1f : side == Direction.DOWN ? 0.5f : side.getAxis() == Direction.Axis.Z ? 0.8f : 0.6f;
                    float r = shade, g = shade, b = shade;
                    if (tint != 0) {
                        r *= (tint >> 16 & 255) / 255f;
                        g *= (tint >> 8 & 255) / 255f;
                        b *= (tint & 255) / 255f;
                    }
                    for (BakedQuad q : skin.getQuads(box.skin(), side, random)) {
                        int[] v = q.getVertices();
                        int stride = v.length / 4;
                        if (out.remaining() < 4 * GpuBuffer.STRIDE) out = MemoryUtil.memRealloc(out, out.capacity() * 2);
                        for (int i = 0; i < 4; i++) {
                            int at = i * stride;
                            float px = (box.x0() + Float.intBitsToFloat(v[at]) * (box.x1() - box.x0())) / 16 - 0.5f;
                            float py = (box.y0() + Float.intBitsToFloat(v[at + 1]) * (box.y1() - box.y0())) / 16;
                            float pz = (box.z0() + Float.intBitsToFloat(v[at + 2]) * (box.z1() - box.z0())) / 16 - 0.5f;
                            out.putFloat(x + 0.5f + px * cos + pz * sin).putFloat(y + py).putFloat(z + 0.5f - px * sin + pz * cos);
                            out.put((byte) (int) (255 * r)).put((byte) (int) (255 * g)).put((byte) (int) (255 * b)).put((byte) 255);
                            out.putFloat(Float.intBitsToFloat(v[at + 4])).putFloat(Float.intBitsToFloat(v[at + 5]));
                            out.putShort((short) 240).putShort((short) 240);
                        }
                        quads++;
                    }
                }
            }
        }

        private void faces(List<BakedQuad> faces, BlockState state, BlockPos pos, float ox, float oy, float oz, int tint) {
            for (BakedQuad q : faces) {
                if (seen != null) {
                    if (!skip) {
                        seen.add(q);
                        continue;
                    }
                    if (seen.contains(q)) continue;
                }
                float shade = view.getShade(q.getDirection(), q.isShade());
                float r = shade, g = shade, b = shade;
                if (q.isTinted()) {
                    int c = colors.getColor(state, view, pos, q.getTintIndex());
                    r *= (c >> 16 & 255) / 255f;
                    g *= (c >> 8 & 255) / 255f;
                    b *= (c & 255) / 255f;
                }
                if (tint != 0) {
                    r *= (tint >> 16 & 255) / 255f;
                    g *= (tint >> 8 & 255) / 255f;
                    b *= (tint & 255) / 255f;
                }
                int[] v = q.getVertices();
                int stride = v.length / 4;
                if (out.remaining() < 4 * GpuBuffer.STRIDE) out = MemoryUtil.memRealloc(out, out.capacity() * 2);
                for (int i = 0; i < 4; i++) {
                    int at = i * stride;
                    float px = Float.intBitsToFloat(v[at]), py = Float.intBitsToFloat(v[at + 1]), pz = Float.intBitsToFloat(v[at + 2]);
                    if (tint != 0) {
                        px = (px - 0.5f) * WRONG_GROW + 0.5f;
                        py = (py - 0.5f) * WRONG_GROW + 0.5f;
                        pz = (pz - 0.5f) * WRONG_GROW + 0.5f;
                    }
                    int c = v[at + 3];
                    out.putFloat(px + ox).putFloat(py + oy).putFloat(pz + oz);
                    out.put((byte) (int) ((c & 255) * r)).put((byte) (int) ((c >> 8 & 255) * g)).put((byte) (int) ((c >> 16 & 255) * b)).put((byte) 255);
                    out.putFloat(Float.intBitsToFloat(v[at + 4])).putFloat(Float.intBitsToFloat(v[at + 5]));
                    out.putShort((short) 240).putShort((short) 240);
                }
                quads++;
            }
        }

        /^* The finished vertices, or null (and nothing left to free) when no face was written. ^/
        ByteBuffer finish() {
            if (quads == 0) {
                drop();
                return null;
            }
            ByteBuffer done = out.flip();
            out = null;
            return done;
        }

        void drop() {
            if (out != null) MemoryUtil.memFree(out);
            out = null;
        }
    }

    private static int tint(byte status) {
        return status == Verifier.WRONG ? WRONG_TINT : status == Verifier.OFF ? OFF_TINT : 0;
    }

    static Baked bake(OrientedRegion region, int wx, int wy, int wz, int x0, int y0, int z0, int w, int h, int d, ClientLevel level, byte[] mask, byte[] wet, VertexFormat format) {
        Writer writer = new Writer(new PlacementView(region, wx, wy, wz, level), 1 << 16);
        try {
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            int[] layerQuads = new int[h + 1];
            int[] wetQuads = wet == null ? null : new int[h + 1];
            // the dry blocks first, then the ones standing in water: both in layer order
            for (int pass = 0; pass < (wet == null ? 1 : 2); pass++) {
                if (pass == 1) wetQuads[0] = writer.quads;
                for (int y = y0; y < y0 + h; y++) {
                    for (int z = z0; z < z0 + d; z++) {
                        for (int x = x0; x < x0 + w; x++) {
                            int cell = ((y - y0) * d + (z - z0)) * w + (x - x0);
                            if (wet != null && (wet[cell] != 0) != (pass == 1)) continue;
                            byte status = mask == null ? Verifier.MISSING : mask[cell];
                            if (status == Verifier.CORRECT) continue;
                            BlockState state = region.state(x, y, z);
                            if (state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE) continue;
                            writer.block(state, pos.set(wx + x, wy + y, wz + z), x - x0, y - y0, z - z0, tint(status));
                        }
                    }
                    (pass == 0 ? layerQuads : wetQuads)[y - y0 + 1] = writer.quads;
                }
            }
            ByteBuffer data = writer.finish();
            return data == null ? null : new Baked(data, writer.quads, layerQuads, wetQuads != null && wetQuads[h] > wetQuads[0] ? wetQuads : null);
        } catch (Throwable t) {
            writer.drop();
            throw t;
        }
    }

    static BakedCap bakeCap(OrientedRegion region, int wx, int wy, int wz, int x0, int y0, int z0, int w, int h, int d, int ly, boolean top, ClientLevel level, byte[] mask, VertexFormat format) {
        PlacementView view = new PlacementView(region, wx, wy, wz, level);
        Writer writer = new Writer(view, 1 << 12);
        try {
            writer.seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            int y = y0 + ly;
            for (int z = z0; z < z0 + d; z++) {
                for (int x = x0; x < x0 + w; x++) {
                    byte status = mask == null ? Verifier.MISSING : mask[((y - y0) * d + (z - z0)) * w + (x - x0)];
                    if (status == Verifier.CORRECT) continue;
                    BlockState state = region.state(x, y, z);
                    if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) continue;
                    // nothing to uncover when the neighbour is air already
                    if (region.state(x, y + (top ? 1 : -1), z).isAir()) continue;
                    pos.set(wx + x, wy + y, wz + z);
                    writer.seen.clear();
                    writer.skip = false;
                    writer.block(state, pos, x - x0, y - y0, z - z0, tint(status));
                    writer.skip = true;
                    view.hide(top ? pos.above() : pos.below());
                    writer.block(state, pos, x - x0, y - y0, z - z0, tint(status));
                    view.unhide();
                }
            }
            ByteBuffer data = writer.finish();
            return data == null ? null : new BakedCap(data, writer.quads);
        } catch (Throwable t) {
            writer.drop();
            throw t;
        }
    }
}
*///?}
