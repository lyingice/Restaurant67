package com.restaurant67.neoforge.sorcery;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * 加速消化的累积 / 腹泻 / 空腹状态机（按维度 SavedData 持久化，随存档保存）。
 *
 * <p>规则：
 * <ul>
 *   <li>同一目标在 {@link #STACK_WINDOW_TICKS} 窗口内被连续「加速消化」达到
 *       {@link #DIARRHEA_THRESHOLD} 次 → 触发<b>腹泻</b>：按最大生命比例扣血（有上下限，且留一口气不致死）。</li>
 *   <li>腹泻后进入<b>空腹</b>（{@link #FASTING_TICKS}）：期间免疫后续加速消化的伤害与累积；
 *       到点自动恢复正常。</li>
 *   <li>腹泻发生在奇异法术领域内时，目标（生物）会<b>暂时失去 AI</b>（等价 NoAi/SetBlockControlAi），
 *       空腹结束后恢复为腹泻前的 AI 状态。</li>
 * </ul>
 *
 * <p>只记录「最近有过加速消化/腹泻」的实体，空闲条目会在窗口过期后自动清理，
 * 实体长期不在加载范围（区块卸载/已死亡）时最多保留 {@link #UNLOADED_KEEP_TICKS}。
 */
public final class SorceryDigestData extends SavedData {

    private static final String DATA_NAME = "restaurant67_sorcery_digest";
    private static final String TAG_ENTRIES = "Entries";

    /** 触发腹泻所需的累计次数。 */
    public static final int DIARRHEA_THRESHOLD = 3;
    /** 累计窗口（tick）：10 秒内没有再次被加速消化则累计清零。 */
    public static final int STACK_WINDOW_TICKS = 200;
    /** 空腹（免疫窗口）时长（tick）：400 = 20 秒。 */
    public static final int FASTING_TICKS = 400;
    /** 腹泻伤害：最大生命比例。 */
    public static final float DIARRHEA_RATIO = 0.15F;
    /** 腹泻伤害下限（防小怪只掉 0）。 */
    public static final float DIARRHEA_MIN_DAMAGE = 2.0F;
    /** 腹泻伤害上限（防泰坦类高血量一次掉太多）。 */
    public static final float DIARRHEA_MAX_DAMAGE = 20.0F;
    /** 实体不在加载范围时的最长保留（tick）：12000 = 10 分钟，之后放弃追踪。 */
    private static final long UNLOADED_KEEP_TICKS = 12000L;

    /** 目标 UUID -> 状态。 */
    private final Map<UUID, Entry> entries = new HashMap<>();

    public SorceryDigestData() {
    }

    /** 取（或创建）该维度的加速消化状态数据（1.21.1 使用 SavedData.Factory）。 */
    public static SorceryDigestData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(SorceryDigestData::new, SorceryDigestData::load, null),
                DATA_NAME);
    }

    /** 目标当前是否处于空腹（免疫加速度消化伤害）窗口。 */
    public boolean isFasting(ServerLevel level, LivingEntity target) {
        Entry entry = entries.get(target.getUUID());
        return entry != null && level.getGameTime() < entry.fastingUntil;
    }

    /**
     * 记一次「加速消化」并结算腹泻。
     *
     * <p>调用方负责先做必中反制判定（{@code SureHitNeutralizer}）与基础 buff 施加，
     * 本方法只处理累计/伤害/空腹/失 AI。
     */
    public Result noteDigest(ServerLevel level, LivingEntity target) {
        long now = level.getGameTime();
        Entry entry = entries.computeIfAbsent(target.getUUID(), k -> new Entry());

        // 空腹：本次加速消化不累积、不造成伤害
        if (now < entry.fastingUntil) {
            return new Result(Result.Kind.FASTING, 0, 0.0F, false);
        }
        // 距上次超过窗口 → 累计清零重来
        if (now - entry.lastHitTick > STACK_WINDOW_TICKS) {
            entry.hits = 0;
        }
        entry.lastHitTick = now;
        entry.hits++;
        if (entry.hits < DIARRHEA_THRESHOLD) {
            setDirty();
            return new Result(Result.Kind.ACCUMULATED, entry.hits, 0.0F, false);
        }

        // 达到阈值：腹泻
        entry.hits = 0;
        entry.fastingUntil = now + FASTING_TICKS;
        float damage = dealDiarrheaDamage(level, target);
        boolean aiLost = dropAiInDomain(level, target, entry);
        SorceryEffects.applyFasting(target, FASTING_TICKS);
        // 反馈：打嗝声 + 一团烟（不额外依赖共享音效注册）
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.8F, 0.6F);
        level.sendParticles(ParticleTypes.CLOUD, target.getX(), target.getY() + 0.4D, target.getZ(),
                16, 0.4D, 0.4D, 0.4D, 0.02D);
        setDirty();
        return new Result(Result.Kind.DIARRHEA, 0, damage, aiLost);
    }

    /** 腹泻伤害：按最大生命比例，带上下限，并且给目标留一口气（不直接致死）。 */
    private static float dealDiarrheaDamage(ServerLevel level, LivingEntity target) {
        float scaled = Math.max(DIARRHEA_MIN_DAMAGE, target.getMaxHealth() * DIARRHEA_RATIO);
        scaled = Math.min(scaled, DIARRHEA_MAX_DAMAGE);
        // 留一口气：腹泻不该成为处决，避免和「空腹」状态互相覆盖
        float allowed = Math.max(0.0F, target.getHealth() - 1.0F);
        float actual = Math.min(scaled, allowed);
        if (actual > 0.0F) {
            target.hurt(level.damageSources().magic(), actual);
        }
        return actual;
    }

    /** 腹泻时若目标处在奇异法术领域内，则暂时剥夺 AI（记录原状态以便空腹结束后恢复）。 */
    private static boolean dropAiInDomain(ServerLevel level, LivingEntity target, Entry entry) {
        if (!(target instanceof Mob mob)) {
            return false;
        }
        if (!SorceryDomainManager.isInsideDomain(level, target)) {
            return false;
        }
        // 本来就已经没有 AI（例如被其它领域硬控）：不去接管归属，避免空腹结束时互相覆盖
        if (mob.isNoAi()) {
            return false;
        }
        entry.aiCleared = true;
        entry.prevNoAi = false;
        mob.setNoAi(true);
        mob.setTarget(null);
        mob.getNavigation().stop();
        return true;
    }

    /** 空腹期间持续保持失 AI（防止其它来源意外把 AI 还回去）。 */
    private static void keepNoAi(LivingEntity living) {
        if (living instanceof Mob mob && !mob.isNoAi()) {
            mob.setNoAi(true);
            mob.setTarget(null);
        }
    }

    /** 空腹结束：恢复腹泻前的 AI 状态。 */
    private static void restoreAi(LivingEntity living, Entry entry) {
        if (living instanceof Mob mob) {
            mob.setNoAi(entry.prevNoAi);
        }
    }

    /** 服务端每 tick 驱动：空腹到点恢复 AI / 移除标记效果 / 清理空闲条目。 */
    public void tick(ServerLevel level) {
        if (entries.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        boolean changed = false;
        Iterator<Map.Entry<UUID, Entry>> it = entries.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Entry> raw = it.next();
            Entry entry = raw.getValue();
            Entity entity = level.getEntity(raw.getKey());

            // 仍处于空腹窗口
            if (now < entry.fastingUntil) {
                if (entity instanceof LivingEntity living && entry.aiCleared) {
                    keepNoAi(living);
                } else if (entity == null && now - entry.fastingUntil > UNLOADED_KEEP_TICKS) {
                    // 实体长期不在加载范围（已死亡/区块卸载）：放弃追踪
                    it.remove();
                    changed = true;
                }
                continue;
            }

            // 空腹结束：恢复 AI + 移除标记效果 + 提示玩家
            if (entity instanceof LivingEntity living) {
                boolean wasFasting = entry.fastingUntil != 0L;
                if (entry.aiCleared) {
                    restoreAi(living, entry);
                    entry.aiCleared = false;
                    changed = true;
                }
                if (wasFasting) {
                    SorceryEffects.removeFasting(living);
                    if (living instanceof ServerPlayer player) {
                        player.displayClientMessage(Component.translatable(
                                "message.restaurant67.sorcery.fasting_end"), true);
                    }
                    entry.fastingUntil = 0L;
                }
            } else if (entry.aiCleared) {
                if (now - entry.fastingUntil > UNLOADED_KEEP_TICKS) {
                    it.remove();
                    changed = true;
                    continue;
                }
            } else {
                entry.fastingUntil = 0L;
            }

            // 无待办内容且累计窗口已过 → 清理条目
            if (!entry.aiCleared && now - entry.lastHitTick >= STACK_WINDOW_TICKS) {
                it.remove();
                changed = true;
            }
        }
        if (changed) {
            setDirty();
        }
    }

    /** 服务端每 tick 末尾统一驱动所有维度（由 SorceryEvents 调用）。 */
    public static void tickAll(MinecraftServer server) {
        if (!server.isRunning()) {
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            get(level).tick(level);
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Entry> raw : entries.entrySet()) {
            Entry entry = raw.getValue();
            CompoundTag entryTag = new CompoundTag();
            entryTag.putUUID("Id", raw.getKey());
            entryTag.putInt("Hits", entry.hits);
            entryTag.putLong("LastHit", entry.lastHitTick);
            entryTag.putLong("FastingUntil", entry.fastingUntil);
            entryTag.putBoolean("AiCleared", entry.aiCleared);
            entryTag.putBoolean("PrevNoAi", entry.prevNoAi);
            list.add(entryTag);
        }
        tag.put(TAG_ENTRIES, list);
        return tag;
    }

    public static SorceryDigestData load(CompoundTag tag, HolderLookup.Provider registries) {
        SorceryDigestData data = new SorceryDigestData();
        ListTag list = tag.getList(TAG_ENTRIES, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entryTag = list.getCompound(i);
            Entry entry = new Entry();
            entry.hits = entryTag.getInt("Hits");
            entry.lastHitTick = entryTag.getLong("LastHit");
            entry.fastingUntil = entryTag.getLong("FastingUntil");
            entry.aiCleared = entryTag.getBoolean("AiCleared");
            entry.prevNoAi = entryTag.getBoolean("PrevNoAi");
            data.entries.put(entryTag.getUUID("Id"), entry);
        }
        return data;
    }

    /** 单个目标的状态。 */
    private static final class Entry {
        /** 当前累计次数（未触发腹泻前）。 */
        int hits;
        /** 最近一次被加速消化的游戏刻。 */
        long lastHitTick;
        /** 空腹窗口截止刻（0 = 不在空腹）。 */
        long fastingUntil;
        /** 是否因本机制被剥夺过 AI（需要在空腹结束时恢复）。 */
        boolean aiCleared;
        /** 剥夺 AI 之前目标自身的 NoAi 状态。 */
        boolean prevNoAi;
    }

    /** 一次加速消化的结算结果。 */
    public record Result(Kind kind, int hits, float damage, boolean aiLost) {

        public enum Kind {
            /** 空腹中：免疫本次加速消化的伤害与累积。 */
            FASTING,
            /** 累计但未达阈值。 */
            ACCUMULATED,
            /** 触发腹泻（伤害 + 空腹 + 可能失 AI）。 */
            DIARRHEA
        }
    }
}
