# 机制补全批次规格（用户选定 #2 #3 #4 #5 #9 #23 + 玩家判定）

分阶段：F1/N1=核心（#2#3#4#5#9+玩家），F2/N2=#23合并结界。双版本逻辑一致。

## 通用：必中中和钩子（#2）
进食判定/15s强秒杀=术式必中。新增 `SureHitNeutralizer.isNeutralized(ServerLevel, LivingEntity)`：
- 实体处于某活跃**简易领域**圆内（见#4）→ true；
- 实体有**落花之情**效果（见#5）→ true。
在 enforceCaptured 的"进食失败置failed"与"15s forceKill"前检查：若中和→跳过该次失败/秒杀（必中被抵消），并重置/不累计死期。
（预留事件钩子便于扩展，如领域展延。）

## #4 简易领域（物品）
物品 `simple_domain_talisman`（简易领域符）。右键激活：记录玩家简易领域{center=脚底, integrity=1.0, baseRadius=3}。
每tick：若玩家在他人领域内且正在中和必中→integrity 快速下降(如0.02/t)；否则缓慢(如0.002/t)。
radius = baseRadius * integrity。integrity<=0 失效。
客户端：脚底白色粒子圆环（半径=radius），每tick送粒子。
激活期间该玩家免疫必中（isNeutralized）。物品冷却。

## #5 落花之情
效果 `falling_blossom`（或物品授予）。持有该效果→isNeutralized=true（自动反击/抵消必中）。
用物品 `falling_blossom_charm` 右键授予自身效果(时长如60s)+冷却。

## 玩家/老板判定（other）
- 配置 affectPlayers 默认 true；ownerImmune 默认 false。
- 玩家（含老板）被捕获→坐上餐桌；玩家**不NoAi**、**可下椅**（骑乘可脱离）。
- 玩家进食=**主动右键餐桌实体**（Table67Entity.interact）：对该玩家做一次进食判定（同概率公式）；成功累加；**完整吃完N次成功→存活**（标记released/免疫该领域）。
- 玩家15s无成功进食→forceKill（除非中和）。老板下椅后不吃 likewise 死。
-  mobs 保持自动5s判定。

## #3 血量维持（领域对抗惩罚）
每 HEALTH_CHECK_INTERVAL(如100t) 检测老板血量比例 healthFrac：
- 与上次检测比跌落中等(如 drop>0.25 且 healthFrac>0.2)→领域 endTick 减少(如-200t)，提前结束风险；
- 特别严重残血(healthFrac<=0.2)→无法维持→立即 collapse。
- 检测前回复上来则不惩罚。记录 lastHealthFrac per owner。

## #9 可破坏结界
- 配置 `barrierBreakableCreative` 默认 true。
- DomainProtectionEvents.BreakEvent：若破坏者创造模式且配置开→不取消（允许破）；否则取消。
- 结界被破时发自定义事件 `BarrierBreakEvent`（pos, breaker, domainOwner）供后续调用（#25完整度等）。
- 生存模式默认不可破（保持封闭）。

## #23 合并结界（F2）
- deploy 时若与现有领域球体重叠→加入/形成**组**；取消各自壳，重建**一个合并壳**：center=组成员展开者位置平均，radius=增强(覆盖所有成员球,如 maxDist+baseR)。
- 组合并壳维持到**所有**成员领域溃败才清除；个别溃败不拆壳。
- 大结界内充斥**优势者**必中：优势者=组内血量比例最高者；其领域规则(进食/秒杀)作用于壳内；非优势者领域规则弱化或仅存。
- 组数据持久化；溃散/读档正确维护。

## 门禁
各阶段 :forge:build / :neoforge:build SUCCESSFUL。不改 common纯Java约束/shared/gradle。注释简体中文。
