# DimensionWorks 简体中文汉化

`dimensionworks_localization` 是随 DimensionWorks 客户端分发的 NeoForge 汉化 Mod，目标为 Minecraft 1.21.1。它主要提供资源覆盖，并有一个只在 Iris 存在时启用的客户端 Mixin，用于把固定版 Complementary Unbound 的中文选项表合并到 Iris 的光影选项界面；Mixin 从本 Mod 自身的类路径资源读取译文，不访问启动早期尚未建立的 NeoForge `ModList`。译文不可用时只记录错误并继续加载光影。不注册物品、方块、命令或网络包。现有译文在迁移阶段完整保留；下述覆盖数字来自原 1.20.1 内容，须在目标第三方 JAR 锁定后重新审计源键和指南路径，不能视为 1.21.1 已完成汉化验收。

## 覆盖范围

- 按当前安装模组版本补齐全部缺失的 `zh_cn` 语言键；以构建预检统计为准。
- Omnisearch 2.2.0：启用物品提示中的按键说明，并将“按住 %s 打开百科”覆盖到中文提示。
- AE2 GuideME 手册 119 页。
- ExtendedAE GuideME 手册 32 页。
- 车万女仆 Patchouli 手册 55 页。

第三方 Jar 已经提供的 `zh_cn` 语言键和中文手册页面不会被覆盖。服务端专用 LuckPerms、Mod 元数据、硬编码在 Java 或渲染代码中的英文，以及无法通过资源覆盖替换的字符串不属于本 Mod 的范围。

## 资源布局

- 普通语言键：`assets/<命名空间>/lang/zh_cn.json`
- Omnisearch：`assets/omnisearch/lang/zh_cn.json`
- Complementary Unbound r5.9.3 光影选项：`assets/dimensionworks_localization/iris/shaders/lang/complementary_unbound_r5_9_3_zh_cn.lang`；Iris 只从所选光影包内部读取选项语言，因此客户端 Mixin 仅对该固定版光影合并此资源，不修改光影包文件。
- GuideME 页面：`assets/<命名空间>/<指南目录>/_zh_cn/`
- Patchouli 页面：`assets/<命名空间>/patchouli_books/<书>/zh_cn/`
- `optional-namespaces.json` 列出的语言覆盖面向未随整合包分发的可选模组；模组未安装时不做源键匹配，安装后会按实际英文键进行校验。

Patchouli 页面从锁定版本的 `en_us` 页面复制结构，可见文本通过本 Mod 补充的语言键解析。车万女仆当前版本已经提供这些语言键，因此不重复翻译其正文。

## 术语规则

`AE2`、`ME`、`FE`、`RF`、`SU`、`RPM`、`mB`、`NBT`、`GUI`、`JEI`、`EMI`、`HUD` 等缩写保留原拼写，周边普通词照常翻译。例如 `ME Drive` 写作 `ME 驱动器`。Mod、人物和产品专名同样保留原拼写。

翻译必须保留源英文中的 `%s`、`%1$s`、`%%`、颜色代码、换行、Markdown 链接、`ItemLink` 标签和格式标记。需要调整参数顺序时使用显式位置参数。

初版 GuideME 译文曾采用机器翻译及术语后处理。`0.1.3` 针对原有全部语言 JSON、GuideME 页面及 Patchouli 资源进行集中审校：纠正误译、重复词、中文语序、技术术语及指南操作步骤。保留原有资源结构与页面链接；未发现问题或已有可靠简体中文的内容不作无意义改写。构建预检负责检验语言键与资源完整性，游戏内表现仍应以实际客户端为准。

## 构建

在仓库根目录使用 Java 21 执行：

```sh
./gradlew :dimensionworks-localization:build --no-daemon
```

当前本地验证产物为 `mods/dimensionworks-localization/build/libs/dimensionworks_localization-0.1.12.jar`。模块内 `assets/` 通过 `build.gradle` 的 `processResources` 映射到 Jar 内同名 `assets/` 目录；NeoForge lowcodefml 元数据和资源格式已切换到 1.21.1。

## 校验

在仓库根目录执行：

```sh
python3 scripts/check_localization.py
```

校验器扫描 DimensionWorks 本地实例的全部第三方 Jar，合并第三方原始 `zh_cn` 与本 Mod 覆盖，并检查：

- 当前锁定模组的全部缺失语言键和 206 个手册页面是否完整覆盖。
- 是否出现无源键、重复 JSON 键、占位符变化。
- 是否缺页或覆盖了第三方后来已经补齐的条目。
- 是否存在没有对应英文页面或已被第三方补齐的手册覆盖。

可选模组命名空间必须显式列入 `optional-namespaces.json`，避免拼写错误被当作有效覆盖。已安装的可选模组会检查状态效果名称与描述的源键、重复键和占位符；其他可选内容仍不纳入当前整包必需覆盖统计。

1.21.1 NeoForge 迁移按用户决定舍弃 Caves Delight、原 MekanismDelight、Sauce 与凋零风暴，已移除前三个有专属汉化文件的命名空间（caves_delight、mekanismdelight、witherstormmod）及 Sauce 可选声明，不继续分发对应语言覆盖。

`scripts/pack_hook.py` 会在打包预检时运行同一套校验；`--skip-build` 不会跳过汉化校验。

## 基线更新

本 Mod 以当前本地实例锁定的 Jar 版本为基线，不自动跟随移动版本。来源 Mod 更新后，应先运行校验器，按它报告的缺失键、过期覆盖和新增页面更新资源，再重新构建和打包。

## FTB Chunks 2001.3.8

补齐该版本新增的队伍属性默认值中文键，避免发布预检遗漏语言键。此修订对应汉化 Mod 版本 0.1.1。

## 魔法皮蛋状态效果

魔法皮蛋选择页读取 NeoForge 的全部已注册状态效果，因此不只显示整合包必需模组提供的效果。补齐当前实例中可选的 RunicLib（24 项）、Cultural Delights（2 项）和 Farmer's Respite（2 项）效果名称；同时翻译 RunicLib 与 Cultural Delights 已提供的英文效果说明。语言校验器即使将这些模组列为可选项，只要它们安装在目标实例中，也会校验其状态效果名称、说明和占位符。

## Create 包裹飞机与暮色森林（0.1.4）

补齐 Create More: Package Couriers 2.2.1 的 14 条地址示例与特殊合成说明，以及暮色森林 4.3.2508 的 30 条缺失中文键；不覆盖第三方 Jar 已提供的中文文本。

## Create: Crafted Beginning 与 Sable（0.1.6）

补齐 Create: Crafted Beginning 0.1.1 缺失的 109 条配置界面中文键，以及 Sable 2.0.6 缺失的 128 条命令、提示与设置中文键；保留 Crafted Beginning Jar 已提供的其他中文文本。

## Complementary Unbound 光影选项（0.1.7）

补齐 Complementary Unbound r5.9.3 的 927 条 Iris 光影选项中文键。译文基于 Euphoria Patches 社区语言文件，保留原译者署名与 MIT 许可；针对原版 r5.9.3 独有的 3 个键另行补译。Iris 不从普通资源包读取光影选项语言，因此通过客户端 Mixin 仅在该固定版光影加载时注入译文。

## Iris 光影加载兼容修复（0.1.8）

从 Minecraft 资源管理器读取已打包的 Complementary Unbound 译文，修复此前使用 Java 根资源路径而无法找到译文、导致 Iris 拒绝加载光影的问题。译文缺失或读取失败时仅记录错误，不再中断光影包加载。

## Iris 初始化时序修复（0.1.9）

Iris 创建光影语言表时，Minecraft 资源管理器可能尚未初始化。改为直接从汉化模组自身的归档资源读取译文，避免访问空资源管理器；读取失败仍只记录错误，不中断光影加载。

## Iris 启动时序与资源定位修复（0.1.12）

Iris 可能在 Minecraft 构造期间加载已启用的光影包，此时 NeoForge 的 `ModList` 还未建立。Mixin 改为从线程上下文类加载器读取打包译文，避开尚未建立的 `ModList`，同时避免因 Mixin 合并到 Iris 类后按 Iris 的类路径查找汉化资源。

## Sophisticated Core 创造页签（0.1.5）

补齐 Sophisticated Core 1.5.26.2457 新增的 `itemGroup.sophisticatedcore` 创造页签中文键。

## 龙之进化及 ECO AE 前置（0.1.2）

新增 Brandon's Core、Draconic Evolution、CodeChicken Lib、LDLib 的 263 个中文语言键；只覆盖第三方原本缺少翻译的文本，保留格式占位符。

## 全量汉化质量审校（0.1.3）

- 涵盖原有 58 个语言 JSON 命名空间及全部翻译键；逐类审查并修正明显机翻和错误表达。
- 审校 AE2 GuideME 119 页、Extended AE GuideME 32 页，共 151 页；核心机制、自动合成、存储、线缆、终端、子网络与生产线示例均进行重点重译。
- 检查车万女仆 Patchouli 的 55 个 JSON：它们沿用原有语言键引用，不把资源键误改为界面文字。
- 在静态核对中检查全部 GuideME 页面间 Markdown 链接路径与 JSON 解析；完整语言键、参数格式及来源 Jar 覆盖仍由 `scripts/check_localization.py` 在打包预检中验证。
