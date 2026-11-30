# Restaurant67 MVP 实现规格（executor 遵循）

## 目标
核心道具 **67营业执照**（`restaurant67:business_license_67`）：右键展开「67餐厅」领域。
领域内**任何模组的生物**都被通用控制（必须吃完这些东西、禁止动武），不吃就会被汪警卫配掉。双版本：Forge 1.20.1 + NeoForge 1.21.1。

## 工程结构（已搭好骨架）
```
Restaurant67/
  common/src/main/java/com/restaurant67/common/   # 纯Java共享逻辑，禁止 import net.minecraft/*
    R67Constants.java   # MOD_ID、默认值、标签名
    DomainState.java    # 领域数据快照 + isInside(球形)/isExpired/remainingTicks
  shared/resources/assets/restaurant67/           # 共享资源（已生成贴图/音效/lang/model/sounds.json）
  forge/src/main/java/com/restaurant67/forge/     # Forge 1.20.1 层（本次实现）
  neoforge/src/main/java/com/restaurant67/neoforge/ # NeoForge 1.21.1 层（后续实现）
```
两子工程已通过 `sourceSets.main.java.srcDir '../common/src/main/java'` 与 `resources.srcDir '../shared/resources'` 引入共享代码与资源。**不要改 common 的纯Java约束**；MC 相关全部写在各自加载器包内。

## 已校验的 API 事实（本地源码 D:/0CreaterMods/Github/_research/mc1201_src 与 mc1211_src）
| API | 1.20.1 Forge | 1.21.1 NeoForge |
|---|---|---|
| `Item.use(Level,Player,InteractionHand)` | 返回 `InteractionResultHolder<ItemStack>` | **相同** |
| `MobEffect` 构造器 | `protected`，需子类化 | 同 |
| `MobEffect.addAttributeModifier` | `(Attribute, String uuid, double, Operation)` | `(Holder<Attribute>, ResourceLocation, double, Operation)` |
| `DimensionDataStorage.computeIfAbsent` | `(Function<CompoundTag,T>, Supplier<T>, String)` | `(SavedData.Factory<T>, String)` |
| `ResourceLocation` 构造 | `new ResourceLocation(ns,path)` 公开 | 构造私有，用 `ResourceLocation.fromNamespaceAndPath(ns,path)` |
| 事件总线 | `MinecraftForge.EVENT_BUS` / `@Mod.EventBusSubscriber` | `NeoForge.EVENT_BUS` / `@EventBusSubscriber` |
| tick 事件 | `TickEvent.ServerTickEvent`（Phase.END） | `ServerTickEvent.Post` |
| 注册 | `DeferredRegister.create(ForgeRegistries.X, MODID)` + `RegistryObject` | `DeferredRegister.createItems(MODID)` / `create(Registries.X, MODID)` + `DeferredHolder` |
| 目标改变事件 | `LivingChangeTargetEvent`（setNewTarget） | 同名，包 `net.neoforged.neoforge.event.entity.living` |
| 攻击/伤害事件 | `LivingAttackEvent` / `LivingHurtEvent` | 同名（NeoForge 包） |

> 实现时务必用本地源码核对方法签名（grep mc1201_src / mc1211_src 下对应 .java）。NeoForge 事件类在 gradle 缓存的 neoforge sources jar，或凭上表包名。

## 需要实现的类（Forge 包 com.restaurant67.forge）

### 1. Restaurant67Mod（@Mod("restaurant67")）
- 构造器：把 ITEMS/EFFECTS/SOUNDS/TABS 的 DeferredRegister 注册到 `FMLJavaModLoadingContext.get().getModEventBus()`；注册 COMMON 配置；`MinecraftForge.EVENT_BUS.register(DomainManager.class)`。
- 常量 `MODID = R67Constants.MOD_ID`。

### 2. R67Items / R67Effects / R67Sounds / R67Tabs（注册）
- 物品 `business_license_67`：`new BusinessLicenseItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON))`。
- 效果 `diner_67`：子类 `DinerMobEffect extends MobEffect`，`MobEffectCategory.HARMFUL`，颜色 0xB22222；`addAttributeModifier(Attributes.MOVEMENT_SPEED, "<固定UUID>", -0.9D, Operation.MULTIPLY_TOTAL)`（减速90%）。
- 声音 `domain_open` / `domain_close`：`SoundEvent.createVariableRangeEvent(new ResourceLocation(MODID, name))`。
- 创造标签 `restaurant67`：标题 `Component.translatable("itemGroup.restaurant67")`，图标执照，displayItems 放入执照。

### 3. BusinessLicenseItem extends Item
- `use(...)`：客户端返回 `InteractionResultHolder.sidedSuccess(stack, level.isClientSide)` 触发挥手；**服务端**执行：
  1. 取 `DomainManager.get(serverLevel)`。
  2. 若该玩家已有活跃领域 → `player.displayClientMessage(Component.translatable("message.restaurant67.already_active"), true)`，返回 `fail(stack)`。
  3. 若 `player.getCooldowns().isOnCooldown(this)` → 提示 `message.restaurant67.on_cooldown`（剩余秒数），返回 `fail(stack)`。
  4. 否则 `manager.deploy(player, serverLevel)`，返回 `success(stack)`。
- `appendHoverText`：三行 tooltip（translatable line1/2/3）。
- `isFoil` → true。
- **冷却在领域溃散时施加**（见 DomainManager.collapse），不在 use 时施加——满足"必须领域溃散/到期才能再用 + 冷却"。

### 4. DomainManager extends SavedData（核心）
- 字段 `Map<UUID, DomainState> active`（owner→领域，每 owner 全局至多 1 个，MAX_ACTIVE 仅为单维度安全上限）。
- `static get(ServerLevel)`：`computeIfAbsent(DomainManager::load, DomainManager::new, "restaurant67_domains")`。
- `load(CompoundTag)` / `save(CompoundTag)`：序列化 active 列表（owner UUID、dimension、cx/cy/cz、radius、startTick、endTick）。
- `deploy(ServerPlayer owner, ServerLevel level)`：
  - 用配置 radius/duration 建 DomainState（中心=玩家坐标，gameTime=`level.getGameTime()`）。
  - put + setDirty()；向半径内玩家播放 `domain_open` 声音 + actionbar `message.restaurant67.domain_open`。
  - 立即对范围内实体执行一次控制。
- `static tickAll(MinecraftServer)`（ServerTickEvent.END 调用）：遍历 active；按 dimension 取 ServerLevel；到期→collapse(EXPIRED)；否则对范围内实体执行控制；玩家死亡/退出→collapse(OWNER_GONE)。
- `collapse(DomainState, reason)`：remove + setDirty()；播放 domain_close；若 owner 在线 → `getCooldowns().addCooldown(执照, cooldownTicks)` + 提示对应 message。
- **通用控制 enforceControl(LivingEntity, DomainState)**（兼容性核心，分层保证）：
  - 豁免判定：owner（ownerImmune）、玩家（affectPlayers=false 时）、`EntityType` 在标签 `restaurant67:domain_immune` 中、死亡/旁观者；若 useTagWhitelist=true 则只控 `domain_controllable` 标签内实体。
  - **效果层**：刷新 `diner_67`（60t）+ 原版 `WEAKNESS`(amplifier 4, 60t) + `GLOWING`(60t)。用 `addEffect(new MobEffectInstance(...))`，仅当缺失/剩余<20t 时刷新（省性能）。
  - **直接强制层（不依赖效果免疫，boss也有效）**：若 `instanceof Mob mob`：`mob.setTarget(null)`、`mob.getNavigation().stop()`、`mob.setDeltaMovement(Vec3.ZERO)`、`mob.setAggressive(false)`。非 Mob 的 LivingEntity 靠效果减速。
  - **事件保证层**（静态 @SubscribeEvent）：
    - `LivingChangeTargetEvent`：若实体在活跃领域内 → `setNewTarget(null)`。
    - `LivingAttackEvent`：若攻击者在领域内 → `setCanceled(true)`（餐厅禁止动武）。
    - `LivingHurtEvent`：若攻击者在领域内 → `setAmount(0)`。
  - 范围扫描：`level.getEntitiesOfClass(LivingEntity.class, new AABB(cx-r,cy-r,cz-r,cx+r,cy+r,cz+r))`，逐个 `state.isInside` 精判。
- 标签判定用 `entity.getType().is(TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation(MODID, R67Constants.TAG_IMMUNE)))`。

### 5. R67Config（ForgeConfigSpec COMMON）
- radius(4..64, 默认16)、durationTicks(20..12000, 默认1200)、cooldownTicks(0..12000, 默认1200)、maxActive(1..64, 默认8)、affectPlayers(默认false)、ownerImmune(默认true)、useTagWhitelist(默认false)。
- `ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, SPEC)`。

## 资源键（已在 lang 定义，代码必须用这些键）
itemGroup.restaurant67 / item.restaurant67.business_license_67 / effect.restaurant67.diner_67 /
message.restaurant67.{domain_open,domain_closed,domain_expired,owner_gone,on_cooldown,already_active,domain_full} /
tooltip.restaurant67.license.line{1,2,3} / subtitles.restaurant67.{domain_open,domain_close}

## 构建门禁（必须通过）
```
cd D:/0CreaterMods/Github/Restaurant67
./gradlew :forge:build --offline   # 先试离线（构件已缓存）；失败再去掉 --offline
```
产物：`forge/build/libs/restaurant67-forge-1.20.1-1.0.0.jar`。编译报错就修到通过为止。

## 设计红线
- 通用控制**不得**依赖任何特定模组 API；只用 vanilla LivingEntity/Mob 方法 + 自定义效果 + 通用事件。
- 效果可能被 boss 免疫 → 必须有"直接强制层 + 事件层"兜底，确保任何生物都被控。
- common 包保持纯 Java。

---

## NeoForge 1.21.1 补充（已校验本地 mc1211_src；实现 neoforge 包时遵循，并镜像 forge 层已验证的逻辑）

包名 `com.restaurant67.neoforge`，类名与 forge 层一致（Restaurant67Mod/R67Items/R67Effects/R67Sounds/R67Tabs/BusinessLicenseItem/DomainManager/R67Config）。

| 项 | NeoForge 1.21.1 写法 |
|---|---|
| @Mod 入口 | 构造器注入 `public Restaurant67Mod(IEventBus modEventBus, ModContainer container)`；DeferredRegister.register(modEventBus)；`NeoForge.EVENT_BUS.register(DomainManager.class)`；配置 `container.registerConfig(ModConfig.Type.COMMON, R67Config.SPEC)` |
| 注册 | `DeferredRegister.createItems(MODID)` / `DeferredRegister.create(Registries.MOB_EFFECT, MODID)` / `Registries.SOUND_EVENT` / `Registries.CREATIVE_MODE_TAB`；持有器 `DeferredHolder<Item, BusinessLicenseItem>` 等（DeferredHolder 实现 Holder） |
| ResourceLocation | `ResourceLocation.fromNamespaceAndPath(MODID, path)`（构造器私有） |
| 效果属性 | `addAttributeModifier(Attributes.MOVEMENT_SPEED /*Holder<Attribute>*/, ResourceLocation.fromNamespaceAndPath(MODID,"diner_speed"), -0.9D, Operation.MULTIPLY_TOTAL)` |
| MobEffectInstance | `new MobEffectInstance(Holder<MobEffect>, duration, amplifier)`——直接传 DeferredHolder（如 R67Effects.DINER）；原版效果用 `MobEffects.WEAKNESS`/`MobEffects.GLOWING`（均为 Holder） |
| SavedData | `computeIfAbsent(new SavedData.Factory<>(DomainManager::new, DomainManager::load, null), "restaurant67_domains")`；`load(CompoundTag, HolderLookup.Provider)` |
| 事件 | `@EventBusSubscriber(modid=MODID)` + `@SubscribeEvent`；tick 用 `ServerTickEvent.Post`；`LivingChangeTargetEvent`/`LivingAttackEvent`/`LivingHurtEvent` 在 `net.neoforged.neoforge.event.entity.living`（若 LivingHurtEvent 不存在改用 `LivingDamageEvent.Pre` setAmount(0)，以 neoforge sources jar 为准） |
| 配置 | `net.neoforged.neoforge.common.ModConfigSpec` |
| 标签 | `TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(MODID, ...))` |
| Item.use / 冷却 / AABB / getGameTime | 与 1.20.1 相同 |

构建门禁：`./gradlew :neoforge:build`（产物 neoforge/build/libs/restaurant67-neoforge-1.21.1-1.0.0.jar）。
**注意**：不要与 forge 构建同时跑（Gradle 缓存锁竞争）；等 forge 构建结束再跑 neoforge。
