package com.restaurant67.forge.sorcery;

import com.restaurant67.forge.R67Sounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 奇异传送门实体（§E）：存在 5 秒，触碰的生物立即传送到目标坐标/维度。
 * 本体逻辑与传输全在服务端；视觉由 client/SorceryPortalRenderer 画成一面临空立起的
 * 圆形橙色传送门（旋涡贴图 + 金属门框），这里只补橙色余烬粒子（FLAME + END_ROD）
 * 强化「门在流动」的观感。实体不存档，每个实体只会被同一传送门传送一次。
 */
public class SorceryPortalEntity extends Entity {

    /** 存在时长（tick）：100 = 5 秒。 */
    public static final int LIFETIME_TICKS = 100;

    private String targetDimension = "minecraft:overworld";
    private double targetX;
    private double targetY;
    private double targetZ;
    private UUID owner;
    private int age;
    /** 已传送过的实体 UUID，保证每个实体只传一次。 */
    private final Set<UUID> used = new HashSet<>();

    public SorceryPortalEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** 1.20.1 的 defineSynchedData 无参；本实体无需同步字段（粒子由服务端驱动）。 */
    @Override
    protected void defineSynchedData() {
    }

    /** 服务端生成后配置传送目标。 */
    public void configure(UUID owner, String dimension, double x, double y, double z) {
        this.owner = owner;
        this.targetDimension = dimension;
        this.targetX = x;
        this.targetY = y;
        this.targetZ = z;
    }

    /** 开启者 UUID；可能为 null。 */
    public UUID getOwner() {
        return owner;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide || !(this.level() instanceof ServerLevel level)) {
            return;
        }
        age++;
        if (age > LIFETIME_TICKS) {
            close(level);
            return;
        }
        // 橙色余烬粒子：贴着圆形门面上浮，配合渲染器的旋涡贴图（仅观感，不参与判定）
        if (age % 2 == 0) {
            level.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 1.0D, this.getZ(),
                    16, 0.45D, 0.9D, 0.45D, 0.01D);
        }
        if (age % 10 == 0) {
            level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.0D, this.getZ(),
                    2, 0.2D, 0.6D, 0.2D, 0.0D);
        }
        // 触碰判定：进入包围盒的生物立即传送
        for (Entity entity : level.getEntities(this, this.getBoundingBox().inflate(0.15D),
                e -> e instanceof LivingEntity && e.isAlive())) {
            if (used.add(entity.getUUID())) {
                teleport(level, (LivingEntity) entity);
            }
        }
    }

    private void teleport(ServerLevel level, LivingEntity entity) {
        MinecraftServer server = level.getServer();
        ResourceLocation id = ResourceLocation.tryParse(targetDimension);
        if (id == null) {
            return;
        }
        ServerLevel dest = server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        if (dest == null) {
            return;
        }
        if (entity instanceof ServerPlayer player) {
            // 玩家：ServerPlayer 专属跨维度传送（1.20.1 六参签名）
            player.teleportTo(dest, targetX, targetY, targetZ, player.getYRot(), player.getXRot());
        } else {
            // 非玩家实体：1.20.1 用 changeDimension（返回目标维度的新实体），再 setPos 到目标坐标
            Entity moved = entity.changeDimension(dest);
            if (moved != null) {
                moved.setPos(targetX, targetY, targetZ);
            } else {
                entity.setPos(targetX, targetY, targetZ);
            }
        }
        dest.sendParticles(ParticleTypes.FLAME, targetX, targetY + 1.0D, targetZ,
                24, 0.4D, 0.9D, 0.4D, 0.02D);
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                R67Sounds.DOMAIN_CLOSE.get(), SoundSource.PLAYERS, 0.5F, 1.5F);
    }

    private void close(ServerLevel level) {
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                R67Sounds.DOMAIN_CLOSE.get(), SoundSource.PLAYERS, 0.5F, 0.8F);
        this.discard();
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        // 不持久化（noSave）
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        // 不持久化（noSave）
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }
}
