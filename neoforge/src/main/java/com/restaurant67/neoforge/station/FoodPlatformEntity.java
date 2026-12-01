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
 * 美食升降板（食物平台）：承载 3×3 食物格，沿塔楼中央竖井逐层下降（由 {@link StationManager} 驱动）。
 *
 * <p>需求 2：平台带实体碰撞箱，玩家与生物可以踩上去站立（平台顶面与该层地面齐平）。
 * 玩家右键平台手动取食（需求 5）；非玩家实体由 {@link StationManager} 在平台到达本层时自动取走一份。
 * 不存档，随站台重建。
 */
public class FoodPlatformEntity extends Entity {

    /** 同步到客户端的食物份数（九格中 FOOD 的数量）。 */
    private static final EntityDataAccessor<Integer> DATA_FOOD_COUNT =
            SynchedEntityData.defineId(FoodPlatformEntity.class, EntityDataSerializers.INT);
    /** 同步到客户端的当前楼层。 */
    private static final EntityDataAccessor<Integer> DATA_FLOOR =
            SynchedEntityData.defineId(FoodPlatformEntity.class, EntityDataSerializers.INT);
    /** 同步到客户端的展示食物（渲染用，取第一份食物）。 */
    private static final EntityDataAccessor<ItemStack> DATA_DISPLAY_FOOD =
            SynchedEntityData.defineId(FoodPlatformEntity.class, EntityDataSerializers.ITEM_STACK);
    /** 3×3 九格的渲染用显示堆（食物本体 / 空木碗 / 空）。 */
    private static final EntityDataAccessor<ItemStack>[] DATA_CELLS = createCellAccessors();

    /** 所属站台主人；仅服务端使用。 */
    private UUID stationOwner;

    public FoodPlatformEntity(EntityType<?> type, Level level) {
        super(type, level);
        // 需求 2：平台需要真实碰撞体，所以不再设置 noPhysics；仍不受重力影响
        this.noPhysics = false;
        this.setNoGravity(true);
    }

    /** 一次定义九格的同步数据访问器。 */
    @SuppressWarnings("unchecked")
    private static EntityDataAccessor<ItemStack>[] createCellAccessors() {
        EntityDataAccessor<ItemStack>[] accessors = new EntityDataAccessor[StationFoodGrid.CELLS];
        for (int i = 0; i < accessors.length; i++) {
            accessors[i] = SynchedEntityData.defineId(
                    FoodPlatformEntity.class, EntityDataSerializers.ITEM_STACK);
        }
        return accessors;
    }

    /** 1.21.1 的 defineSynchedData 接收 Builder。 */
    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_FOOD_COUNT, 0);
        builder.define(DATA_FLOOR, 0);
        builder.define(DATA_DISPLAY_FOOD, ItemStack.EMPTY);
        for (EntityDataAccessor<ItemStack> accessor : DATA_CELLS) {
            builder.define(accessor, ItemStack.EMPTY);
        }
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

    /** 同步九格显示堆（食物 / 空木碗 / 空）。 */
    public void setCells(ItemStack[] stacks) {
        if (stacks == null || stacks.length < StationFoodGrid.CELLS) {
            return;
        }
        for (int i = 0; i < StationFoodGrid.CELLS; i++) {
            this.entityData.set(DATA_CELLS[i], stacks[i] == null ? ItemStack.EMPTY : stacks[i]);
        }
    }

    /** 取第 cell 格的显示堆（客户端渲染用）。 */
    public ItemStack getCell(int cell) {
        if (cell < 0 || cell >= StationFoodGrid.CELLS) {
            return ItemStack.EMPTY;
        }
        return this.entityData.get(DATA_CELLS[cell]);
    }

    /**
     * 平台交互。
     *
     * <ul>
     *   <li>普通右键：取走一份食物；</li>
     *   <li>蹲下右键：食物被吃空（全是盘子）时，随机召唤黄金巨蟒 / 草莓塔。</li>
     * </ul>
     */
    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (this.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(this.level() instanceof ServerLevel level) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        StationManager manager = StationManager.get(level);
        boolean ok = player.isShiftKeyDown()
                ? manager.summonUpgrades(serverPlayer, this.stationOwner)
                : manager.takeFood(serverPlayer, this.stationOwner);
        return ok ? InteractionResult.SUCCESS : InteractionResult.PASS;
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

    /** 需求 2：可以被踩上去站立。 */
    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {
        // 平台固定，不被推动
    }
}
