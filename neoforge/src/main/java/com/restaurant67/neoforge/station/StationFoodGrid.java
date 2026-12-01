package com.restaurant67.neoforge.station;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * 食物平台上的 3×3 食物格（需求 6/7/8/10）。
 *
 * <p>九格状态机：{@link Kind#FOOD} 有食物 → 被取走后变 {@link Kind#BOWL} 空木碗 →
 * 当九格里再没有任何食物时，全部木碗变成 {@link Kind#PYTHON} 黄金巨蟒 →
 * 蟒被吃掉后该格变 {@link Kind#EMPTY}（什么都不剩）。
 *
 * <p>平台每下降到底部重置时，九格全部重新刷新为可获取的食物。
 */
public final class StationFoodGrid {

    /** 每边格数。 */
    public static final int SIZE = 3;
    /** 总格数（3×3）。 */
    public static final int CELLS = SIZE * SIZE;

    /** 单格状态。 */
    public enum Kind {
        /** 有食物，可取。 */
        FOOD,
        /** 空木碗（食物被拿走）。 */
        BOWL,
        /** 黄金巨蟒（全部食物被取走后由木碗变来）。 */
        PYTHON,
        /** 空（蟒/塔被吃掉后）。 */
        EMPTY,
        /**
         * 草莓塔（与黄金巨蟒同批混出，吃了短暂免疫饿死判定）。
         *
         * <p>刻意排在 EMPTY 之后：九格存档按 ordinal 序列化，新增状态只能追加在末尾，
         * 否则旧存档里的 EMPTY 会被误读成新状态。
         */
        STRAWBERRY
    }

    private final Kind[] kinds = new Kind[CELLS];
    private final ItemStack[] foods = new ItemStack[CELLS];

    public StationFoodGrid() {
        clear();
    }

    /** 全部置空。 */
    public void clear() {
        for (int i = 0; i < CELLS; i++) {
            kinds[i] = Kind.EMPTY;
            foods[i] = ItemStack.EMPTY;
        }
    }

    /** 九格全部刷新为食物（需求 6）。 */
    public void refill(RandomSource random, Item[] pool) {
        for (int i = 0; i < CELLS; i++) {
            kinds[i] = Kind.FOOD;
            foods[i] = new ItemStack(pool[random.nextInt(pool.length)], 1);
        }
    }

    public Kind kind(int cell) {
        return isValid(cell) ? kinds[cell] : Kind.EMPTY;
    }

    public void setKind(int cell, Kind kind) {
        if (isValid(cell) && kind != null) {
            kinds[cell] = kind;
            if (kind != Kind.FOOD) {
                foods[cell] = ItemStack.EMPTY;
            }
        }
    }

    /** 该格食物堆（仅 FOOD 状态有）。 */
    public ItemStack food(int cell) {
        return kind(cell) == Kind.FOOD ? foods[cell] : ItemStack.EMPTY;
    }

    /**
     * 渲染用显示堆：只画食物本体，容器（空盘/蟒/草莓塔）改由实体渲染。
     *
     * <p>空盘过去是「悬浮木碗物品」，现在由 {@code StationPlateEntity} 摆实体模型。
     */
    public ItemStack display(int cell) {
        return switch (kind(cell)) {
            case FOOD -> foods[cell];
            default -> ItemStack.EMPTY;
        };
    }

    /** 该格是否为空盘（食物被取走后）。 */
    public boolean isPlate(int cell) {
        return isValid(cell) && kinds[cell] == Kind.BOWL;
    }

    /** 九格渲染用显示堆。 */
    public ItemStack[] displayStacks() {
        ItemStack[] out = new ItemStack[CELLS];
        for (int i = 0; i < CELLS; i++) {
            out[i] = display(i);
        }
        return out;
    }

    public int foodCount() {
        int n = 0;
        for (Kind k : kinds) {
            if (k == Kind.FOOD) {
                n++;
            }
        }
        return n;
    }

    public int pythonCount() {
        int n = 0;
        for (Kind k : kinds) {
            if (k == Kind.PYTHON) {
                n++;
            }
        }
        return n;
    }

    public int firstFood() {
        for (int i = 0; i < CELLS; i++) {
            if (kinds[i] == Kind.FOOD) {
                return i;
            }
        }
        return -1;
    }

    public int firstPython() {
        for (int i = 0; i < CELLS; i++) {
            if (kinds[i] == Kind.PYTHON) {
                return i;
            }
        }
        return -1;
    }

    /** 该格是否为草莓塔。 */
    public boolean isStrawberry(int cell) {
        return isValid(cell) && kinds[cell] == Kind.STRAWBERRY;
    }

    /** 第一个草莓塔格；没有返回 -1。 */
    public int firstStrawberry() {
        for (int i = 0; i < CELLS; i++) {
            if (kinds[i] == Kind.STRAWBERRY) {
                return i;
            }
        }
        return -1;
    }

    /** 蟒 + 塔的总数（「最终形态」格数）。 */
    public int upgradeCount() {
        return pythonCount() + strawberryCount();
    }

    public int strawberryCount() {
        int n = 0;
        for (Kind k : kinds) {
            if (k == Kind.STRAWBERRY) {
                n++;
            }
        }
        return n;
    }

    /** 所有食物都被取走（不再有 FOOD 格）。 */
    public boolean allFoodGone() {
        return foodCount() <= 0;
    }

    /** 取走该格食物：返回食物堆，该格变为空木碗（需求 7）。 */
    public ItemStack takeFood(int cell) {
        if (!isValid(cell) || kinds[cell] != Kind.FOOD) {
            return ItemStack.EMPTY;
        }
        ItemStack taken = foods[cell];
        foods[cell] = ItemStack.EMPTY;
        kinds[cell] = Kind.BOWL;
        return taken;
    }

    /**
     * 把全部木碗变成「最终形态」，返回变化格数（需求 8 + 草莓塔扩展）。
     *
     * <p>对应 MJ宇宙 原梗「第一层黄金巨蟒加草莓塔」：按比例混出黄金巨蟒与草莓塔。
     * 只要有多于一个木碗，第一格必定是草莓塔，保证玩家至少能补给一次。
     *
     * @param strawberryChance 每个格子变成草莓塔的概率（第一格除外，必定草莓塔）
     */
    public int convertBowlsToUpgrades(RandomSource random, float strawberryChance) {
        List<Integer> bowls = new ArrayList<>();
        for (int i = 0; i < CELLS; i++) {
            if (kinds[i] == Kind.BOWL) {
                bowls.add(i);
            }
        }
        for (int idx = 0; idx < bowls.size(); idx++) {
            int cell = bowls.get(idx);
            boolean strawberry = idx == 0 || random.nextFloat() < strawberryChance;
            kinds[cell] = strawberry ? Kind.STRAWBERRY : Kind.PYTHON;
            foods[cell] = ItemStack.EMPTY;
        }
        return bowls.size();
    }

    /** 该格清空（蟒被吃掉，需求 10）。 */
    public void clearCell(int cell) {
        setKind(cell, Kind.EMPTY);
    }

    private static boolean isValid(int cell) {
        return cell >= 0 && cell < CELLS;
    }

    /** 持久化九格状态。 */
    public void save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (int i = 0; i < CELLS; i++) {
            CompoundTag entry = new CompoundTag();
            entry.putByte("K", (byte) kinds[i].ordinal());
            if (kinds[i] == Kind.FOOD && !foods[i].isEmpty()) {
                entry.putString("Id", BuiltInRegistries.ITEM.getKey(foods[i].getItem()).toString());
                entry.putInt("Count", Math.max(1, foods[i].getCount()));
            }
            list.add(entry);
        }
        tag.put("Cells", list);
    }

    /** 读档恢复九格状态。 */
    public void load(CompoundTag tag) {
        clear();
        if (tag == null || !tag.contains("Cells", Tag.TAG_LIST)) {
            return;
        }
        ListTag list = tag.getList("Cells", Tag.TAG_COMPOUND);
        for (int i = 0; i < CELLS && i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            int ordinal = entry.getByte("K");
            Kind[] all = Kind.values();
            Kind kind = ordinal >= 0 && ordinal < all.length ? all[ordinal] : Kind.EMPTY;
            kinds[i] = kind;
            if (kind == Kind.FOOD) {
                Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(entry.getString("Id")));
                foods[i] = item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item, Math.max(1, entry.getInt("Count")));
            }
        }
    }
}