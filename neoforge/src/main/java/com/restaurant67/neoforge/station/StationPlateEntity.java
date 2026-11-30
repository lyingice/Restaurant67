package com.restaurant67.neoforge.station;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * 站台版盘子实体：食物被取走后，该格由「空木碗」改为摆一个盘子。
 *
 * <p>几何取自用户提供的 plate.bbmodel（盘面 + 盘沿 + 四片 45° 倒角围成圆盘）。
 * 纯装饰实体：无碰撞、无交互、不受重力、不移动、不存档，随九格状态重建。
 */
public class StationPlateEntity extends Entity {

    private static final EntityDataAccessor<Integer> DATA_CELL =
            SynchedEntityData.defineId(StationPlateEntity.class, EntityDataSerializers.INT);

    private UUID stationOwner;

    public StationPlateEntity(EntityType<?> type, Level level) {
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
    protected void readAdditionalSaveData(CompoundTag tag) {
        // 不持久化：由九格状态重建
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        // 不持久化
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    /** 盘子不参与拾取与交互。 */
    @Override
    public boolean isPickable() {
        return false;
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
