package com.restaurant67.neoforge.station;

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
 * 吃掉后获得「草莓庇护」——短时间内免疫站台的饿死判定。
 */
public class StationStrawberryTowerEntity extends Entity {

    private static final EntityDataAccessor<Integer> DATA_CELL =
            SynchedEntityData.defineId(StationStrawberryTowerEntity.class, EntityDataSerializers.INT);

    private UUID stationOwner;

    public StationStrawberryTowerEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** 1.21.1 的 defineSynchedData 接收 Builder。 */
    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_CELL, 0);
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
