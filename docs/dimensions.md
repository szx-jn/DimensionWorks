# 维度职责

整合包当前可达维度都进入主线的材料、加工或物流路线。六个 Alex 洞穴维度通过特征原料和 Create 加热搅拌配方接入稳定基质生产，不添加维度专用加工方块。暮色森林沿用现有弹跳封带链作为第五芯片的弹性密封件；除旅行与原料获取限制外，Create/Mekanism 配方不会限制加工地点。

| 维度 ID | 工业职责 | 标志工艺 |
| --- | --- | --- |
| `minecraft:overworld` | 建立工坊基准与六种金属样本 | Create 序列装配、压制；低压奇妙结晶标记不同金属 |
| `minecraft:the_nether` | 取得高温化学线所需的烈焰粉；不是自定义 `the end` | 使用 Mekanism 酸气和 Create 加热混合烈焰粉与多种金属，制备 `kubejs:mixed_metal`；配方本身不锁维度 |
| `minecraft:the_end` | 取得非 Boss 来源的相位构件；不是自定义 `the end` | Create 加热搅拌末地石、AE2 末影粉与高压结晶，制备原版末地相位晶格；配方本身不锁维度 |
| `twilightforest:twilight_forest` | 将暮色资源转成物流密封件；不新建工厂方块 | Create 加热混合、动力锯切割、部署/压制序列装配；配方本身不锁维度 |
| `alex_caves_dimensions:magnetic_caves` | 极性转换、磁通材料、充能构件与废金属重整 | Create 加热搅拌产出极性流体和稳定基质 |
| `alex_caves_dimensions:primordial_caves` | 生物质增殖、琥珀与有机材料培育 | Create 加热搅拌产出原生质原浆和稳定基质 |
| `alex_caves_dimensions:toxic_caves` | 核素提炼、裂变燃料前体与残渣回收 | Create 加热搅拌产出核素浆液，后续可接 Mekanism 化学 |
| `alex_caves_dimensions:abyssal_chasm` | 压力萃取、珍珠壳质生长与深海材料析出 | Create 加热搅拌产出渊压卤液及珍珠/骨质副产物 |
| `alex_caves_dimensions:forlorn_hollows` | 暗相凝练、阴影材料与资源重组 | Create 加热搅拌产出暗相凝液和稳定基质 |
| `alex_caves_dimensions:candy_cavity` | 糖晶析出、溶解/结晶转换与高密度甜品基材 | Create 加热搅拌产出过饱和糖液、糖果副产物和稳定基质 |
| `alex_caves_dimensions:prismatic_depths` | 汇集并校准六种洞穴钥匙，不假称具有未核实的独特矿脉 | Create 机械合成器组装棱彩深渊钥匙 |
| `dw:transfer` | 跨维发运、传输端、打包与存储周转；不是离线生产区 | 现有发运终端、跨维传输端与物流网络 |
| 自定义 `the end`（暂未注册） | 规划中的整合包最终目的地，当前仅显示终端 GUI 占位卡 | 尚未实现；任务书只记录已观察到的稳定回波 |

## 自定义终局目的地：the end

发运终端的专用目标卡片标记为 `the end`，介绍为“漫漫长路的终点”。它指整合包计划中的**自定义终点维度**，不是原版 `minecraft:the_end`；其故事意义承接开场异变。动态缩略图以深紫雷暴、层叠群山和原图轻微马赛克处理后的角色头像表现；头像在群山后间歇性抬起再缩回。

当前卡片只展示目标设定与未锁定信号状态，不会把它伪装成已注册或可传送的维度。该维度、进入流程与最终 Boss 尚未实现，也不在本次齿轮之心重构主线设计范围内。正式接入世界前仍须确定维度 ID、星门的工业能力目标、抵达后的长期职责、Boss 与可观察的终局验收。

## 六洞穴共同约束

- 每维特征加工采用数据驱动 Create 加热搅拌配方，以原料区分工艺主题，不以自制机器注册维度职责。
- Create 工作盆接收配方规定的物品/流体，消耗真实动力并输出物品/流体；产线由玩家使用现有管道和物流组织。
- 本维流体转成稳定基质需消耗 `1000 mB`；六种基质都供齿轮之心主线使用。
- 18 种基础样本保持独立的 Create 自增殖主链与残渣回收备链，不被主线专用配方取代。
- 配方可在任意维度加工；维度价值来自样本来源、生态职责及其长期自增殖链。

## 当前主线状态

六维 Create 特征流体配方与六条基质配方位于 `kubejs/data/dimensionworks_cave_factory/recipe/dimensional_processing/`。配方使用现有 Create 搅拌机和工作盆，不锁定加工维度。维度发运对所有已注册目标开放，不设置暮色或 Alex 洞穴的终端升级门槛。已存在的旅行目的地不等于未验证的工艺已通过游戏内验收。详见[玩家包裹与维度发运](gameplay/parcel-dimension-dispatch.md)。

## 自增殖循环

六个洞穴维度各自的基础产物都有一条 Create 循环，保证拿到首个环境样本后就能建立净增长库存。维度流体与基质配方补充副产物加工，不替换或封锁基础循环。

| 维度 | 主循环载体 |
| --- | --- |
| 磁场 | Mixer 重建富铁黏液与钕材料，Compacting 压出方铅岩与充能方铅岩 |
| 原始 | Compacting 压成石灰岩，Mixer 提取树脂并培育星树果 |
| 毒化 | Mixer 造硫粉，Spout 酸蚀辐射石，Crushing Wheels 提取铀晶碎片 |
| 渊海 | 贻贝培养与 Compacting 压成渊海石，Mixer 培养生物荧光质，Sea Pig 投喂产出海雪 |
| 异寂 | Compacting 生成鸟粪与秽岩，树苗循环产出木料，Fan 出纯粹黑暗 |
| 糖果 | Press 压出冰糖，Mixer 生成明胶与紫色苏打 |

渊海陷窟的海雪是本设计唯一的实体主链：每工位最多 8 只 Sea Pig，由 Deployer 投喂 `#alexscaves:sea_pig_digests`，其余实体只作为可选加速方案。

全设计不新增任何自制生物：涉及生物的环节都只引用模组自带生物（如 Sea Pig）并做机制改动，不新增 `EntityType`、模型、动画或贴图。海猪的消化产出按原生行为掉落到世界上，收集装置由玩家自己搭建。
