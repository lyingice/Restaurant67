# Restaurant67 MVP2 规格（餐桌/进食/进石/强秒杀/封闭开放/结界）

在 MVP1（领域+通用控制+限制）基础上扩展。Forge 与 NeoForge 业务逻辑一致。共享模型 `shared/java/com/restaurant67/client/Table67Model.java` 已就绪（两版通用）；贴图 `textures/entity/table_67.png`、结界贴图/模型/blockstate、伤害类型 `wang_pei`+bypass标签、lang 键均已备好。

## 0. common 纯Java 扩展
- `DomainState` 增 `public final boolean open`（构造器末尾加参）；其余不变。
- 新增 `EatState`（纯Java）：`int level; long lastEatTick; long nextEatTick; boolean failed; boolean canSit;` + 构造器。

## 1. 新注册（各加载器）
- `EntityType<Table67Entity> TABLE_67`（"table_67"，MobCategory.MISC，sized(1,1)，clientTrackingRange(8)，updateInterval(20)，noSave()，fireImmune()）。
- `MobEffect JINSHI_67`（"jinshi_67"，中性金色0xD4AF37；子类化因构造器protected；无属性修饰）。
- `Block DOMAIN_BARRIER_67`（"domain_barrier_67"，`DomainBarrierBlock extends Block`；Properties：strength(-1,3600000)、noLootTable、noOcclusion、isValidSpawn false、lightLevel 0、sound GLASS；默认满格碰撞=封锁）。
- 伤害源 `wangPei(ServerLevel)`：`new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(ResourceKey.create(Registries.DAMAGE_TYPE, rl("wang_pei"))))`。

## 2. Table67Entity（各加载器包内）
extends Entity；noPhysics=true、setNoGravity(true)； synched FLOAT SCALE（默认1）；`setTableScale/getTableScale`；`shouldBeSaved()=false`、`isPickable()=false`、`isPushable()=false`；read/addAdditionalSaveData 空。
**API差异**：1.20.1 `defineSynchedData()` 无参用 `entityData.define`；1.21.1 `defineSynchedData(SynchedEntityData.Builder)` 用 `builder.define`。

## 3. Table67Renderer（各加载器 client）
extends EntityRenderer<Table67Entity>；构造 `new Table67Model<>(ctx.bakeLayer(Table67Model.LAYER_LOCATION))`；render 中 `poseStack.scale(s,s,s)`（s=getTableScale）后 `model.renderToBuffer`；getTextureLocation=`rl("textures/entity/table_67.png")`。
客户端事件注册层+渲染器：Forge `EntityRenderersEvent.RegisterLayerDefinitions`/`RegisterRenderers`；NeoForge 同名（net.neoforged.neoforge.client.event.EntityRenderersEvent）。用 @Mod.EventBusSubscriber(value=Dist.CLIENT, bus=MOD) / @EventBusSubscriber(modid, value=Dist.CLIENT, bus=MOD)。

## 4. 坐下+餐桌生成（captureEntity 内）
- canSit = `entity instanceof Mob`。
- scale = clamp(max(bbWidth/0.6, bbHeight/1.8), 0.5, 6.0)。
- 若 canSit：生成 Table67Entity 于实体坐标，setTableScale(scale)，记 `entityToTable(UUID→UUID)`；把实体摆到椅上：`entity.setPos(x, y+0.9*scale, z+0.35*scale)`（近似，可调）。
- 溃散/死亡时 discard 对应餐桌。

## 5. 进食判定+进石+强秒杀（enforceCaptured 内，每实体）
- 捕获时建 EatState(level0, lastEat=now, nextEat=now+100, failed=false, canSit)。
- **15s死期**：`now - lastEat >= 300` → forceKill（canSit=false 者永不进食，自然15s死）。
- **5s判定**：`now>=nextEat && !failed && canSit` → nextEat=now+100；失败概率 `0.025*(level+1)`（第1次2.5%、第4次10%）；`random.nextDouble()<prob` → failed=true（停止后续进食，等待15s死期）；否则 level+1、lastEat=now、施加 JINSHI_67 amplifier=level-1（刷新）。
- **forceKill**：`entity.hurt(wangPei(level), Float.MAX_VALUE)`；若仍存活 `entity.kill()`。wang_pei 已加 bypasses_invulnerability/armor/resistance/cooldown 标签→跳过图腾/无敌/抗性=强秒杀。死亡消息 lang `death.attack.restaurant67.wang_pei`="%1$s被汪警卫给配了"。清理捕获+餐桌。

## 6. 封闭/开放领域
- `BusinessLicenseItem.use`：`boolean open = player.isShiftKeyDown()`；deploy(...,open)。
- radius = open ? RADIUS*2 : RADIUS。DomainState.open。
- 开放：无结界；提示 open_domain。封闭：提示 domain_open + 生成结界壳。
- **结界壳**（封闭deploy时）：遍历 [c-r,c+r]³，距离∈[r-0.7,r+0.3] 且可替换(air等) → setBlock(barrier,2)，记 `barrierByOwner(owner→List<BlockPos>)`（随save/load序列化）。
- **完整度消散**：integrity=remaining/duration；每tick target=(int)(total*integrity)；list.size>target 时逐个 setBlock(air,2) 弹出。
- **溃散**：清空该owner全部结界(setBlock air,2)。
- 客户端视觉：结界半透明方块本身+封闭域每20tick沿壳送少量粒子（可选）。

## 7. 序列化补充
save/load 增加：DomainState.open、barrierByOwner、entityToTable（可不持久化table，reload时按captured重建）、eatState（level/lastEat/nextEat/failed/canSit）。reload 首tick 重建餐桌+结界已存在于世界。

## 7.5 修复：坐姿与朝向（骑乘方案，替换§4的摆位）
问题：原摆位把生物放到靠背外侧（椅背朝向桌子=反了），且生物站立未坐。
方案：让生物**骑乘餐桌实体**触发弯腿坐姿渲染，并锚定到椅面、面向桌子。
- 生成餐桌：`table.setPos(creature.x, creature.y - 0.94*scale, creature.z)`；`table.setYRot(creatureYaw + 180)`（使桌在生物原朝向前方、靠背在身后）。
- `creature.startRiding(table, true)`。1.20.1 `Table67Entity.shouldRiderSit()=true`；1.21.1 无此方法（riding=isPassenger 自动）。
- 每tick（enforceCaptured）：`creature.setPos(table.x, table.y + 0.94*scale, table.z)`（椅面，水平不移动）；`creature.setYRot(creatureYaw)`（面向桌）；同步 yBodyRot/yHeadRot。删除旧的 +0.9y/+0.35z 摆位与读档偏移补偿。
- 读档：对 captured 的 canSit 实体重新 startRiding（重建餐桌后）。
- 溃散/死亡：`creature.stopRiding()` + discard 餐桌。
- 0.94 为椅面高度(15/16)，可调。

## 8. 门禁
`./gradlew :forge:build` / `:neoforge:build` 均 BUILD SUCCESSFUL。不改 gradle（shared/java 已接入）。注释简体中文。
