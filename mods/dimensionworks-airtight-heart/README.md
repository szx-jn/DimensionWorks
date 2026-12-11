# DimensionWorks Airtight Gear Heart

该模块把齿轮之心阶段接入 Create: Crafted Beginning 0.1.1 气密装备：

- 第一阶段开始，通过 CCB 的玩家气体供应接口提供无限 `createcraftedbeginning:natural_air`，不要求玩家穿戴气密套。该供应器会影响 CCB 所有经过玩家气体供应接口的消耗物品（包括气密装备、工具和其他玩家携带的耗气物品），不注入机器气体网络或生产配方；其他气体仍按 CCB 规则消耗。
- 第一阶段后，四件气密装备的六种升级均视为已安装。每种升级按齿轮之心阶段开放启用；每件装备最多同时启用两种。
- 安装/启用限制在服务端校验。玩家不需要穿戴气密装备，齿轮之心进度只读取 Curios 专属槽；库存中的气密装备数据会按阶段整理。

升级阶段映射与当前 CCB 固定版本的内部注册 ID 见 `AirtightUpgradePolicy`。本模块针对 CCB 0.1.1 的菜单和升级边界；更新 CCB 时必须先审查并更新 mixin 契约测试。
