# NullBot Renewal

NullBot 是用 Java 25 和 Spring Boot 4 构建的聊天机器人。可以接入 OneBot 11 或 QQ 官方机器人，也可以直接在终端里运行，试用指令、插件和 Web 控制台。

[快速开始](#快速开始) · [部署指南](docs/DEPLOY.md) · [插件开发](docs/PLUGIN.md) · [变更记录](CHANGELOG.md)

## 核心功能

- **指令与群管理**　支持别名、关键词、多轮输入、分级权限、限速和按会话禁用指令。可设置入退群通知、防撤回和成员禁言。
- **消息与收藏**　查看聊天记录和附件，收藏、检索或随机发送图片、音频、视频和语录。
- **AI 对话**　接入兼容 OpenAI Chat Completions 的模型，按会话设置提示词、推理强度、注入防护和记忆。可调用内置与插件工具。
- **图片卡片**　用 JTE 模板生成 SVG，再由 JairoSVG 渲染成 PNG。内置帮助、用量和系统信息卡片。
- **控制台**　管理角色、配置、插件和文件，收发消息、清理记忆、查看实时日志，按日查看指令和 AI 用量，按触发来源分析 AI 调用。

## 项目架构

| 模块 | 职责 |
| --- | --- |
| [spi](spi/) | 定义事件、消息以及 `BotClient`、`BotServer` 等协议接口 |
| [api](api/) | 基于 `spi` 提供插件入口、指令、模型、工具、渲染和业务操作契约 |
| [core](core/) | 处理事件，执行业务逻辑，提供持久化、存储和渲染等基础能力 |
| [console](console/) | 基于 `core` 提供管理接口、鉴权和前端页面 |
| [adapters](adapters/) | 基于 `spi` 实现 Shiro、QQ 和 stdin 三种适配器 |
| [launcher](launcher/) | 将 `core`、`console` 和选定的一个适配器组装成可执行 JAR |
| [plugins](plugins/) | 依赖宿主提供的 `api`，每个插件单独打包，在运行时加载 |

## 快速开始

准备 **JDK 25**，在仓库根目录使用 Maven Wrapper 构建 stdin 启动器。首次构建需要下载依赖。这个示例使用本地 SQLite，无需 QQ 账号或模型密钥。

**PowerShell**

```powershell
.\mvnw.cmd -P adapter-stdin package
Set-Location workspace
java -jar ../launcher/target/stdin-launcher.jar --server.address=127.0.0.1
```

**Linux / macOS**

```sh
sh mvnw -P adapter-stdin package
cd workspace
java -jar ../launcher/target/stdin-launcher.jar --server.address=127.0.0.1
```

1. 启动完成后，在同一个终端输入 `msg g #Help`。首次登记群 `100` 和用户 `2` 时，指令默认关闭，机器人不会回复。
2. 打开启动日志里的 `Console UI` 链接，在「角色 → 群组」为群 `100` 勾选「指令」并保存。**链接含访问令牌，请勿分享或截图公开。**
3. 输入 `msg g #Echo ping`，日志出现 `Send group message to 100: ping` 即表示群消息已跑通。间隔一秒再输入 `msg g #Hello` 检查示例插件。按 `Ctrl+C` 停止应用。

## 配置说明

默认使用 `prod` 配置。需要固定端口或改动存储位置时，参考 [application.yaml.template](application.yaml.template) 在运行目录创建 `application-prod.yaml`。

| 部署项 | 默认值 | 作用 |
| --- | --- | --- |
| `nullbot.port` | `0` | 由系统分配 HTTP 端口 |
| `nullbot.console.token` | 空 | 启动时生成访问令牌 |
| `nullbot.db.sqlite.path` | `./data/sqlite.db` | 自动初始化 SQLite 数据库 |
| `nullbot.file.root` | `./files` | 保存收藏文件和聊天附件 |
| `nullbot.plugin.dir` | `./plugins` | 加载插件 JAR，存放各插件的数据 |

相对路径以 **Java 进程的工作目录** 为准。上面的示例从 `workspace/` 启动，正好使用 Maven 复制到 `workspace/plugins/` 的插件。指令前缀、默认语言和 AI 参数保存在数据库，可在控制台的「配置」页调整。

## 适配器

Maven 每次只选一个适配器。三个启动器都生成在 `launcher/target/` 下。

| 适配器 | 构建参数 | 产物 | 用途 |
| --- | --- | --- | --- |
| Shiro | 默认 | `shiro-launcher.jar` | 通过 WebSocket 接入 OneBot 11 |
| QQ | `-P adapter-qq` | `qq-launcher.jar` | 连接 QQ 官方网关，处理群聊与 C2C 私聊 |
| stdin | `-P adapter-stdin` | `stdin-launcher.jar` | 在终端模拟消息、戳一戳、撤回和入退群事件 |

## 指令与权限

默认前缀是 `#`，指令名忽略大小写。在群里发送 `#Help` 或 `#帮助` 查看指令卡片，`#Help -p=hello` 查看指定插件。将 `-H` 或 `--help` 放在首个参数位置可查看群聊指令详情，例如 `#Echo -H`。私聊使用 `#Help` 查看文字帮助。

| 会话 | 最低等级 | 指令 | 用途 |
| --- | --- | --- | --- |
| 群聊、私聊 | `RESTRICTED` | `#Help` | 查看帮助 |
| 群聊、私聊 | `NORMAL` | `#Echo`、`#Info`、`#Usage` | 回显文本、查看系统信息和个人指令用量 |
| 群聊 | `RESTRICTED` | `#Quote`、`#Image`、`#Video`、`#Audio` | 随机发送语录、图片、视频或音频 |
| 群聊 | `NORMAL` | `#Save`、`#Get` | 保存或查询收藏 |
| 群聊 | `MANAGER` | `#Delete`、`#History`、`#Recall`、`#Mute`、`#Setting` | 删除收藏、管理历史、撤回、禁言和设置群功能 |
| 群聊 | `ADMIN` | `#Config` | 查看和修改全局配置 |
| 私聊 | `NORMAL` | `#Prompt` | 查看和修改个人 AI 提示词 |

新群和新用户默认均为 `NORMAL`，指令和 AI 对话默认关闭。发送已注册的指令或触发 AI 对话后，可在「角色」页调整权限和开关。手动执行群指令时，群和用户都要达到最低等级。关闭群指令也会停用 `#Setting` 和关键词指令，需从控制台重新开启。被设为 `BANNED` 的群或用户的事件会被忽略。

「移除登记」会清除该用户或群的权限和封禁，保留设置、规则、历史、记忆、收藏和用量。重新登记后权限和开关恢复默认值，开启功能前请先核对保留的规则。

- **收藏**　引用一条消息发送 `#Save`，按视频、图片、音频、语录的顺序识别。用 `#Get img 12` 取回图片，用 `#Delete quot 8` 删除语录。类型可选 `img`、`vid`、`aud`、`quot`。
- **管理**　用 `#History` 翻阅本群历史，引用消息发送 `#Recall` 撤回。`#Mute <用户ID> 10` 禁言十分钟，时长填 `0` 解除。实际操作受协议和机器人权限限制。
- **禁用**　在群里用指令设置或解除禁用时，群和操作者都要达到目标指令的最低等级，操作者还须达到 `MANAGER`。`#Guess -B --temp=30m` 在全群禁用猜图半小时，`#Guess -U` 解除。用 `--user=<用户ID>` 或提及一人可限定成员，解除时指定同一人。成员规则解除或到期后，整群规则仍生效。私聊规则独立，需 `ADMIN` 并用 `--user` 指定用户。
- **禁用时长**　支持 `m`、`h`、`d`，省略时长表示永久禁用。重新设置临时规则会从当前时间起算。要将永久禁用改为临时禁用，请先解除原规则。
- **关键词**　群消息包含关键词时触发预设指令。匹配区分大小写，命中多条规则时按 ID 升序尝试执行。关键词、指令主名和每个别名各限 128 个 UTF-16 代码单元。关键词触发会跳过常规指令等级检查，仍受群指令开关、禁用规则和限速约束。只绑定允许群成员执行的操作。

## AI 对话

1. 在「配置」页填写 `ai_provider_api_url`、`ai_provider_api_key` 和 `ai_provider_model`。地址可填服务商的 API 基址或完整的 `/chat/completions` 地址。避免在聊天中输入密钥。
2. 在「角色」页为对应的群或用户开启 AI 对话。群聊中 @机器人、发送私聊消息或戳一戳机器人即可触发。带指令前缀的消息走指令流程。群内还可开启按概率触发的自动聊天。
3. 开启群指令后，群和操作者均达到 `MANAGER` 才能用 `#Setting -a prompt <文本>` 设置群提示词。开启私聊指令后，使用 `#Prompt -v` 查看、`#Prompt -s <文本>` 设置、`#Prompt -r` 重置。设置和重置个人提示词都会清空该私聊的聊天历史。

**记忆与历史**　消息窗口默认长度为 64 条。情景记忆把已读历史压缩成滚动摘要。启用长期记忆后，AI 可通过 `memory` 工具查询、新增、按编号修正或删除当前会话的事实。两类记忆按会话独立开关，默认关闭。清空历史会一并清理聊天附件，保留记忆和收藏。需要清理记忆时，在「记忆」页单独操作。

**工具与权限**　`read` 可获取聊天附件 ID，`view` 可查看附件或收藏文件，`search` 搜索收藏。还有 `send`、`help`、`web`、`mute`、`recall` 等工具。工具调用独立于指令权限、禁用规则和指令统计。例如，禁用 `#Zincoid` 后，AI 仍可能调用图库的 `zincoid` 工具发图。群 AI 受群限速控制。

**用量统计**　「概览」页按自然日统计。一次对话或一次摘要压缩各计一次，同轮多次模型请求的词元合并计算。压缩计入总量、趋势、来源和相应群的用量，不计入活跃用户数或用户排行。

## 插件扩展

随仓库提供的九个插件共注册 15 条群聊指令。点击插件名可查看参数、配置和资源要求。

| 插件 | 指令 | 功能 |
| --- | --- | --- |
| [hello](plugins/plugin-hello/README.md) | `#Hello` | 双语指令、字体加载、图片卡片和 AI 工具示例 |
| [gallery](plugins/plugin-gallery/README.md) | `#Anime`、`#Zincoid` | 随机发送图库图片 |
| [game](plugins/plugin-game/README.md) | `#Wife`、`#Guess`、`#Quiz` | 每日抽取、猜图和问答 |
| [gd](plugins/plugin-gd/README.md) | `#GD`、`#GDDL` | Geometry Dash 关卡查询与 B20 |
| [pubg](plugins/plugin-pubg/README.md) | `#PUBG` | PUBG 地图 |
| [query](plugins/plugin-query/README.md) | `#AA`、`#PRTS`、`#Trace` | 模型排行、PRTS 查询和图片溯源 |
| [say](plugins/plugin-say/README.md) | `#Say` | 生成语录卡片 |
| [sb6657](plugins/plugin-sb6657/README.md) | `#SB6657` | 随机发送玩机器烂梗 |
| [symmetry](plugins/plugin-symmetry/README.md) | `#Symmetry` | 制作对称图片 |

在「插件」页可上传、启停、重载和删除插件，编辑插件配置或管理数据文件。插件与宿主运行在同一 JVM，只加载可信来源的 JAR。

## 文档导航

- [部署指南](docs/DEPLOY.md)涵盖启动参数、协议接入、数据库、控制台和日常维护。
- [插件开发指南](docs/PLUGIN.md)从 [plugin-hello](plugins/plugin-hello/) 讲解 `com.zincoid.nullbot.api.Plugin` 和打包方式。
- [协作指南](AGENTS.md)说明模块边界、编码规范、验证命令和提交要求。
- [变更记录](CHANGELOG.md)按版本整理项目变化。

## 许可

除另有说明外，项目采用 [MIT 许可](LICENSE)，版权归 Zincoid 所有。

- `adapter-shiro` 依赖 `com.mikuac:shiro`。该模块和包含它的 `shiro-launcher.jar` 分发产物整体受 [AGPL-3.0](adapters/adapter-shiro/LICENSE) 约束。分发时请一并提供许可证和对应源码。
- [JetBrains Maple Mono NF](core/src/main/resources/fonts/JetBrainsMapleMono-OFL.txt)、[Noto Emoji](core/src/main/resources/fonts/NotoEmoji-OFL.txt)、[Anton](plugins/plugin-hello/src/main/resources/fonts/Anton-OFL.txt) 与 [Noto Serif CJK SC](plugins/plugin-say/src/main/resources/fonts/NotoSerifCJKsc-OFL.txt) 各自遵循随附的 OFL。
