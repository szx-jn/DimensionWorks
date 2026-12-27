# Config

存放整合包配置文件。

`ftbquests/quests/` 存放随包发布的[三万年后的交接班](../docs/gameplay/shift-log.md)。21 章分主线、外勤、特别委托与附录，玩家文本集中在 `lang/zh_cn.snbt` 和 `lang/en_us.snbt`。

章节与分组使用 JSON 兼容的 SNBT。ID 为十六位大写十六进制正有符号 long。调整任务时同步维护依赖、跨章链接、翻译和进度条件。`chapters/6A7C41E0D9B58F73.snbt` 指引六域留种和回收，退信、矿场、供料和精炼为独立委托。更新旧世界前备份世界与任务配置，游戏曾随机重排的越界 ID 无法按原值恢复。

不要提交服务器运行时日志、世界数据或本地私有配置。
