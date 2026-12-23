package io.github.profetgit.buildbuddy.old;

//? if <1.21.9 {
/*import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.ticks.LevelTickAccess;
import net.minecraft.world.ticks.TickPriority;

/^* A level that is only the blocks of a region. A real class and not a proxy: names inside the game are scrambled in these versions. ^/
public final class RegionLevel implements LevelAccessor {
    private final Function<BlockPos, BlockState> states;

    public RegionLevel(Function<BlockPos, BlockState> states) {
        this.states = states;
    }

    private static UnsupportedOperationException no() {
        return new UnsupportedOperationException("only the blocks of a region");
    }

    @Override public BlockState getBlockState(BlockPos p) { return states.apply(p); }
    @Override public FluidState getFluidState(BlockPos p) { return states.apply(p).getFluidState(); }
    @Override public BlockEntity getBlockEntity(BlockPos p) { return null; }
    @Override public int getHeight() { return 4096; }
    @Override public int getMinBuildHeight() { return -2048; }
    @Override public boolean isClientSide() { return true; }
    @Override public void scheduleTick(BlockPos p, Block b, int i, TickPriority t) { }
    @Override public void scheduleTick(BlockPos p, Block b, int i) { }
    @Override public void scheduleTick(BlockPos p, Fluid f, int i, TickPriority t) { }
    @Override public void scheduleTick(BlockPos p, Fluid f, int i) { }
    @Override public void playSound(Player player, BlockPos p, SoundEvent e, SoundSource s, float f, float g) { }
    @Override public void addParticle(ParticleOptions o, double a, double b, double c, double d, double e, double f) { }
    @Override public void levelEvent(Player player, int i, BlockPos p, int j) { }
    //? if >=1.21 {
    @Override public void gameEvent(Holder<GameEvent> e, Vec3 v, GameEvent.Context c) { }
    //?} else {
    /^@Override public void gameEvent(GameEvent e, Vec3 v, GameEvent.Context c) { }
    ^///?}
    @Override public boolean setBlock(BlockPos p, BlockState s, int i, int j) { return false; }
    @Override public boolean removeBlock(BlockPos p, boolean b) { return false; }
    @Override public boolean destroyBlock(BlockPos p, boolean b, Entity e, int i) { return false; }
    @Override public boolean isStateAtPosition(BlockPos p, Predicate<BlockState> test) { return test.test(getBlockState(p)); }
    @Override public boolean isFluidAtPosition(BlockPos p, Predicate<FluidState> test) { return test.test(getFluidState(p)); }
    @Override public List<Entity> getEntities(Entity e, AABB box, Predicate<? super Entity> test) { return List.of(); }
    @Override public <T extends Entity> List<T> getEntities(EntityTypeTest<Entity, T> type, AABB box, Predicate<? super T> test) { return List.of(); }
    @Override public List<? extends Player> players() { return List.of(); }
    @Override public RandomSource getRandom() { return RandomSource.create(0L); }
    @Override public boolean hasChunk(int i, int j) { return true; }
    @Override public int getSkyDarken() { return 0; }
    @Override public int getSeaLevel() { return 63; }
    @Override public long nextSubTickCount() { return 0; }
    @Override public MinecraftServer getServer() { return null; }
    @Override public float getShade(Direction d, boolean b) { return 1f; }
    @Override public LevelTickAccess<Block> getBlockTicks() { throw no(); }
    @Override public LevelTickAccess<Fluid> getFluidTicks() { throw no(); }
    @Override public LevelData getLevelData() { throw no(); }
    @Override public DifficultyInstance getCurrentDifficultyAt(BlockPos p) { throw no(); }
    @Override public ChunkSource getChunkSource() { throw no(); }
    //? if >=1.21 {
    @Override public ChunkAccess getChunk(int i, int j, net.minecraft.world.level.chunk.status.ChunkStatus s, boolean b) { throw no(); }
    //?} else {
    /^@Override public ChunkAccess getChunk(int i, int j, net.minecraft.world.level.chunk.ChunkStatus s, boolean b) { throw no(); }
    ^///?}
    @Override public int getHeight(Heightmap.Types t, int i, int j) { throw no(); }
    @Override public BiomeManager getBiomeManager() { throw no(); }
    @Override public Holder<Biome> getUncachedNoiseBiome(int i, int j, int k) { throw no(); }
    @Override public DimensionType dimensionType() { throw no(); }
    @Override public RegistryAccess registryAccess() { throw no(); }
    @Override public FeatureFlagSet enabledFeatures() { throw no(); }
    @Override public LevelLightEngine getLightEngine() { throw no(); }
    @Override public WorldBorder getWorldBorder() { throw no(); }
}
*///?}
