# 坐姿识别优化：客户端模型识别 + 类型级学习同步 + 标签兜底

目标：第三方模组人形生物（亚波伦/泰坦neo僵尸等，模型继承 HumanoidModel）自动应用低坐偏移；非人形不误伤。

## 判定原则
渲染端弯腿坐姿发生在 HumanoidModel.setupAnim 的 riding 分支 → "有坐姿"≈模型 instanceof HumanoidModel。

## 1. 客户端识别（ClientSitDetector，client-only 类）
`static boolean isSitModel(Entity e)`：`Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e).getModel() instanceof HumanoidModel`。
（getModel 可能需渲染器已创建；捕获骑乘时渲染器已存在。）

## 2. 类型级学习 C2S 包
`SitLearnPacket(ResourceLocation type, boolean sit)`。
客户端在 Table67Entity.positionRider 的客户端分支：对乘客类型若未上报过（client 静态 reported set）→ 计算 isSitModel 并 sendToServer，记 reported。
服务器收到：存静态学习集 `SitLearning.learnedSit / learnedNonSit`（Set<String>，内存级，重启重学）。

## 3. 服务器判定 serverSeatFactor(Entity)
```
type=registryName
if learnedNonSit.contains -> false
else if learnedSit.contains -> true
else -> entity.getType().is(TAG_SIT) || heuristic(entity)
heuristic: bbWidth<=0.8 && 1.5<=bbHeight<=2.6 && !(instanceof Creeper)
```
seat = sit?0.20:0.55。

## 4. 落座应用
- Table67Entity.positionRider：客户端分支用 ClientSitDetector.isSitModel(rider) 决定 0.20/0.55；服务端分支用 serverSeatFactor(rider)。
- DomainManager.enforceCaptured 的 setPos 用 serverSeatFactor(living)。
- 移除/替换原 Table67Entity.seatFactorFor 的纯标签逻辑为上述双分支。

## 5. 兜底与防误伤
- 保留 sitting_pose 数据包标签（整合包手动加）。
- 客户端对"标签/启发式判sit但模型不弯腿"的类型上报 sit=false（learnedNonSit 覆盖），防误伤爬行者等。
- 纯服务端无客户端学习时用 标签+启发式。

## 门禁
:forge:build 与 :neoforge:build SUCCESSFUL。不改 common/shared/gradle。注释简体中文。
