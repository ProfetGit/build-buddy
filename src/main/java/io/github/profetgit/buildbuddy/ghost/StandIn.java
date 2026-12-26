package io.github.profetgit.buildbuddy.ghost;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.AbstractChestBlock;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.WallSkullBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;

/**
 * The shape of a block the game draws without a block model (chests, banners, heads...), as a few boxes textured like
 * ordinary blocks. Boxes are written for a block facing north and turned by {@code yaw} about the middle of the cell.
 */
final class StandIn {
    /** Corners in sixteenths of a block; {@code skin} is the full cube whose faces the box wears. */
    record Box(float x0, float y0, float z0, float x1, float y1, float z1, BlockState skin) {
    }

    record Shape(List<Box> boxes, float yaw) {
    }

    private StandIn() {
    }

    static Shape of(BlockState state, BlockGetter view, BlockPos pos) {
        Block block = state.getBlock();
        List<Box> out = new ArrayList<>();
        float yaw = state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? yaw(state.getValue(BlockStateProperties.HORIZONTAL_FACING)) : 0;
        if (block instanceof AbstractChestBlock<?>) {
            String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
            BlockState wood = (block == Blocks.ENDER_CHEST ? Blocks.OBSIDIAN : name.contains("copper") ? Blocks.RAW_COPPER_BLOCK : Blocks.OAK_PLANKS).defaultBlockState();
            BlockState latch = (block == Blocks.TRAPPED_CHEST ? Blocks.REDSTONE_BLOCK : Blocks.IRON_BLOCK).defaultBlockState();
            ChestType type = state.hasProperty(ChestBlock.TYPE) ? state.getValue(ChestBlock.TYPE) : ChestType.SINGLE;
            float x0 = type == ChestType.RIGHT ? 0 : 1, x1 = type == ChestType.LEFT ? 16 : 15;
            float lx = type == ChestType.LEFT ? 15 : type == ChestType.RIGHT ? 0 : 7;
            box(out, x0, 0, 1, x1, 14, 15, wood);
            box(out, lx, 7, 0, lx + (type == ChestType.SINGLE ? 2 : 1), 11, 1, latch);
        } else if (block instanceof AbstractBannerBlock banner) {
            BlockState cloth = wool(banner.getColor());
            BlockState wood = Blocks.OAK_PLANKS.defaultBlockState();
            if (block instanceof WallBannerBlock) {
                box(out, 1, 12, 14, 15, 14, 16, wood);
                box(out, 2, -13, 13, 14, 13, 14, cloth);
            } else {
                yaw = sixteenth(state.getValue(BannerBlock.ROTATION));
                box(out, 7, 0, 7, 9, 28, 9, wood);
                box(out, 1, 28, 7, 15, 30, 9, wood);
                box(out, 2, 4, 6, 14, 28, 7, cloth);
            }
        } else if (block instanceof AbstractSkullBlock) {
            String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
            BlockState skin = (name.startsWith("wither") ? Blocks.COAL_BLOCK : name.startsWith("skeleton") ? Blocks.BONE_BLOCK
                : name.startsWith("zombie") || name.startsWith("creeper") ? Blocks.MOSS_BLOCK : name.startsWith("dragon") ? Blocks.OBSIDIAN : Blocks.TERRACOTTA).defaultBlockState();
            BlockState eye = wool(DyeColor.BLACK);
            boolean wall = block instanceof WallSkullBlock;
            if (!wall) yaw = -22.5f * state.getValue(SkullBlock.ROTATION);
            float y = wall ? 4 : 0, z = wall ? 8 : 4;
            box(out, 4, y, z, 12, y + 8, z + 8, skin);
            box(out, 5, y + 3, z - 0.2f, 7, y + 5, z + 0.2f, eye);
            box(out, 9, y + 3, z - 0.2f, 11, y + 5, z + 0.2f, eye);
        } else if (block instanceof ShulkerBoxBlock shulker) {
            box(out, 0, 0, 0, 16, 16, 16, shulker.getColor() == null ? Blocks.PURPUR_BLOCK.defaultBlockState() : wool(shulker.getColor()));
        } else if (block instanceof BedBlock bed) {
            box(out, 0, 3, 0, 16, 9, 16, wool(bed.getColor()));
            if (state.getValue(BedBlock.PART) == BedPart.HEAD) box(out, 1, 9, 1, 15, 11, 7, wool(DyeColor.WHITE));
        } else if (block instanceof SignBlock) {
            BlockState wood = Blocks.OAK_PLANKS.defaultBlockState();
            if (block instanceof WallSignBlock) {
                box(out, 0, 4, 14, 16, 12, 16, wood);
            } else if (block instanceof WallHangingSignBlock || block instanceof CeilingHangingSignBlock) {
                if (block instanceof CeilingHangingSignBlock) yaw = sixteenth(state.getValue(CeilingHangingSignBlock.ROTATION));
                box(out, 1, 0, 7, 15, 10, 9, wood);
                box(out, 3, 10, 7, 4, 16, 9, wood);
                box(out, 12, 10, 7, 13, 16, 9, wood);
            } else {
                yaw = sixteenth(state.getValue(StandingSignBlock.ROTATION));
                box(out, 7, 0, 7, 9, 8, 9, wood);
                box(out, 0, 8, 7, 16, 16, 9, wood);
            }
        } else {
            // anything else: its outline, which already faces the right way
            yaw = 0;
            BlockState skin = (block == Blocks.DECORATED_POT ? Blocks.TERRACOTTA : Blocks.SMOOTH_STONE).defaultBlockState();
            for (AABB b : state.getShape(view, pos).toAabbs()) box(out, (float) b.minX * 16, (float) b.minY * 16, (float) b.minZ * 16, (float) b.maxX * 16, (float) b.maxY * 16, (float) b.maxZ * 16, skin);
        }
        return new Shape(out, yaw);
    }

    private static BlockState wool(DyeColor color) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.tryParse(color.getName() + "_wool")).defaultBlockState();
    }

    private static void box(List<Box> out, float x0, float y0, float z0, float x1, float y1, float z1, BlockState skin) {
        out.add(new Box(x0, y0, z0, x1, y1, z1, skin));
    }

    private static float yaw(Direction facing) {
        return switch (facing) {
            case EAST -> -90;
            case SOUTH -> 180;
            case WEST -> 90;
            default -> 0;
        };
    }

    /** A standing sign's or banner's sixteenth: 0 faces south, then clockwise. */
    private static float sixteenth(int rotation) {
        return 180 - 22.5f * rotation;
    }
}
