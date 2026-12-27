# DimensionWorks Cave Factory

`dimensionworks_cave_factory` 提供六种洞穴特征流体、稳定基质与来源残渣、跨维流体安瓿、Create 机械模块附加能力，以及熔融金属露天结晶。它不注册维度专用加工方块；洞穴资源加工由 Create 搅拌机、工作盆与数据配方完成。

目标基线为 Minecraft 1.21.1、NeoForge 21.1.267、Java 21、Create 6.0.10；模组版本为 `0.1.7`。

## 当前功能

- 六维特征流体分别对应极性、原生、衰变、渊海、暗相和糖晶路线。
- 每批维度加工通过 Create 加热搅拌配方产出 `250 mB` 特征流体及对应物品副产物；消耗 `1000 mB` 特征流体的基质配方产出一枚稳定基质。
- `fluid_ampoule` 单件容量为 `250 mB`，最大堆叠 16。离开来源维度后按配置计时，过期返还空瓶与来源残渣。
- 安瓿仅用 `AMPOULE_FLUID` 数据组件存储流体及其组件，装卸使用 NeoForge 物品流体能力。`IFluidAmpoule` / `AmpouleExpiry` 是状态观察、过期结算、堆叠判定与频道入库准备的公开 API。外部模组不得读取安瓿实现类或 `minecraft:custom_data` 内部键。
- Create 搅拌机、压力机、动力锯、磨石和粉碎轮控制器可安装 `phase_converter`。对显式映射的成功配方，每五次额外产出一份主物品结果。
- `dimensionworks:molten_*` 熔融金属流体连续露天暴露 30 秒后结晶；源流体保持源状态，流动状态保留流量。转换只检查已登记且已加载的位置，不强制加载区块或扫描全世界。
- `dimensionworks_cave_factory:main` 是全整合包自有物品的统一创造页，使用独立绘制的「维度工坊徽记」图标。

## 数据入口

- `kubejs/data/dimensionworks_cave_factory/recipe/dimensional_processing/`：12 条洞穴样本加工配方与 6 条流体到稳定基质配方，均为 `create:mixing`。
- `kubejs/data/dimensionworks_cave_factory/recipe/module_recipe_rule/`：相位转换模块可增产的显式配方 ID。
- `kubejs/server_scripts/cave_self_propagation.js`：六维 18 类基础产物的 Create 自增殖主链与残渣回收备链。
- `kubejs/startup_scripts/molten_metals.js`：熔融金属流体与桶注册。
- `scripts/draw_creative_tab_icon.py`：统一创造页徽记绘图源。

## 已移除

九种旧工厂系列方块及其物品、方块实体、菜单、GUI、结构/加工逻辑、JEI/Jade/Ponder 接入、方块资产和生存配方均已删除，不保留兼容注册或旧机器存档迁移。六种洞穴流体、基质、残渣、安瓿、Create 模块宿主及熔融金属结晶不属于该删除范围。

## 验证

```sh
./gradlew :dimensionworks-cave-factory:test :dimensionworks-cave-factory:build
./gradlew :dimensionworks-cave-factory:runGameTestServer
./gradlew :dimensionworks-cave-factory:runGameTestServer -PcrystalCheck
./gradlew :dimensionworks-cave-factory:runClient -PcrystalCheck
```

`crystalCheck` 使用隔离运行目录验证真实 KubeJS 流体注册、露天结晶路径与共享创造页。GameTest 和检查类不进入正式模组 JAR。
