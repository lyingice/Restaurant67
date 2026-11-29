# intestine 模块（肠道维度，EXPANSION §C）

## 集成方式（lead）
- Forge：Restaurant67Mod 构造器调用 `com.restaurant67.forge.intestine.IntestineMod.register(modBus)`。
- NeoForge：调用 `com.restaurant67.neoforge.intestine.IntestineMod.register(modBus)`。
- lang：合并 docs/lang/intestine.json 进 shared/lang（zh_cn）。
- 无需改 R67Network / DomainProtectionEvents；肠道内破坏**允许**，未注册 SealedRegions。

## 公共 API（IntestineManager，双版本同名）
- `IntestineManager.get(ServerLevel)`：全局唯一 SavedData（挂主世界数据槽，任意维度可取）。
- `enterBody(ServerPlayer intruder, LivingEntity host)`：分配/复用宿主区域，传送入侵者到肠道（宿主坐标 ×4），
  首次分配时 carve 入口腔室+竖井+连接走廊，入侵者获缓降 30s。返回 boolean。
- `exitBody(ServerPlayer)`：传回宿主当前位置（宿主卸载/死亡则回进入时记录位置），清绑定。
- `isInIntestine(ServerPlayer)` / `getHost(ServerPlayer)`（LivingEntity）/ `getHostUuid(ServerPlayer)`。
- `forceExpel(ServerPlayer)`：sorcery「加速消化系统」用；等价 exitBody + 宿主反胃 10s（先查 SureHitNeutralizer）。
- `hostForBlock(ServerLevel, BlockPos)`：按 256×256 区域反查宿主 UUID。
- `IntestineDimension.INTESTINE`：ResourceKey<Level>；SCALE=4、REGION_SIZE=256、TUNNEL_Y=64。
- 客户端状态：`IntestineStatePacket.clientInside / clientHostName`（TODO(tyranny) 视角切换读取）。

## 世界生成
- 维度 restaurant67:intestine：min_y=-256、height=1600（覆盖主世界 -64~320 ×4）、
  has_skylight=false、has_ceiling=true、ambient_light=0.05、coordinate_scale=4。
- IntestineChunkGenerator：整块实心 intestine_block（亮度 10），按确定性函数 carve 隧道：
  每 256×256 区域一条正弦蛇形主隧道 z=128+80·sin(2π·lx/128)，半径 3+2.5·max(0,sin(2π·lx/24))²（结肠袋膨大），
  高度固定 y=64。无地表/海洋/结构/生物生成。
- Forge 注册 Codec、NeoForge 注册 MapCodec（均经 RegisterEvent → Registries.CHUNK_GENERATOR）。

## 区域绑定
- 默认取宿主坐标 ×4 所在网格单元（传送坐标严格 = ×4）；单元被占用时螺旋找最近空闲单元，
  入口放该单元内同相对偏移。绑定（宿主→区域、入侵者→宿主、回归坐标）随存档持久化。

## 破坏伤害
- IntestineEvents 监听 BlockEvent.BreakEvent：肠道维度内破坏 → hostForBlock → 宿主 hurt 2.0（1 心），
  先查 SureHitNeutralizer（简易领域/落花之情可反制）；宿主拆自己肠道不受伤。事件不取消。

## TODO（留给 lead 接线）
- tyranny：enterBody/exitBody/视角切换（读 IntestineStatePacket 客户端缓存）。
- sorcery：forceExpel 联动（目标体内有入侵者时逼出）。
