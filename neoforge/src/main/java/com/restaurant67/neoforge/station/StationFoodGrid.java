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
        /** 空（蟒被吃掉后）。 */
        EMPTY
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

    /** 渲染用显示堆：食物取本体，木碗显示原版木碗，其余为空。 */
    public ItemStack display(int cell) {
        return switch (kind(cell)) {
            case FOOD -> foods[cell];
            case BOWL -> new ItemStack(Items.BOWL, 1);
            default -> ItemStack.EMPTY;
        };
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

    /** 把全部木碗变成黄金巨蟒，返回变化格数（需求 8）。 */
    public int convertBowlsToPythons() {
        int changed = 0;
        for (int i = 0; i < CELLS; i++) {
            if (kinds[i] == Kind.BOWL) {
                kinds[i] = Kind.PYTHON;
                foods[i] = ItemStack.EMPTY;
                changed++;
            }
        }
        return changed;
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
