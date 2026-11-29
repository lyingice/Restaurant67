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
 * 站台版黄金巨蟒（需求 8/9/10）：九格食物被吃光后由空木碗变来。
 *
 * <p>视觉沿用 toilet 模块「黄金巨蟒（其实是大便）」的造型概念，但**本类与渲染器都在 station 子包内独立实现**，
 * 不 import 任何其它模块的类。它是纯装饰 + 可吃实体：无攻击、无重力、不移动、不存档。
 * 被吃掉后由 {@link StationManager} 把该格清空。
 */
public class StationGoldenPythonEntity extends Entity {

    /** 同步格位序号（0..8），客户端渲染与调试用。 */
    private static final EntityDataAccessor<Integer> DATA_CELL =
            SynchedEntityData.defineId(StationGoldenPythonEntity.class, EntityDataSerializers.INT);

    /** 所属站台主人；仅服务端使用。 */
    private UUID stationOwner;

    public StationGoldenPythonEntity(EntityType<?> type, Level level) {
        super(type, level);
        // 纯展示实体：不参与物理，也不受重力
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

    /** 固定盘在食物格上：不移动、不受重力影响。 */
    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(Vec3.ZERO);
    }

    /** 右键吃掉：造成一堆严重负面状态并让该格变为空。 */
    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (this.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(this.level() instanceof ServerLevel level) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        return StationManager.get(level).eatGoldenPython(serverPlayer, this)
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

    /** 不吃碰撞：玩家可以站在平台格子上而不被蟒顶起。 */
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
