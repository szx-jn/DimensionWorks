# 资源生态

六个 Alex 洞穴维度各自提供一组原生样本、特征流体、稳定基质和来源残渣。加工使用现有 Create 搅拌机与工作盆，不添加维度专用机器；专属原料定义加工主题，配方本身不锁定机器所在维度。

## 输入分类

- 采矿：钕、方铅、铀、渊海石、秽岩和糖晶等地质材料。
- 农业与生态：南洋杉树脂、星树果、海雪、生物荧光质和明胶。
- 生物：恐龙组织、遗弃者相关材料等生物资源。
- 流体与化学：紫色苏打、酸液、硫粉和化学中间体。
- 回收：六维残渣与过期封装的来源产物。

## 效果流体

Create 加热搅拌配方以维度样本为输入，每次加工产出 `250 mB` 特征流体与对应物品副产物。基质配方消耗 `1000 mB` 同类流体并产出一枚稳定基质，使用同一套 Create 搅拌机/工作盆工序，不需要独立稳定器。本维流体可通过 Create 管道和储罐搬运；跨维流体只能通过 `fluid_ampoule` 封装运输。

## 稳定基质

- `polarity_matrix`：极性基质
- `genesis_matrix`：原生基质
- `decay_matrix`：衰变基质
- `pressure_matrix`：渊压基质
- `umbral_matrix`：暗相基质
- `crystal_matrix`：糖晶基质

基质配方消耗 `4 x 250 mB` 对应流体并生成一个稳定基质，可在任意维度加工。

## 残渣

六种来源残渣分别是 `polarity_residue`、`genesis_residue`、`decay_residue`、`pressure_residue`、`umbral_residue` 和 `crystal_residue`。安瓿过期结算会按来源返还残渣；Create 自增殖备链消耗残渣回收本地基础样本。残渣不再来自已移除的签名机器。

## 基础产物自增殖

六维各 3 类基础产物（共 18 项）都有一条 Create 自增殖主链和一条残渣回收备链，全部定义在 `kubejs/server_scripts/cave_self_propagation.js`。

| 维度 | 自增殖主链产出 | 备链残渣 |
| --- | --- | --- |
| 磁场 | 富铁黏液、粗赤/青钕、三色充能方铅岩 | `polarity_residue` |
| 原始 | 石灰岩、南洋杉树脂、星树果 | `genesis_residue` |
| 毒化 | 硫粉、酸蚀辐射石、铀晶碎片 | `decay_residue` |
| 渊海 | 渊海石、生物荧光质、海雪 | `pressure_residue` |
| 异寂 | 秽岩、荆棘木、纯粹黑暗 | `umbral_residue` |
| 糖果 | 冰糖、明胶、紫色苏打 | `crystal_residue` |

主链不消耗目标产物本身；备链将残渣重新投入 Create 加工。加工配方与输入来源清单见[齿轮之心重构主线](gameplay/gear-heart-mainline.md)。
