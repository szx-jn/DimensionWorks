# 魔法皮蛋效果界面

Minecraft 1.21.1 / NeoForge 21.1.267 / Java 21，自研模组 dimensionworks_magic_egg，客户端和服务端均需安装。仅负责界面、效果等级配置、确认动画与历史记录，不新增物品、配方、创造页签或第三方依赖。

## 交互流程

- 食用后打开暗色界面，以短暂淡入呈现；存在历史记录时，玩家可选择载入上次配置或从头开始。
- 效果列表中的每一项都会在列表上方打开等级弹窗，背景按游戏菜单模糊设置进行模糊处理，输入框自动获得焦点。玩家输入 1～255 级，保存后返回列表；已配置项目显示当前等级，可重新编辑或移除。
- 确认后，服务端先校验会话、效果 ID、重复项和等级并回执。客户端随后以无卡片边框的效果图标和文字逐项飞向皮蛋，并在吸收时播放有界果冻回弹；整个注入与爆裂动画不超过 1.5 秒；只有动画完成后才向服务端释放确认。
- 服务端收到有效释放后保存历史、启动 30 分钟死亡倒计时，并施加对应等级效果。持续效果持续 30 分钟；瞬时效果在爆裂释放时触发。再次食用仍立即死亡，倒计时与烟花沿用现有 KubeJS 逻辑。
- 选择列表支持效果名称/模组 ID 搜索、增益/中立/减益分类、滚动、仅看已选和清空。GUI 采用代码绘制，不增加贴图或每 tick 服务端扫描。
- 配置页使用低亮度暗色卡片、圆角筛选项和清晰的主次按钮，并为小窗口收紧布局；开关界面与页面切换使用淡入过渡，不缩放文字；注入动画按单调时钟逐帧插值，进度有界，完成后仅释放一次。
- 取消或关闭不会给予效果、启动倒计时或覆盖历史。空选择仍是有效配置，确认后启动倒计时。
- 历史记录同时保留旧 ID 列表键，并在新键中保存 ID 与等级。旧版本只含效果 ID 的历史按原有 V 级（5级）读取；新历史可跨死亡、重连、玩家替换与服务器重启继承。

## 等级语义

GUI 的“1～255级”对应 Minecraft 效果实例的 amplifier 0～254：实际传给效果实例的数值为“等级 - 1”。这遵从本功能明确的 255 级上限，不使用原版 amplifier=255 对应的 256 级。

高等级效果的具体表现取决于各效果自身的实现；数值增加并不保证所有效果都线性增强。尤其瞬时伤害、治疗和具有数值运算的效果可能出现极端结果。

## KubeJS 接口与网络时序

KubeJS 食用事件继续调用：
 
    const $DWMagicEggSelection = Java.loadClass('dev.szx.dimensionworks.magicegg.MagicEggSelection')
    $DWMagicEggSelection.open(player, player.persistentData)

open(ServerPlayer, CompoundTag countdownData) 必须在服务端线程调用；只应从魔法皮蛋食用事件调用。第二个参数必须是原食用事件的 KubeJS persistentData，它与 NeoForge 的 getPersistentData() 不同。服务端仅在客户端动画完成、收到有效释放包后写入原有 dw_magic_century_egg_pending 与 dw_magic_century_egg_deadline。持续时间常量为 MagicEggSelection.DURATION_TICKS = 36000（30 分钟）。

网络协议提升为 3，拆分为打开配置、提交待注入配置、服务端确认、动画完成释放和取消五类消息。服务端在准备阶段校验客户端所选 ID 是否属于该次注册表目录、等级是否处于 1～255、是否存在重复效果；未收到有效释放前不保存历史、不施加效果、不启动倒计时。每个会话仅能准备和释放一次，退出、玩家替换或服务端停止时清理会话。

## 开发验证

使用 Java 21，在仓库根目录执行：

    ./gradlew :dimensionworks-magic-egg:build :dimensionworks-magic-egg:runGameTestServer --no-daemon
    python3 -m unittest scripts.tests.test_magic_century_egg
    python3 scripts/check_architecture.py

JUnit 覆盖等级范围、无效 ID、重复项、准备/释放时序、空配置、跨会话授权、历史 NBT 迁移，以及注入动画单次完成、进度限幅和中途取消。NeoForge GameTest 覆盖最高/最低等级的效果应用、动画释放前不施加效果、死亡倒计时、网络集合上限和管理员恢复。构建与测试通过不等于已在实际 Minecraft 客户端验证转场手感、GUI 缩放或 KubeJS 食用事件。
