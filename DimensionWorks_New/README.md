# 维度工序 · DimensionWorks 六分钟宣传片

这是一个全新制作的 Remotion 工程，成片为 1920×1080、30 fps、10,800 帧，时长 6:00。全片分成十二章，每章三十秒。画面由 React Three Fiber 搭建并以 Remotion 帧时间驱动，使用原创的方块地形、齿轮、设备、门户、输送线和跨维度场景；没有使用旧 Remotion 工程或参考视频素材。

剧情围绕整合包当前的工业主线展开：资源循环、机械动力与通用机械产线、转速与工业额度、应用能源网络、熔融金属结晶、洞穴内容开放状态、玩家包裹发运和齿轮之心成长。渊海洞穴工厂标为已开放，其余洞穴高级工厂明确标注为开发预览。场景使用当前 NeoForge 1.21.1 Minecraft、Create、Mekanism、AE2 与自研模组资源中的方块贴图，在 Remotion 的 Three.js 场景中按方块网格搭建矿脉、农田、齿轮动力段、机器产线、AE2 机房、洞穴工厂、跨维度岛屿和包裹发运站；运送物资沿传送带移动。它是用真实游戏方块构成的 3D 宣传演绎，不冒充游戏实录。

中文配音使用本地运行的 CosyVoice-300M-SFT「中文女」音色，不需要付费 TTS API。脚本把每句单独合成为 WAV，根据实际波形长度生成字幕起止时间和 SRT；MP4 内嵌字幕与旁白共用同一时间线。配乐由 `scripts/generate_music.py` 固定种子合成，时长正好六分钟。

`public/assets/block-atlas/` 由 `scripts/prepare_block_assets.py` 从本机 Minecraft 资源、目标版本 Create/Mekanism/AE2 JAR 和自研模组贴图目录提取，目录已列入 `.gitignore`。脚本检查 vanilla 关键方块贴图齐全，并写出本机资源来源索引。Poly Haven 的 `metal_plate` 贴图仅用于 3D 设备材质辅助，包含漫反射、法线和粗糙度图，采用 CC0 许可；`ATTRIBUTION.txt` 和 `sources.json` 保留其来源与校验信息。方块结构和动画由本工程代码搭建。

## 工程预览和导出

```sh
npm ci
npm run studio
```

Remotion Studio 中打开 `DimensionWorksPromo` 可预览整片；`Chapter-Previews` 文件夹里有十二个单章 3D 预览。

完整生成画面素材、旁白和导出需要 macOS、目标资源 JAR、Python 3.10、`uv`、Git 和 FFmpeg。`scripts/prepare_block_assets.py` 默认读取仓库的 NeoForge Minecraft 资源、Gradle 缓存中的 Create/Mekanism/AE2 资源；也可以用 `--minecraft-jar`、`--create-jar`、`--mekanism-jar` 和 `--ae2-jar` 指定路径。首次安装语音环境：

```sh
uv python install 3.10
uv venv --python 3.10 .venv-tts
git clone --depth 1 --recurse-submodules https://github.com/FunAudioLLM/CosyVoice.git .tools/CosyVoice
uv pip install --default-index https://pypi.org/simple --index-strategy unsafe-best-match --no-build-isolation --python .venv-tts/bin/python -r requirements-tts-macos.txt
```

之后运行 `npm run render`。首次合成会把 CosyVoice 模型下载到 `~/Library/Caches/dimensionworks-promo/`；模型本身不放入工程压缩包。TTS 脚本、旁白文本、生成时间线、字幕 SRT、原始配乐和成片均保留在项目中。

## 章节时间线

| 时间 | 章节 |
| --- | --- |
| 00:00–00:30 | 一个世界，许多生产现场 |
| 00:30–01:00 | 资源进入生产 |
| 01:00–01:30 | 动力连接工序 |
| 01:30–02:00 | 把产线组织起来 |
| 02:00–02:30 | 转速有边界，规模有选择 |
| 02:30–03:00 | 物流让系统可读 |
| 03:00–03:30 | 材料也会变化 |
| 03:30–04:00 | 洞穴生态持续生长 |
| 04:00–04:30 | 维度不是一次性目的地 |
| 04:30–05:00 | 打包、选址、发运 |
| 05:00–05:30 | 让产线随成长扩展 |
| 05:30–06:00 | 把世界接入同一套工序 |
