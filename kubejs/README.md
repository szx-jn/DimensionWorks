# KubeJS

## 当前固定模组的数据修正

`server_scripts/pack_resource_corrections.js` 移除导致现有食物标签加载失败的未注册项。`data/culturaldelights/loot_table` 用当前 `minecraft:any_of` 条件恢复两种牛油果叶的剪刀、精准采集和自然掉落。`data/farmersrespite` 恢复茶壶掉落及流体 NBT，并用原版动作条件实现修剪进度；女仆存储和下界万象进度使用当前注册的物品、效果名称。对应整包运行结果见[本次验证记录](../docs/validation/2026-11-14-compat-cleanup-and-dispatch.md)。

## Create: Mobile Packages 内容隐藏

`startup_scripts/hide_create_mobile_packages_content.js` 从该模组专属创造栏隐藏运输蜂停泊港、便携式仓库管理器、运输蜂和打包生物刷怪蛋；`client_scripts/hide_create_mobile_packages_content.js` 将同一组注册 ID 从 JEI 隐藏。仅按完整注册 ID 过滤，`create_mobile_packages:mobile_packager` 打包工具与其他模组内容均保留。Jade 的运输蜂停泊港提示另由 `config/jade/plugins.json` 关闭。现存物品、实体、配方和存档内容不删除。

## 原生 Create 饮料配方

`server_scripts/cocktail_create_recipes.js` 在 `after_mods` 数据阶段修正 Cocktails Delight 1.1.12 的 24 对注液/排液配方，保持原配方 ID 和 250 mB 数量。Kraken Rum、Nut Brown Ale、Rum 使用并返还 Brewin and Chewin 啤酒杯，其余 21 种保持玻璃瓶。脚本使用原生 `neoforge:single` 流体输入及 `id` 产物字段，不改第三方 JAR 或源码；不复制第三方资源到仓库。更新此表时须核对固定资产的材料、数量、容器和条件，并验证实际原生配方。

存放 DimensionWorks 的 KubeJS 脚本、配方、标签和数据。

建议结构：

- `startup_scripts/`
- `server_scripts/`
- `client_scripts/`
- `data/`
- `assets/`

## ME 动力路线配方

`server_scripts/me_memory.js` 提供 20 种正常卡配方、16 种四卡逐级升级配方和五代驱动器配方。DDR1 使用工程处理器与强化合金；后续驱动器用一台前代驱动器、四个对应电路和四个合金升级。升级使用具名 `ServerEvents.modifyRecipeResult` 回调，复制原驱动器的完整 `minecraft:block_entity_data` 组件，保留内存卡及设置；保留的前代卡须另行升级至同代才生效。普通 DDR5 卡不再使用反物质。

`startup_scripts/me_memory.js`、`client_scripts/me_memory.js` 与 `server_scripts/me_memory.js` 仅针对 Applied Create 和 Neo ECO AE 注册的应力存储物品隐藏创造栏/JEI 条目并移除产出配方。Neo ECO AE 的应力元件、ECO 与 MEGA 外壳及 ECO-MEGA 应力元件不纳入整合包动力存储路线；DimensionWorks 自研内存驱动器和内存卡保持可用。该过滤不限制相关物品的拾取、使用或背包存量。

`data/dimensionworks/recipe/advanced_speed_controller.json` 保留 5×5 动力合成图案，将原四个粉碎轮和四个电子管分别换为四个工程处理器、四个强化合金，使两条路线共用中后期工业材料。实时 SU/RPM 规则见 [`../docs/design/me-live-stress-network.md`](../docs/design/me-live-stress-network.md)。

## 能量板工业制造

`startup_scripts/energy_plate.js` 保留顺序装配中间物 `kubejs:incomplete_energy_plate`，新增物品需完整重启。成品直接使用 Mekanism 的 `mekanism:energy_tablet`，不再注册重复的自定义能量板。

`data/dimensionworks/recipe/energy_plate.json` 提供一次循环、固定产出 1 个 `mekanism:energy_tablet` 的 Create 顺序装配：1 块铜板经注液器消耗 250 mB 熔融金，再由机械手依次消耗 1 红石粉、1 灌注合金和 1 个 AE2 OMNI Cells 复杂链路处理器（`ae2omnicells:complex_link_processor`），最后机械压力机定型。处理器接入下界合金碎片电路板与印制硅的 AE 压印加工链。`server_scripts/me_memory.js` 只删除 Mekanism 原生能量板配方，保留这条新配方；能量立方和感应储能元件继续退役。

工艺成本、物流、绕过边界与验证要求见 [能量板工业制造](../docs/design/energy-plate-production.md)。

## 暮色森林拆解台

`twilight_uncrafting_table.js` 移除拆解台配方，从暮色森林创造栏及 JEI 隐藏物品，清理玩家物品栏，并阻止放置和使用。已放置的拆解台在所在区块加载后移除；未加载的区块不会提前修改。箱子等容器内的存量不会主动扫描，进入玩家物品栏时才清理。启动脚本变更需要完整重启。

## 车万女仆妖精生成

`server_scripts/touhou_little_maid_fairy_natural_spawn.js` 通过生成检查与实体加入世界两层事件，禁止车万女仆的女仆妖精（`touhou_little_maid:fairy`）生成，包括自然生成、刷怪蛋、刷怪笼、命令和模组直接添加；存档中的妖精重新加载时也会被拦截。已加载的妖精不会因脚本热重载立即消失，需重新加载所在区块或重启服务端。此规则不扫描每 tick 的实体列表。

## 齿轮之心

`startup_scripts/gear_heart.js` 注册两个最高稀有度的齿轮之心和七个独立贴图的修复碎片；`server_scripts/gear_heart_recipes.js` 提供七个固定 ID 配方。
`startup_scripts/hide_gear_heart_content.js` 与 `client_scripts/hide_gear_heart_content.js` 分别从「维度工坊」创造页签和 JEI 隐藏 `kubejs:gear_heart`、`kubejs:gear_heart_enchanted`；物品注册、任务奖励/检测、装备槽与配方不受影响。
四张齿轮之心贴图均为 32x32；所有状态都不启用附魔光效。

| 物品 | `CustomModelData` | 状态 |
| --- | --- | --- |
| `kubejs:gear_heart` | `0` | 常态外观，携带七条未修复工业瓶颈 |
| `kubejs:gear_heart` | `1` | 破损外观，携带同样的七条未修复工业瓶颈 |
| `kubejs:gear_heart_enchanted` | `0` | 全链释限，不显示工业瓶颈 |

`kubejs:gear_heart` 本身就是带工业瓶颈的物品，不需要手动设置 `CustomModelData`；物品说明会直接列出当前七条工业瓶颈，已破除项在原位置改为绿色效果。
`kubejs:gear_heart_enchanted` 为全链齿轮之心。`kubejs:gear_heart_repair_fragment_1` 至 `_7` 对应七个固定配方，
右键已装备的齿轮之心必须按 1 到 7 的顺序使用重构芯片；每次重构同时线性提升 RPM 与攻击力，并增加最大生命值（前六次每次 +1.5 颗心，最后一次 +1 颗心）。
`kubejs:end_phase_lattice` 由末地石、AE2 末影粉和高压结晶加热混合，用于第七芯片；`server_scripts/prismatic_depths_key.js` 将棱彩深渊钥匙改为六洞穴钥匙、高压结晶与岩浆膏的 Create 机械合成。配方、维度职责、任务依赖和最终占位终点说明见[齿轮之心重构主线](../docs/gameplay/gear-heart-mainline.md)。任务只要求合成 Prismatic 钥匙并实际进入该维度；自定义 `the end` 与其 Boss 尚未实现。

`data/curios/` 新增专属 `gear_heart` 槽，只接受齿轮之心；装备后由 RPM Limit 模组拦截
手动取下并设为死亡保留。齿轮之心不可摘除，初始提供交互距离 +3 格、急迫 II、夜视 I；每次重构使交互距离再增加 1 格（满级 +10），急迫在第 2、4、7 次重构分别提升至 III、IV、V，夜视始终为 I。攻击力与最大生命值按七阶段重构成长。

普通默认上限为 32 RPM，佩戴齿轮之心后从 256 RPM 按连续重构进度线性提升至 10,240 RPM。第三项移除矿物处理次数额度，第四项移除 AE2 自动合成并发额度。登录和装入芯片时，RPM Limit 按装备实物补记 `dimensionworks_rpm_limit:reconstruction` 各阶段。

`server_scripts/shift_orders.js` 与 `data/dimensionworks/advancement/shift_orders.json` 对应任务书的时钟校表。首格决定订单，仅计快捷栏，不扣货。退信仅提示有偏差的物料。更改相位配方须同步核对谜面与最小开机库存。见[交接班](../docs/gameplay/shift-log.md)。
工业额度运行效果与破除位写入同一模组，详见 `mods/dimensionworks-rpm-limit/README.md`。

贴图生成流程见 `scripts/README.md`。

## 洞穴维度工厂数据

`data/dimensionworks_cave_factory/recipe/dimensional_processing/` 使用 Create 原生 `create:mixing` 配方处理六维样本、产出特征流体并将流体转成稳定基质；`recipe/module_recipe_rule/` 映射 Create 相位转换模块的增产配方。
`data/ae2/recipe/network/cells/` 把渊压基质接入 128³ 空间存储元件配方。

## 洞穴基础产物自增殖

`server_scripts/cave_self_propagation.js` 为六维共 18 项基础产物各提供一条 Create 主链和一条残渣备链，不依赖自制维度加工方块。

- 主链：`dimensionworks_cave_factory:self_propagation/<dimension>/<target>_primary`
- 备链：`dimensionworks_cave_factory:self_propagation/<dimension>/<target>_recovery`
- 中间物：`dimensionworks_cave_factory:self_propagation/support/<dimension>/<name>`

Create 的 Mixer、Press、Crushing Wheels、Saw、Deployer、Spout、Fan 等加工配方每个条目只消耗一个物品，所以 `"2x item"` 的写法会由脚本中的 `expandIngredients` 展开成重复条目。调整配比时只需改这个前缀。

目标组标签位于 `data/dimensionworks_cave_factory/tags/item/self_propagation/` 与同结构的 `tags/fluid/self_propagation/`，供任务、JEI 说明与后续模块映射引用。

## 基础矿物与常规金属三路线

本包将原版粗铜（`minecraft:raw_copper`）显示为“氧化铜”，粗铜块显示为“氧化铜块”；英文分别为 Copper Oxide 和 Block of Copper Oxide。语言覆盖位于 `assets/minecraft/lang/`，仅调整显示名称，物品 ID、纹理、标签、默认熔炉和高炉烧制均保留。不新增其他现实铜化合物。铜、黄铜、青铜及相关加工/用途配方盘点见 [铜配方清单](../docs/design/copper-recipe-inventory.md)。

`server_scripts/basic_mineral_propagation.js` 管理矿种、压制辅料、结合器倍率与三条磁选线。`server_scripts/industrial_supply.js` 按地层、农业、化学、暮色、精炼分组。`server_scripts/workshop_parts.js` 管理三种母料、六种常备件和批量扩建。新物品由 `startup_scripts/mineral_processing_items.js` 注册，重启后由洞穴工厂统一页签收录。详见[资源生态](../docs/resources.md)。

`server_scripts/copper_processing.js` 保留 CCB 反应釜还原和氧气注入。每锭磨一粉，四粉和一圆石加热得到三块辉绿岩。每块注入 8,000 GU 氧气，最低绝压 200,000 Pa，产两份氧化铜。无铜种时可用海晶碎片和沉积物，或用磁选网补辉绿岩。

煤炭由普通加热的 CCB 反应釜消耗两份木炭、一份黏结剂和 2,000 GU 氢气得到两份。八次电解可配一批注气和八批制煤。

## 余烬面粉与红石

`server_scripts/cinder_flour_recipes.js` 将 Create 原版下界岩粉碎配方改为固定产出 1 个余烬面粉，另有 2 个各以 85% 概率、2 个各以 89% 概率额外产出（逐个物品独立判定）；4 个余烬面粉可在工作盆压制成下界岩。余烬面粉经注液器注入 250 mB Create: Diesel Generators 原油，可制成 1 个红石粉。旧的红石矿物自增殖线已移除。

完整矿物形态清单、路线分类和验收步骤见 `../docs/design/basic-mineral-production-lines.md`。

## 稳定硫供应

`server_scripts/sulfur_processing.js` 新增普通加热工作盆搅拌：4 个余烬面粉 → 1 个 `kubejs:crude_sulfur`（粗硫）；Create 磨石将 1 个粗硫固定磨成 1 个 `mekanism:dust_sulfur`。粗硫由 `startup_scripts/mineral_processing_items.js` 注册，复用原版粗金纹理；更新后需要完整重启以加载新物品。

下界岩粉碎与压块回流沿用原配方。优先回流母料后，每加工一个下界岩期望剩余 0.48 个余烬面粉，即长期平均约 8.33 次粉碎净产一份硫；概率波动需要库存缓冲。余烬面粉同时供红石与硫使用。

下界岩压块回流的四份面粉已展开为四个独立输入条目，修正旧 `4x` 写法导致实际扣料不足的风险。

移除 Mekanism `reaction/coal_gasification/` 下的 `coals`、`dusts_coals`、`blocks_coals` 三条原生煤炭/木炭制硫配方，保留火药制硫及其他硫化学。`forge:dusts/sulfur` 合并 Mekanism 与 Alex’s Caves 硫粉，硫化氢和铀精矿配方改用该标签；旧洞穴配方的硫粉输出和任务物品保持兼容。

工艺设定、产能与验证边界见 [稳定硫供应设计](../docs/design/sulfur-production.md)。

## 烈焰蛋糕红石成本

`server_scripts/blaze_cake_redstone_cost.js` 统一替换所有产出 `create:blaze_cake_base` 的配方，要求鸡蛋、糖、灰烬粉（Create Cinder Flour）和 1 份红石粉经机械压制合成底料。原版将底料注入 250 mB 熔岩制成烈焰蛋糕的配方保留不变；这样附属模组若提供其他底料配方，也不会绕过红石成本。

## 下界合金碎片工业制造

- `startup_scripts/netherite_scrap.js` 注册无特质混合金属与特质混合金属中间物。
- `server_scripts/netherite_scrap_crystallization.js` 先用液态硫酸、液态二氧化硫、铁锭、金锭、铜锭、AE2 末影粉（`ae2:ender_dust`）和坚固板在加热工作盆中混合，产出无特质混合金属；再以一颗带 `DimensionWorks.Metal = "netherite"` 的下界合金高压结晶进行序列组装，最后冲压得到 2 个下界合金碎片。
- 两种化学液体均使用 Mekanism 10.4 原生流体与原生贴图；二氧化硫可由原生旋转浓缩器从气体冷凝，硫酸使用 Mekanism 液态硫酸生产链。无需自定义流体或额外贴图。
- 完整材料、配方和验收要求见 [下界合金碎片生产设计](../docs/design/netherite-scrap-production.md)。

## 熔融金属与特殊材料

`startup_scripts/molten_metals.js` 通过可复用的 `MoltenMetalFluidDefinition` 注册 21 种熔融金属、合金与特殊材料流体，使用 `dimensionworks:` 命名空间并提供中英文名称。该脚本只注册流体，不自动添加熔炼、浇注或材料加工配方；这些配方应在后续服务端脚本中按各机器的实际能力分别实现。

`server_scripts/molten_metal_recipes.js` 将对应锭熔成 1,000 mB（1 B）流体，并定义黄铜、青铜熔融混合配方。21 种熔融流体的冷却配方位于 `data/create_dragons_plus/recipe/freezing/`：使用 Create: Connected 冷冻触媒和 Create: Dragons Plus 鼓风冷冻类型处理 1,000 mB 熔融流体桶，输出空桶与 1 个对应锭，保持 1 个锭与 1 B 流体一一对应。

## Create 染色触媒兼容

`data/create_dragons_plus/tags/blocks/fan_processing_catalysts/coloring/` 为 Create: Connected 的 16 色染色触媒补充 Create: Dragons Plus 所需的方块标签。Create: Connected 1.2.3 只为 Garnished 生成了染色触媒兼容标签，漏掉 Dragons Plus 使用的标签；补齐后，鼓风机可通过对应触媒执行批量染色。标签采用可扩展合并，不替换其他数据包内容。

## 高中化学核心气体

- `startup_scripts/chemistry_gases.js` 以 Create: Crafted Beginning 的 `createcraftedbeginning:gas` 注册表作为整合包化学气体定义来源。当前注册 14 种：二氧化碳、一氧化碳、氮气、氨气、一氧化氮、二氧化氮、一氧化二氮、硫化氢、甲烷、乙炔、臭氧、硝酸、氢气和氧气。
- 同一脚本还将原有 12 个 `dimensionworks:` Mekanism Chemical ID 保留为旧存档 ChemicalStack 读取兼容项；活动配方统一改用 CCB 气体。Mekanism 自带气体（例如核废料）仍归 Mekanism 管理，不复制到 CCB。
- `server_scripts/chemistry_gas_recipes.js` 使用 CCB `reactor_kettle` 配方，以 `GasStack` 合成气体；原有化学配方 ID、物品/流体原料、气体比例和产物数量保持不变，木炭制 CO/CO2 的原数值分别为 125/250。水电解制氢/氧是新增上游配方。
- 铜还原与辉绿岩提纯也使用 CCB 气体：还原保持 250 CO → 250 CO2；辉绿岩提纯调整为 8,000 GU 氧气、最低 200,000 Pa（2 atm）→ 2 氧化铜。旧的工作盆 Mekanism 气体桥接仍供原生 Mekanism 化学品流程使用。
- CCB 气体数值单位为 GU；迁移时保留原数值，但 GU 不等同于 Mekanism 的 mB ChemicalStack。获取方式是整合包工业生产线的简化模型，并非逐原子复刻实验室制备。新增气体的 CCB 翻译与颜色分开管理；颜色仅用于区分，不表示真实颜色或物态。
- `server_scripts/ccb_balance.js` 只将 CCB 自带气体注入室配方的耗气量提高为原来的 8 倍，并把最低绝对压力提高到 200,000 Pa（2 atm；保留配方原有更高压力要求）；RPM Limit 另按环境压差强制至少 40,000 Pa 泵增压（1024 RPM 等效），不足时禁止处理。反应釜等其他配方类别不受这条规则改写。自定义铜提纯配方在 `copper_processing.js` 中单独平衡。
- 气体注入室的盆式与传送带批次按气密泵压力增幅收口：等效 256/512/1024/2048/4096/6144/8192 RPM 分别最多 8/12/16/24/32/48/64 件。气密压力调节泵仍可排气/调压，但不再增加压力；否则低速升压会绕过并行档位。


## Create 工作盆 Mekanism 气体输入与输出

- 该 Mekanism ChemicalStack 桥接仍服务于 Mekanism 原生气体专用流程（如皮蛋配方中的 `mekanism:spent_nuclear_waste`）及旧存档兼容；维度工坊新增化学链和铜反应使用 CCB 气体，不再依赖此工作盆缓冲。
- 工作盆拥有独立的进气、出气缓冲，各 10,000 mB、每个缓冲只存一种气体。管道灌入进气缓冲、抽取出气缓冲。
- Create 配方以内部物品 `dimensionworks_mek_stress:gas_output` 的 NBT `Gas`（注册 ID）和 `Amount`（mB）指定气体产出，可与普通物品同时产出，标记不会掉落。可选的 `InputGas` 与 `InputAmount` 指定进气消耗；`InputOnly: true` 表示只消耗进气、不占用出气缓冲。气体不足、气体类型不匹配或产物无空间时不能加工。可选 `ExcludeSuperheated: true` 限制配方不能在超级加热时执行，匹配与实际执行都检查。
- 工作盆无盖或开盖时，每 20 游戏刻合计流失 200 mB，按进气、出气缓冲存量比例分摊；总量不足时清空。只有盆正上方关闭的柴油动力工作盆盖（`createdieselgenerators:basin_lid`）能阻止流失；屋顶、普通方块和搅拌器不视作密封盖。所有盆内 Mekanism 气体均遵循此规则，与气体种类无关，液体不受影响。

其他气体配方可复用同一输出标记，并按需设置进气要求；进气缓冲只通过配方消耗，出气缓冲可由管道抽空。切换产出气体前需抽空出气缓冲。

## Create 烈焰人燃烧室柴油动力燃料

`data/dimensionworks/blaze_burner_fuel/` 为 Create: Liquid Fuel 注册 Create: Diesel Generators 的四种有效发动机燃料：柴油、生物柴油、汽油和乙醇。柴油、生物柴油与乙醇提供普通加热；汽油提供超级加热。

燃料定义使用 Create: Liquid Fuel 2.2.0 的 `fluid`、`burnTime`、`superHeat` 和 `amountConsumedPerTick` 字段。当前平衡值分别为柴油 32、生物柴油 24、汽油 24、乙醇 16，均每 tick 消耗 1 mB；这些是整合包自定义燃烧参数，不是柴油动力引擎 SU 参数的直接换算。

原油与植物油未加入：当前柴油动力版本没有为它们注册对应的发动机 FuelType，避免将原料油误作可直接驱动发动机的成品燃料。这些数据只影响 Create 烈焰人燃烧室，不会改变柴油动力引擎自身的燃料倍率或燃烧器规则。

## 配方加载兼容

`startup_scripts/mekanism_schema_compat.js` 对当前 KubeJS Mekanism 插件无法正确解析的 rotary、washing、reaction、separating、evaporating 类型使用原始 JSON schema，保留 Mekanism 自身对配方的解析和校验。其余正常工作的类型（包括 crushing、combining）保留插件的类型化接口；上述五种类型的新配方使用 `event.custom`。

部分上游集成配方缺少依赖条件：ComputerCraft 网络监视器、暮色森林酒类配方、已不存在的驴肉配方及未注册的熔岩渔网配方在对应依赖或物品不存在时跳过加载，保留原材料与产出定义。AE2 128³ 空间存储元件配方删除未使用的图案键，修复配方被拒绝加载的问题。Cultural Delights 0.16.7 内置的四个原版汤品覆盖 JSON 为 0 字节，KubeJS 以 1.20.1 原版合法配方重新提供同 ID 文件，恢复甜菜根汤、蘑菇煲和两种兔肉煲并消除 EOF 解析报错。

## 下界岩自增期望

`server_scripts/cinder_flour_recipes.js` 的每个下界岩产出 1 个保底余烬面粉、2 个各有 85% 概率的面粉和 2 个各有 89% 概率的面粉，期望共 4.48 个。4 个面粉压回 1 个下界岩后，期望净余 0.48 个面粉，等价于净增 0.12 个下界岩（12%）。概率按每个物品独立计算；循环需保留库存缓冲，不能保证每轮都盈利。

## 森罗物语配方接口

清单加入 KubeJS Kaleidoscope 1.1.0，提供上游森罗配方联动接口；本次保留附属原生配方，未新增自定义配方脚本。附属清单、依赖与兼容性边界见 [食物附属扩展](../docs/design/food-addon-expansion.md)。

## 魔法皮蛋

成品与全能打包工具共用 `DIMENSIONWORKS_TRANSFER_TRANSCENDENT`“超越级”品质。名称、品质文字与物品槽边框使用 Item Borders / Prism 统一动态颜色，脚本不自行绘制边框；未完成工件不使用该品质。

`server_scripts/magic_century_egg.js` 移除原皮蛋及其后续皮蛋粥配方，并从创造栏、JEI 和玩家物品栏清除原皮蛋。新链先在工作盆中用 1 个鸡蛋、100 mB 水、100 mB 熔融铁和 100 mB `mekanism:spent_nuclear_waste` 搅拌；用尽的核废料通过工作盆进气缓冲纯消耗。产物随后熔炼、洗涤，再进入七段 Create 序列组装：第一段 8 轮、每轮冲压 7 次，形成紧压皮蛋芯；第二段装配普通金苹果、末影珍珠和钻石；第三段装配 AE2 工程处理器、256K 存储元件，以及 Mekanism 钋球、终极控制电路、原子合金和 Create 精密构件；第四段装配 1K ME 元件、1K 全能元件、1K 复杂全能元件、1K 量子元件，以及福鲁伊克斯、充能赛特斯石英和赛特斯石英水晶；第五段装配盈能水晶、盈能福鲁伊克斯水晶、水晶锭、水晶矩阵、超导锭、超导处理器和 16M ECO 存储组件；第六段装配 64M/256M ECO 存储组件、L4/L6/L9 ECO 计算晶体阵列及计算并行/线程核心；最后一段 8 轮、每轮冲压 3 次、切割 1 次、注入 1 B 熔融下界合金，并装配暮色森林任意原木与量子全能元件。原版材料均有持续自动化来源：金苹果可由金锭/金粒合成，末影珍珠来自末影人农场，钻石来自自动采矿与矿物处理。

成品 `kubejs:magic_century_egg` 食用后通过 `dimensionworks_magic_egg` 打开独立效果选择界面，提供名称/模组 ID 搜索、增益/中立/减益分类、滚动多选、仅看已选与清空按钮。界面以代码绘制文字按钮和勾选框，不使用箱子物品槽或新增贴图。首次默认均未选择，效果等级可设为 1～255 级；所有效果（包括漂浮及影响画面的效果）均保留。底部免责声明：“有些效果可能造成画面被影响，整合包概不负责这些效果，请谨慎选择”。确认后仅添加所选效果：持续效果为 30 分钟，瞬时效果立即触发，同时启动 30 分钟死亡倒计时。关闭未确认界面会放弃本次选择，皮蛋不退还，不获得效果也不启动倒计时。

服务端记录上一次确认的完整效果 ID 列表，死亡复活与退出重连后仍保留。之后成功打开界面会先询问是否继承：选择“是”立即应用上次选择并启动同样的倒计时；选择“否”进入空白选择界面。取消不会覆盖历史记录，确认空选择也会被记录。更新整合包后已移除的效果会从继承列表排除。

死亡倒计时与选择历史分开处理。倒计时标记包含服务端运行周期 ID，服务端重启后玩家首次登录会重置上次进程遗留的计时；任何死亡重生以及倒计时处决都会清除标记。效果选择历史仍跨死亡、重连和重启保存。

倒计时内再次食用不打开菜单、不重新添加效果，而是先清除状态效果，将生命值设为零并调用 `die(genericKill)`，绕过伤害减免与伤害拦截；到期使用相同处理。发起处决前先清理倒计时，避免死亡被其他逻辑拦截后重复处决；成功死亡时在死亡位置播放三轮各 5 秒、覆盖 9×9×9 的烟花粒子。服务端只在打开时遍历注册表，搜索、滚动和勾选均在当前玩家客户端处理，不添加实体或区块加载；倒计时复用玩家 tick。
