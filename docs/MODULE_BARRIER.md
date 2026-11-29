# 模块封闭结界壳统一接入（tyrancy/sorcery/station/toilet）

问题：新模块只把封闭球注册进 SealedRegions（机制封闭已接 DomainProtectionEvents），但**没有结界方块壳视觉**（无渐建黑壳/急崩）。主 DomainManager 有自己的壳，不注册 SealedRegions，故不重复。

## 方案：SealedRegions 驱动的统一模块结界壳
1. **SealedRegions 扩展**（forge+neoforge）：
   - Sphere 增 startTick/endTick（long，默认0=不计时崩溃）。
   - addSphere 增带 start/end 的重载；旧重载保留(end=0)。
   - 增快照API `List<SphereView> snapshot(ServerLevel)`（key,owner,type,cx,cy,cz,radius,start,end），线程安全拷贝。
2. **四个调用方传 ticks**：tyranny/TyrannyDomainManager、sorcery/SorceryDomainManager、station/StationManager、toilet/ToiletDomainManager 的 addSphere 改传 state.startTick/endTick（或 now/end）。
3. **新增 ModuleBarrierShells**（forge+neoforge，@EventBusSubscriber GAME）：
   - ServerTickEvent.Post/tick：遍历 server.getAllLevels()，snapshot 球；维护 map key→Shell{pending,placed,total,start,end}。
   - 新球→collectBarrierPositions(同主模块: 距离[r-0.7,r+0.3]且可替换)→pending；40t 渐建放置(R67Blocks.DOMAIN_BARRIER_67, flag2)。
   - end>0 且 remaining<=100 → 按 remaining/100 比例从 placed 尾清除(air,flag2)。
   - 球消失(snapshot 无该key)→清空该壳全部 placed+pending。
   - 复用主模块的收集/放置工具逻辑（可抽公共或复制）。
4. 客户端：壳为真实方块，自动渲染黑壳，无需额外同步。内部覆层可选不做。
5. 与可破坏结界兼容：ModuleBarrierShells 的 placed 被创造破坏时，DomainProtectionEvents 现有 barrierOwner 查找只认主模块；需让 findBarrierOwner 也查 ModuleBarrierShells（或破坏后由壳系统自检缺失重建/忽略）。简化：破坏的壳块不重建（允许创造破），壳系统 placed 列表保留但方块已 air 无妨；崩溃清除时 setBlock air 幂等。

## 门禁
:forge:build / :neoforge:build SUCCESSFUL。不改 common/shared/gradle。注释简体中文。
