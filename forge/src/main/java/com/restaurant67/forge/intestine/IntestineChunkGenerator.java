package com.restaurant67.forge.intestine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * 肠道世界生成器：整块实心肠道方块，再按确定性正弦蛇形函数 carve 出肠腔隧道。
 *
 * <p>无地面/海洋/天空：has_skylight=false + has_ceiling=true（dimension_type JSON），
 * 隧道照明完全靠肠道方块自身亮度 10。不生成任何结构/雕刻器/地表装饰。
 */
public class IntestineChunkGenerator extends ChunkGenerator {

    /** datapack generator 引用：{"type":"restaurant67:intestine","biome_source":...}。 */
    public static final Codec<IntestineChunkGenerator> CODEC = RecordCodecBuilder.create(
            instance -> instance.group(
                    BiomeSource.CODEC.fieldOf("biome_source").forGetter(g -> g.biomeSource)
            ).apply(instance, IntestineChunkGenerator::new));

    public IntestineChunkGenerator(BiomeSource biomeSource) {
        super(biomeSource);
    }

    @Override
    protected Codec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public void applyCarvers(WorldGenRegion level, long seed, RandomState randomState,
                             BiomeManager biomeManager, StructureManager structureManager,
                             ChunkAccess chunk, GenerationStep.Carving step) {
        // 隧道已在 fillFromNoise 中按函数 carve，无需原版雕刻器
    }

    @Override
    public void buildSurface(WorldGenRegion level, StructureManager structureManager,
                             RandomState randomState, ChunkAccess chunk) {
        // 无地表
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion level) {
        // 肠道内不生成原始生物
    }

    @Override
    public int getGenDepth() {
        return IntestineDimension.HEIGHT;
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Executor executor, Blender blender,
                                                        RandomState randomState,
                                                        StructureManager structureManager,
                                                        ChunkAccess chunk) {
        BlockState flesh = IntestineBlocks.INTESTINE_BLOCK.get().defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        ChunkPos chunkPos = chunk.getPos();
        int baseX = chunkPos.getMinBlockX();
        int baseZ = chunkPos.getMinBlockZ();
        int minY = chunk.getMinBuildHeight();
        int maxY = chunk.getMaxBuildHeight();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int wx = baseX + dx;
                int wz = baseZ + dz;
                for (int y = minY; y < maxY; y++) {
                    // 实心肉质填充；隧道带（TUNNEL_Y±8）内按确定性函数挖空
                    boolean tunnel = IntestineDimension.isTunnel(wx, y, wz);
                    chunk.setBlockState(cursor.set(wx, y, wz), tunnel ? air : flesh, false);
                }
            }
        }
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public int getSeaLevel() {
        return IntestineDimension.TUNNEL_Y;
    }

    @Override
    public int getMinY() {
        return IntestineDimension.MIN_Y;
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type,
                             LevelHeightAccessor level, RandomState randomState) {
        return IntestineDimension.TUNNEL_Y;
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState randomState) {
        return new NoiseColumn(level.getMinBuildHeight(), new BlockState[0]);
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState randomState, BlockPos pos) {
        int rx = Math.floorDiv(pos.getX(), IntestineDimension.REGION_SIZE);
        int rz = Math.floorDiv(pos.getZ(), IntestineDimension.REGION_SIZE);
        info.add("Intestine region: " + rx + ", " + rz);
    }
}
