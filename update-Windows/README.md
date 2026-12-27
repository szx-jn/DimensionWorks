# Go 跨平台更新器

本目录包含 DimensionWorks 客户端与服务端的统一 Go 更新器。目录名沿用历史命名；同一份源码可构建为 Windows、Linux 与 macOS 原生程序。正式发布的 Windows amd64/macOS arm64 客户端，以及 Windows amd64/Linux amd64/macOS arm64 服务端共五个更新器，全部为内嵌 aria2c 的单文件程序。文件下载仅使用 aria2c，不自动切换 Go 下载器；发行信息查询仍使用 Go HTTP 客户端。下载不需要额外安装 aria2、curl、wget 或 Python；自定义 `.jar` 启动器需要 Java。

## 本地测试

只读取第二版更新清单，拒绝将旧平台实例作为更新的起点或目标。`0.4.0` 之前的实例需另建新环境。

~~~sh
go test ./...
# 按下方步骤准备 aria2-runtime 后，验证内置引擎与竞态
go test -tags bundled_aria2 ./...
go test -race -tags bundled_aria2 ./...
# 按需在当前代理/TUN 环境验证 GitHub 下载，不允许镜像回退
DIMENSIONWORKS_TEST_GITHUB=1 go test -tags bundled_aria2 -run '^TestAria2EnvironmentGitHubDownload$' ./...
~~~

## 交叉编译

在本目录执行，示例以 Linux/macOS shell 为例：

~~~sh
mkdir -p ../dist
python3 ../scripts/prepare_aria2.py
for target in "windows amd64" "linux amd64" "darwin arm64"; do
  read -r goos goarch <<EOF
$target
EOF
  case "$goos" in
    windows) platform=windows; extension=.exe ;;
    linux) platform=linux; extension= ;;
    darwin) platform=macos; extension= ;;
  esac
  kinds="client server"
  [ "$goos" = linux ] && kinds="server"
  for kind in $kinds; do
    GOOS="$goos" GOARCH="$goarch" CGO_ENABLED=0 go build -tags bundled_aria2 \
      -trimpath -ldflags="-s -w -X main.defaultKind=$kind" \
      -o "../dist/update-dimensionworks-$kind-$platform-$goarch$extension" .
  done
done
~~~

正式发布由 .github/workflows/release-pack.yml 构建并发布所有目标；.github/workflows/windows-updater-ci.yml 负责单元测试、跨平台交叉编译和 Windows 环境冒烟测试。

## 发布资产与使用

- Windows amd64：update-dimensionworks-{client,server}-windows-amd64.exe
- Linux amd64：update-dimensionworks-server-linux-amd64（仅服务端）
- macOS Apple Silicon（arm64）：update-dimensionworks-{client,server}-macos-arm64

每个平台只需下载对应的一个更新器放到实例根目录，无需再下载或摆放 `aria2c`。正式发行只提供上述五个更新器，不再提供额外引擎文件或重复命名的更新器。运行时先校验内嵌引擎 SHA-256，再释放到更新器目录内的进程私有目录，授予 0700 权限，并执行限时版本检查。目录不可写或禁止执行时依次尝试当前目录、用户缓存目录和系统临时目录；失败的释放立即清理，成功的引擎在正常退出时清理。内嵌版本优先，未经固定摘要校验的外置文件不会执行。Windows/macOS 同样内嵌各自平台引擎，不需要额外组件。不带 `bundled_aria2` 的开发构建缺少引擎时会解释原因并停止文件下载。

Linux 示例：

~~~sh
chmod +x /opt/mc/update-dimensionworks-server-linux-amd64
/opt/mc/update-dimensionworks-server-linux-amd64
~~~

Linux/macOS 下载后如更新器没有可执行权限，先赋予更新器执行权限。更新器会对 aria2 文件做 SHA-256 校验，再授予本地执行权限。更新器会检查实例标记并要求确认游戏、启动器或服务端已退出。不支持的系统架构不会发布对应更新器。

不带参数时更新到 GitHub Latest Release，也可使用 --release vX.Y.Z、--package <本地完整包路径>、--url <完整包 URL> 或 --help。

每次运行在恢复未完成事务后，仅从更新器所在游戏根目录的 `VERSION` 读取当前安装版本；有无签名状态都使用同一读取入口。当前版本显示、降级判断、增量基线和成功结果均以这个文件为准，`state.tsv`、更新清单、`modrinth.index.json`、模组与启动器版本名均不提供本地版本。文件必须是 UTF-8 编码、最多 64 字节的普通文件，支持开头的 UTF-8 BOM、首尾空格/制表符和 LF/CRLF；内容严格为 `x.x.x`，禁止前缀、前导零和后缀，每段最大 `2147483647`。缺失、不可读或非法时报告实际路径并中止，不猜测版本、不回退为 `0.0.0`；文件明确写入 `0.0.0` 时才使用该值。

自动更新读取当前版本与目标版本之间的发布清单，沿 `base` 关系统计增量包数量和大小，与目标完整包比较后选择传输总量较小的方案。签名状态仅保存受管理文件及摘要，用于文件筛选、备份和删除保护；首次运行且尚无状态文件时扫描实际文件摘要，并跳过无可信基线的文件删除。已有 `state.tsv` 缺少 HMAC 签名时直接报错，不读取未签名旧格式。历史 TSV 只读取根目录 `VERSION` 与目标之间的必要清单，找到基线后停止。同版本修复、降级或增量链越过已安装版本时使用完整包。版本链不完整、增量包缺失或校验失败时改用完整包。跨版本增量按顺序叠加暂存，完成后统一校验目标文件摘要；中间版本文件不提前按最终摘要校验。用过的增量 ZIP 与分段缓存在应用前清理，整个事务结束后删除临时目录。

对 GitHub 正式发行版本，更新器优先查找相同版本的 BBSMC 资产：客户端 `.mrpack`、客户端/服务端更新清单和服务端增量 ZIP。BBSMC 项目与发行标签由 GitHub Release 确认，BBSMC 文件需匹配准确版本和文件名，并验证 HTTPS CDN 主机、文件大小及 SHA-512。只有 BBSMC 上特殊封装的 TSV 清单 ZIP 会解压，且只接受内部唯一的同名 TSV；GitHub 的 TSV 始终原样下载解析。BBSMC 资产缺失、请求失败或校验不通过时，回退 GitHub Release 与现有 GitHub 镜像站。服务端完整 ZIP 未同步到 BBSMC，仍走 GitHub/镜像站。手动 `--url` 与本地 `--package` 继续遵循显式指定来源。

应用文件前重新核对根目录 `VERSION`，期间版本变化则中止并要求重新运行。新 `VERSION` 在与更新文件、签名状态相同的可回滚事务中最后写入，完成后从根目录重新读取并报告版本；下载、校验或应用失败不会提前标记为目标版本。完整约束见 [`root-version-authority.md`](../docs/design/root-version-authority.md)。

客户端更新先获取完整 `.mrpack`，解析 `modrinth.index.json`，逐项核对客户端文件路径、SHA-512 与独立更新清单中的首选下载地址，并保留索引中的下载候选。仅处理现有实例缺少或需要更新的文件。对 Modrinth CDN（`cdn.modrinth.com`）和 CurseForge CDN（`edge.forgecdn.net`）文件，更新器先将原 URL 的主机替换为 `mod.mcimirror.top`，保留路径和查询参数并优先从 MCIM 下载；镜像失败后再尝试原始官方 URL。Modrinth API 与 CurseForge API 分别按官方规则映射到 `/modrinth` 和 `/curseforge` 路径。`mediafilez.forgecdn.net` 按 MCIM 官方指南保持原地址，不做域名替换。其他来源按 MRPack 候选顺序直接下载。只有所有直接下载候选均失败、该文件的全部候选来源都属于 CurseForge，且失败不是本机引擎/磁盘故障时，才把这些失败文件组成差量 MRPack 交给启动器；存在 Modrinth、GitHub 等其他来源候选的文件不会被提前交给启动器。

需要启动器时，更新器仅把本次需更新的受限来源文件写入差量 MRPack，保留目标包的 Minecraft/加载器依赖，不包含配置 overrides。Windows 从注册表、macOS 从 LaunchServices 发现 HMCL、Prism Launcher，以及仅 Windows 支持的 PCL。菜单始终在已发现启动器后追加“自定义启动器”（序号为结果数量 + 1），没有结果时自定义为 1，0 取消。自定义时拖入一个启动器文件并按回车；Windows 支持 `.lnk`、`.exe`、`.jar`，解析快捷方式的目标、参数及工作目录；macOS 支持 `.app`、`.jar` 和可执行文件，兼容拖入路径的引号、空格转义及本机 file URI。`.jar` 使用系统 Java 启动，需安装 Java。Prism 通过 `--import` 请求导入；HMCL/PCL 启动后提示从界面选择差量包。Windows 启动启动器后，通过 OLE IDataObject/IDropSource 与 DoDragDrop 将本次差量 MRPack 作为 CF_HDROP 文件直接投递到启动器主窗口；启动器窗口通过进程 PID 定位并将投递点放在窗口中心，不依赖注册表发现结果，也不区分 HMCL、PCL、Prism 或自定义启动器。macOS 仍通过 Finder 选中差量 MRPack，由用户拖入启动器。启动器导入完成后，用户输入或拖入本次新建临时实例的游戏目录，支持终端添加的单/双引号及空格转义，更新器仅复制所需文件并核对 SHA-512，再交给原有事务流程应用。临时实例可以仅包含 shaderpacks、resourcepacks 或 datapacks。

更新成功后会再次显示临时实例的完整路径，只有用户明确输入 DELETE 才会删除；取消或无法读取确认时保留目录。任一步更新失败也会保留临时实例，便于重新运行。配置和其他 overrides 仍由更新器暂存、校验并应用。差量 MRPack 是标准整合包格式，启动器是否复用已缓存的 Minecraft/Forge 组件取决于启动器；Linux 不提供客户端启动器发现或导入，客户端更新请求会在访问实例前被拒绝。服务端仍使用原有 ZIP/增量包更新流程。

aria2 下载直接发起 GET，不再强制先执行 5 秒超时的 HEAD 预检；不支持 HEAD 或 HEAD 很慢的来源仍可正常下载。RPC 模式根据终态确认完成，再回收引擎进程，避免下载完成后一直等待进程退出。远程大小限制在下载进度和落盘文件中核对，最终仍校验发布清单摘要。

aria2c 使用 Motrix 同源的 aria2 1.36.0 引擎：每个文件最多 16 个连接/分段、最小分段 1 MiB。Linux 更新器始终使用引擎异步 DNS，避免已证实的系统解析器段错误；Windows 与 macOS 按目标主机自动选择 DNS，本机、局域网及企业保留域名使用系统解析器，普通远程主机使用引擎异步 DNS。该判断不按 GitHub 域名硬编码；异步 DNS 在运行时读取电脑配置的 DNS，并遵循系统路由或 TUN。代理按 Go HTTP 客户端的规则选择。明确的分段、续传、HTTP 兼容性错误或连接提前结束（EOF）使用同一内嵌引擎单连接重试一次；连接被拒绝、网络超时、DNS、证书和未分类错误直接进入来源切换。每个来源按实际新增进度计算剩余时间，一旦估算超过 1 小时就取消并换源；短暂停顿无法计算 ETA，交由引擎的 60 秒传输空闲超时处理，不再把 5 秒停顿误报为剩余超过 1 小时。大小或进度未知时不会猜测 ETA，仍受连接和传输超时限制。各次尝试重新下载当前文件，避免复用没有可信控制文件的部分内容。

引擎释放、启动、RPC 和下载任务分别报告错误原因与处理建议，保留经过 URL、令牌和终端控制字符清理的有限原始信息。错误会说明 DNS、连接超时、HTTP、认证、证书、磁盘空间、写入权限、架构和系统依赖等原因；发行 API 错误不会归为 aria2 引擎失败。本地引擎或磁盘错误会停止下载，避免重复尝试无法解决本地问题的镜像。RPC 启动期间监视进程退出，保留退出输出；RPC 连续异常超过 5 秒回收进程，避免卡死。终端进度从 aria2 的 `completedLength`/`totalLength` 状态读取，RPC 仅绑定本机回环地址，并使用每次下载随机生成的令牌。下载大小和最终摘要仍由更新器验证。发布资产同时包含 GPL 许可证和第三方源码包，版权信息见 [`third_party/aria2/NOTICE.md`](third_party/aria2/NOTICE.md)。

下载任务的网络或 HTTP 错误显示为“下载来源失败”，与引擎释放、启动和本机 RPC 故障区分。连接被拒绝会提示检查域名解析、网络及代理，不再作为未知错误进行单连接重试。关闭 aria2 自带控制台进度，并从原始诊断中移除重复的零字节进度行，保留错误码和真实原因。

已在 FlClash TUN 环境复现 macOS 异常：系统解析器将 `github.com` 返回为 `127.0.0.1`，请求因此进入本机回环并报连接被拒绝；同一引擎按上述远程主机规则启用异步 DNS 后，真实 GitHub 清单下载成功。该方式不固定 IP、不关闭证书校验。TUN 模式由系统路由接管流量，无需更新器显式设置 HTTP 代理。显式代理目前读取 `HTTP_PROXY`、`HTTPS_PROXY` 与 `NO_PROXY` 环境变量；环境变量为空不代表 TUN 未开启。

## 安全与数据保护

更新器校验更新清单、相对路径与文件摘要，拒绝压缩包路径穿越、符号链接、重复或大小写冲突路径，并在写入前暂存和备份文件；应用失败时尝试回滚。aria2c 负责分段下载与 HTTP 兼容处理，下载体不启用 gzip；更新器根据 RPC 进度和落盘大小执行上限检查，并在应用前校验发布清单摘要。连接超时为 10 秒，传输空闲超时为 60 秒，每次引擎尝试最多重试 3 次；每个来源另有 ETA 超一小时切源规则。RPC 连续故障和用户跳过都会取消并回收引擎。下载期间使用统一进度面板汇总并发任务，显示总体进度、已下载/总大小、速度、预计剩余时间、活跃下载数与当前文件；换源和单连接重试会重置尝试计数。替换文件时使用同目录随机临时文件，并在 macOS/Linux 上保留归档文件的可执行权限。

客户端存档与服务端运行数据遵循清单中的保留规则。跨平台构建与自动化测试不能完全替代真实实例验证；发布前仍应检查各平台的实际更新、失败回滚、权限与日志行为。

客户端的 FancyMenu 布局、资源、屏幕配置和 Drippy Loading Screen 设置由仓库维护。客户端打包时不会从临时实例导入另一套布局。使用新版客户端更新器升级或修复时，即使发布版本之间的布局没有变化，也会恢复清单中被本地修改的布局文件，并先备份旧文件。该规则不清理玩家另外添加的布局文件，也不作用于服务端。

## 安全与恢复策略

- 更新前会校验待删除文件的旧版本摘要；检测到本地修改时跳过自动删除。
- 覆盖已被本地修改的受管理文件前，会将原文件复制到 `.dimensionworks-update/user-backups-*`，备份不会随本次更新临时目录清理。
- 下载、更新清单和 ZIP 展开均有资源上限，避免异常响应耗尽磁盘或内存。
- 分段探测必须返回严格匹配的单字节 `Content-Range`。
- 下载采用按预期数据量调整的空闲超时，并设置较宽松的单次尝试总时限；慢速但持续有数据的连接不会因为固定短时限被过早中断。
- 下载前会估算备份、远程文件和更新包的空间需求；解压前再按 ZIP 实际声明的展开大小复核可用空间，并保留额外安全余量。
- 文件替换使用操作系统的替换原语，避免先删除旧目标文件再重命名造成的空窗期。
- 正式替换前会将逐文件操作写入并同步到事务日志；下次启动时会先恢复未完成的事务，再开始新更新。
- 检测到已有更新锁时，会询问用户：输入 Y 清理旧锁并继续，输入 N 或其他内容取消；更新器不检查 PID 或进程状态；确认流程由操作系统文件锁串行化，避免两个更新器同时清理同一把锁。锁确认与普通提示统一由同一个控制台输入线程读取，避免输入 Y 后被另一个读取者抢走而卡住。新锁带有随机所有者标识，旧进程退出时不会误删后来创建的新锁。
- HTTP 清单与发行信息读取有独立大小上限；下载体在写入时执行大小限制，ZIP 展开同时校验实际展开长度，避免仅依赖 ZIP 头部声明。
- 本地状态清单使用 HMAC-SHA256 签名。已有 `state.tsv` 缺少签名或校验失败时拒绝更新。签名密钥保存在 `.dimensionworks-update/state.key`，请与实例备份一起保留。该机制用于发现状态文件单独损坏或被修改；无法防御拥有相同账户权限、同时替换状态文件和密钥的本机攻击者。
- aria2c 每次尝试重新下载当前文件，不复用缺少可信控制状态的部分内容；所有文件仍需通过发布清单摘要校验。
- 默认拒绝版本降级；确需降级时显式使用 `--allow-downgrade`。

Windows 下载保持 HTTPS 证书校验开启。更新器通过系统 Windows PowerShell 导出本机及当前用户受信任根证书到临时 PEM，传给内嵌 aria2；下载结束后删除。不将中间证书提升为信任根，导出失败明确报错。用于解决 OpenSSL 无法直接读取 Windows 证书库的问题，尚未进行 Windows 实机验证。

跨平台证书策略：macOS 固定引擎使用 Apple Security/钥匙串，由系统验证证书链及主机名，不传不受支持的 PEM 参数。Linux OpenSSL 引擎显式读取 Debian/Ubuntu、RHEL/Fedora、SUSE、Alpine 常见系统 CA 文件，可使用绝对路径 SSL_CERT_FILE；证书缺失或无效明确报错，建议安装 ca-certificates。三个平台始终保持 --check-certificate=true；发行 API 的 Go HTTP 客户端同样保持系统证书及主机名校验。上述结论来自源码及二进制静态审查，不代表所有玩家环境均已实机验证。

## 移除过时入口

文件传输只保留内嵌 aria2 引擎；删除未被生产调用的 Go 顺序续传、HTTP Range 分段下载、相关缓存和测试。发行 API 查询继续使用 Go HTTP 客户端。备份接口明确接收是否属于首次安装的参数；当前签名状态、下载校验、镜像切换和文件事务回滚继续生效。
