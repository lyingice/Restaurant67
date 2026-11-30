package com.restaurant67.forge.station;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * 站台版草莓塔（需求扩展）：九格食物被吃光后，与黄金巨蟒按比例混出。
 *
 * <p>对应 MJ宇宙 饥饿站台原梗「第一层黄金巨蟒加草莓塔」。
 * 纯装饰 + 可吃实体：无攻击、无重力、不移动、不存档。
 * 吃掉后获得「草莓庇护」——短时间内免疫站台的饿死判定。
 */
public class StationStrawberryTowerEntity extends Entity {

    /** 同步格位序号（0..8），客户端渲染与调试用。 */
    private static final EntityDataAccessor<Integer> DATA_CELL =
            SynchedEntityData.defineId(StationStrawberryTowerEntity.class, EntityDataSerializers.INT);

    /** 所属站台主人；仅服务端使用。 */
    private UUID stationOwner;

    public StationStrawberryTowerEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** 1.20.1 的 defineSynchedData 无参。 */
    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_CELL, 0);
    }

    public void setCellIndex(int cell) {
        this.entityData.set(DATA_CELL, cell);
    }

    public int getCellIndex() {
        return this.entityData.get(DATA_CELL);
    }

    public void setStationOwner(UUID owner) {
        this.stationOwner = owner;
    }

    public UUID getStationOwner() {
        return stationOwner;
    }

    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(Vec3.ZERO);
    }

    /** 右键吃掉：获得草莓庇护（短暂免疫饿死判定），该格变为空。 */
    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (this.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(this.level() instanceof ServerLevel level) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        return StationManager.get(level).eatStrawberryTower(serverPlayer, this)
                ? InteractionResult.SUCCESS
                : InteractionResult.PASS;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        // 不持久化：由站台九格状态重建
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        // 不持久化
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {
        // 固定不动
    }
}
