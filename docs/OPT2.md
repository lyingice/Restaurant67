# 优化批次2：简易领域跟随 / 模块内部结界渲染 / 横行霸道蚁人化

## A. 简易领域跟随使用者（双版本）
SimpleDomainManager：圆心不再固定于激活点，改为**每tick=使用者实时脚底位置**。
- 中和判定(isNeutralized/圆内)用实时坐标。
- 客户端白粒子圈(SimpleDomainParticleRenderer/ClientSimpleDomainCache)用同步的实时中心；同步包携带中心且每tick/每5t更新中心。
- 完整度衰减/缩圈逻辑不变。

## B. 模块内部结界方块渲染替换（双版本，tyrancy/sorcery/station/toilet）
现状 ModuleBarrierShells 只建外壳，缺**内部暴露面渲染成结界**（主模块有 DomainBarrierOverlayRenderer）。
- 服务器：ModuleBarrierShells 或新同步包，把活跃模块球(center/radius/dimension)周期(每20t/变化)发给客户端。
- 客户端：新增 ModuleBarrierOverlayRenderer（参考主 DomainBarrierOverlayRenderer）：对模块球内"实心且有空气邻格"的pos缓存，RenderLevelStage 绘制微膨胀不透明黑立方体(结界贴图)覆盖原方块；球消失清缓存；登出清。
- 本批原矩阵方案已被后续光影兼容修复替代：四个覆层渲染器均在 `AFTER_ENTITIES` 用独立缓冲提交相机相对坐标，详见 [HANDOFF.md](HANDOFF.md)「光影兼容」。

## C. 横行霸道蚁人化（双版本，"蚁人去哪了?"）
deploy 时把使用者**缩小+送入宿主体内肠道**（参考MJ宇宙蚁人梗）：
- 选宿主：owner 视线拾取实体或最近非玩家 LivingEntity(≤8格)；无宿主则仅自身加速不进入。
- 调用 IntestineManager.enterBody(owner, host) + TyrannyViewManager.enterIntestine(owner)。
- 缩小：1.21.1 用 Attributes.SCALE 设小(如0.25)并记录原值；1.20.1 无SCALE属性则用肠道4x相对缩小表现(不强行render缩放)，记录标记。
- collapse：还原SCALE/标记 + TyrannyViewManager.onCollapse(已含exitBody)。
- 保留现有加速/封闭球/保护。

## 门禁
:forge:build / :neoforge:build SUCCESSFUL。不改 common/shared/gradle。注释简体中文。
