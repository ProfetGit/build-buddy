package io.github.profetgit.buildbuddy.interaction;

import io.github.profetgit.buildbuddy.blueprint.BlockData;
import io.github.profetgit.buildbuddy.blueprint.Capture;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** The client's world as a capture reads it: what the client knows, which is the loaded chunks and the data the server sent. */
public final class LevelSource implements Capture.Source, io.github.profetgit.buildbuddy.pick.Picker.Field {
    private final ClientLevel level;
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

    public LevelSource(ClientLevel level) {
        this.level = level;
    }

    @Override
    public BlockState state(int x, int y, int z) {
        return level.getBlockState(pos.set(x, y, z));
    }

    @Override
    public boolean loaded(int x, int z) {
        return level.getChunkSource().hasChunk(x >> 4, z >> 4);
    }

    @Override
    public @Nullable CompoundTag blockEntity(int x, int y, int z) {
        BlockEntity be = level.getBlockEntity(pos.set(x, y, z));
        return be == null ? null : BlockData.save(be, level.registryAccess());
    }
}
