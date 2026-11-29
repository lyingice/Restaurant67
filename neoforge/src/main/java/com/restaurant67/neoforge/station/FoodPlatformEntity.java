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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.UUID;

/**
 * 食物平台实体：承载食物物品，沿塔楼中央竖井逐层下降（由 {@link StationManager} 驱动）。
 * 玩家右键平台取食；无碰撞、无重力、不存档，随站台重建。
 */
public class FoodPlatformEntity extends Entity {

    /** 同步到客户端的食物份数。 */
    private static final EntityDataAccessor<Integer> DATA_FOOD_COUNT =
            SynchedEntityData.defineId(FoodPlatformEntity.class, EntityDataSerializers.INT);
    /** 同步到客户端的当前楼层。 */
    private static final EntityDataAccessor<Integer> DATA_FLOOR =
            SynchedEntityData.defineId(FoodPlatformEntity.class, EntityDataSerializers.INT);
    /** 同步到客户端的展示食物（渲染用）。 */
    private static final EntityDataAccessor<ItemStack> DATA_DISPLAY_FOOD =
            SynchedEntityData.defineId(FoodPlatformEntity.class, EntityDataSerializers.ITEM_STACK);

    /** 所属站台主人；仅服务端使用。 */
    private UUID stationOwner;

    public FoodPlatformEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** 1.21.1 的 defineSynchedData 接收 Builder。 */
    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_FOOD_COUNT, 0);
        builder.define(DATA_FLOOR, 0);
        builder.define(DATA_DISPLAY_FOOD, ItemStack.EMPTY);
    }

    public void setStationOwner(UUID owner) {
        this.stationOwner = owner;
    }

    public UUID getStationOwner() {
        return stationOwner;
    }

    public void setFoodCount(int count) {
        this.entityData.set(DATA_FOOD_COUNT, count);
    }

    public int getFoodCount() {
        return this.entityData.get(DATA_FOOD_COUNT);
    }

    public void setPlatformFloor(int floor) {
        this.entityData.set(DATA_FLOOR, floor);
    }

    public int getPlatformFloor() {
        return this.entityData.get(DATA_FLOOR);
    }

    public void setDisplayFood(ItemStack stack) {
        this.entityData.set(DATA_DISPLAY_FOOD, stack);
    }

    public ItemStack getDisplayFood() {
        return this.entityData.get(DATA_DISPLAY_FOOD);
    }

    /** 玩家右键平台取食；客户端返回 SUCCESS 触发挥手动画。 */
    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (this.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(this.level() instanceof ServerLevel level) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        return StationManager.get(level).takeFood(serverPlayer, this.stationOwner)
                ? InteractionResult.SUCCESS
                : InteractionResult.PASS;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        // 不持久化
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
    public boolean isPushable() {
        return false;
    }
}
