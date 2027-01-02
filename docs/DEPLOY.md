# 部署 NullBot

[项目首页](../README.md) · [构建与启动](#构建与启动) · [部署配置](#部署配置) · [数据库](#数据库) · [协议接入](#协议接入) · [控制台](#控制台) · [运行维护](#运行维护) · [常见问题](#常见问题)

## 构建与启动

准备 JDK 25，确认 `java -version` 和 `javac -version` 都指向该版本。首次构建需要联网下载 Maven 和依赖。服务器应提供可用的字体环境，精简 Linux 镜像建议安装字体配置库和中文字体。

### 选择启动器

在仓库根目录选择一行执行。启动器生成在 `launcher/target/`，随仓库提供的九个插件会单独复制到 `workspace/plugins/`。

| 用途 | Linux / macOS | PowerShell | 启动器 |
| --- | --- | --- | --- |
| OneBot 11 | `sh mvnw package` | `.\mvnw.cmd package` | `shiro-launcher.jar` |
| QQ 官方 | `sh mvnw -P adapter-qq package` | `.\mvnw.cmd -P adapter-qq package` | `qq-launcher.jar` |
| 本地调试 | `sh mvnw -P adapter-stdin package` | `.\mvnw.cmd -P adapter-stdin package` | `stdin-launcher.jar` |

只构建启动器及其依赖可加 `-pl launcher -am`，此时需另行准备插件。制作分发包时，用 `-Dnullbot.plugins.output=绝对路径` 指向空目录，确保每个插件 ID 只对应一个 JAR。此参数只影响构建时的复制位置，运行时仍从 `nullbot.plugin.dir` 加载插件。

### 固定工作目录

本地试用见[快速开始](../README.md#快速开始)。独立部署时，把选定的启动器和所需插件复制到一个专用目录。以下以 Shiro 为例，展示运行后的典型布局。

```text
nullbot/
├── shiro-launcher.jar
├── application-prod.yaml
├── data/sqlite.db
├── files/
├── logs/output.log
└── plugins/
    ├── plugin-hello-*.jar
    ├── disabled.txt
    ├── plugin-ids.txt
    └── hello/config.properties
```

先按下文配置协议和令牌。从 `nullbot/` 启动，示例只监听本机，适合同机运行 OneBot 端或通过本机代理转发。

```sh
java -jar shiro-launcher.jar --server.address=127.0.0.1 --nullbot.port=8080
```

QQ 和 stdin 使用相应的 JAR 文件名。**相对路径从进程的工作目录解析。** 用服务管理器托管时，指定工作目录、非特权运行账号和 Java 25 路径，赋予运行账号读配置、写数据和日志的权限。插件目录也需要写权限，加载器会创建临时副本。

## 部署配置

NullBot 的默认 Spring Profile 为 `prod`。在工作目录创建 `application-prod.yaml`，只写需要覆盖的项。基础配置见 [application.yaml](../launcher/src/main/resources/application.yaml)，可从[部署模板](../application.yaml.template)起步。以下示例用环境变量传入自定义令牌。

```yaml
server:
  address: 127.0.0.1

nullbot:
  port: 8080
  console:
    token: "${NULLBOT_CONSOLE_TOKEN}"
  db:
    type: sqlite
    sqlite:
      path: ./data/sqlite.db
  file:
    root: ./files
  plugin:
    enabled: true
    dir: ./plugins
```

使用此示例前设置 `NULLBOT_CONSOLE_TOKEN`，或省略整个 `console` 节点，让应用生成令牌。端口也可用 `NULLBOT_PORT` 或 `--nullbot.port=8080` 覆盖。不要把凭据写进构建产物、启动命令或版本库。

### 通用设置

| 配置键 | 默认值 | 说明 |
| --- | --- | --- |
| `nullbot.port` | `0` | HTTP 端口。使用反向 WebSocket 或代理时建议固定 |
| `nullbot.console.token` | 空 | 空白时每次启动生成新令牌 |
| `nullbot.docs.enabled` | `false` | 是否启用 OpenAPI 接口文档 |
| `nullbot.log.path` | `./logs/output.log` | 日志文件路径 |
| `nullbot.log.level.app` | `INFO` | `com.zincoid.nullbot` 日志级别 |
| `nullbot.log.level.plugin` | `WARN` | `com.zincoid.nullbot.plugin` 日志级别 |
| `nullbot.file.root` | `./files` | 收藏文件、消息附件的存储根目录 |
| `nullbot.plugin.enabled` | `true` | 是否加载外部插件 |
| `nullbot.plugin.dir` | `./plugins` | 插件 JAR、状态与数据目录 |

### 运行时配置

在控制台「配置」页修改以下配置。若群已开启指令，且群和操作者均为 `ADMIN`，可在群内用 `#Config default_language` 查询、`#Config default_language en` 修改、`#Config default_language reset` 恢复默认值。敏感值只通过受保护的控制台填写。

| 配置键 | 默认值 | 说明 |
| --- | --- | --- |
| `cmd_prefix` | `#` | 指令前缀。留空会停止识别前缀指令 |
| `default_language` | `zh` | 默认回复语言，可选 `zh` 或 `en` |
| `message_history_max_length` | `64` | 会话消息窗口长度 |
| `ai_provider_api_url` | 空 | 兼容 OpenAI 的基址，如 `https://api.example.com/v1`。应用按需补上 `/chat/completions` |
| `ai_provider_api_key` | 空 | 模型服务密钥 |
| `ai_provider_model` | 空 | 服务商提供的模型名 |
| `ai_chat_max_tokens` | `1024` | 单次对话请求的最大输出词元数 |
| `ai_chat_max_tool_calls` | `5` | 单次对话的最大工具调用轮数，`0` 表示不提供工具 |
| `ai_compact_output_max_tokens` | `2048` | 情景摘要的最大输出词元数 |
| `ai_compact_input_max_length` | `4096` | 每批新消息的长度预算，按 UTF-16 代码单元计算，含署名和换行，不含旧摘要。即使第一条消息超出预算，也会将它纳入本批 |
| `ai_default_prompt` | `You are a helpful assistant.` | 默认系统提示词 |

AI 需要同时填写地址、密钥和模型名。群与用户各自的功能开关、记忆设置及群限速见「角色」页。开启群指令后，群和操作者均达到 `MANAGER` 即可使用 `#Setting` 管理群设置。启用模型前，确认聊天内容、附件与工具结果可以发送给所选服务商。

## 数据库

两套脚本各定义 15 张主表。应用按本地时间写入毫秒级时间戳，按自然日汇总用量。用户和群的设置首次偏离默认值时才会创建记录。移除登记会清除权限与封禁，保留设置、规则、消息、记忆、收藏和用量。

### SQLite

`nullbot.db.type` 默认是 `sqlite`，`nullbot.db.sqlite.path` 默认是 `./data/sqlite.db`。启动时创建父目录并执行 [SQLite 建表脚本](../core/src/main/resources/schema/schema-sqlite.sql)。数据库采用 WAL 模式，运行账号需能在数据库所在目录创建辅助文件。应用为每个连接开启外键检查。

### MySQL

语义记忆使用会话标识和 `content(512)` 组成唯一索引。使用 `utf8mb4` 时需容纳约 2,305 字节的索引键。本项目在 MySQL 8.4、InnoDB 16 KiB 页、`DYNAMIC` 行格式和严格模式下验证。脚本使用 `utf8mb4_unicode_ci`，仅大小写不同的键可能被判为重复。

在目标实例上用有建库建表权限的账号执行 [schema-mysql.sql](../schema-mysql.sql)。脚本创建并选择 `nullbot_renewal` 库。下面的命令在仓库根目录执行，按提示输入密码。

```sh
mysql -h localhost -P 3306 -u root -p < schema-mysql.sql
```

在 PowerShell 中可从仓库根目录进入 `mysql` 客户端，执行 `source schema-mysql.sql`。为应用单独创建具备目标库读写权限的账号。用下方内容替换部署配置中的 `nullbot.db` 部分，保留同级其他设置。

```yaml
nullbot:
  db:
    type: mysql
    mysql:
      host: localhost
      port: 3306
      database: nullbot_renewal
      username: "${DB_USER}"
      password: "${DB_PASSWORD}"
```

`nullbot.db.mysql.host`、`nullbot.db.mysql.port` 默认分别为 `localhost`、`3306`。`nullbot.db.mysql.database`、`nullbot.db.mysql.username` 和 `nullbot.db.mysql.password` 默认均为空。库名与用户名必填，密码按实际账号设置。上例启动前需设置 `DB_USER` 和 `DB_PASSWORD`。

## 协议接入

以下 YAML 片段各自展示一种接入方式。合并到同一份配置时，只保留一个顶层 `nullbot` 节点。适配器由构建时的 Maven profile 决定。

### Shiro

[Shiro 配置](../adapters/adapter-shiro/src/main/resources/adapter.yaml)默认开启反向 WebSocket。固定端口后，让同机 OneBot 11 实现连接 `ws://127.0.0.1:8080/ws`，两端配置同一访问令牌。示例从环境变量 `ONEBOT_TOKEN` 读取令牌。

```yaml
nullbot:
  port: 8080
  shiro:
    token: "${ONEBOT_TOKEN}"
    server:
      enable: true
      url: /ws
    client:
      enable: false
```

需要由 NullBot 主动连接 OneBot 端时，关闭 `server.enable`，开启 `client.enable`，填写对端的完整 WebSocket 地址。两种模式只启用一种。

| 配置键 | 默认值 | 作用 |
| --- | --- | --- |
| `nullbot.shiro.token` | 空 | OneBot 访问令牌，与控制台令牌分开设置 |
| `nullbot.shiro.server.enable` | `true` | 接收反向连接 |
| `nullbot.shiro.server.url` | `/ws` | 本机监听路径 |
| `nullbot.shiro.client.enable` | `false` | 主动发起连接 |
| `nullbot.shiro.client.url` | 空 | 正向连接的目标地址 |
| `nullbot.shiro.client.reconnect-interval` | `5` | 重连间隔，单位为秒 |

跨主机部署时，限制来源并通过 TLS 代理转发 WebSocket。反向连接与控制台共用 HTTP 端口，代理只需向协议端开放配置的 WebSocket 路径，并保留升级请求头。

### QQ 官方机器人

在 [QQ 开放平台](https://bot.q.qq.com/) 创建机器人，为所需群聊和 C2C 事件申请权限。设置环境变量 `QQ_APP_ID` 和 `QQ_APP_SECRET`，使用 `qq-launcher.jar` 启动。适配器会获取访问令牌并连接网关。

```yaml
nullbot:
  qq:
    app-id: "${QQ_APP_ID}"
    app-secret: "${QQ_APP_SECRET}"
```

| [QQ 配置](../adapters/adapter-qq/src/main/resources/adapter.yaml) | 默认值 | 作用 |
| --- | --- | --- |
| `nullbot.qq.app-id` | 空 | AppID |
| `nullbot.qq.app-secret` | 空 | AppSecret |
| `nullbot.qq.api-url` | `https://api.bot.qq.com` | API 基址 |
| `nullbot.qq.token-url` | `https://api.bot.qq.com/app/getAppAccessToken` | 访问令牌端点 |
| `nullbot.qq.intents` | `50331648` | 群、C2C 消息与群成员事件的订阅位 |
| `nullbot.qq.shard` | `0` | 当前分片编号 |
| `nullbot.qq.shard-count` | `1` | 分片总数 |
| `nullbot.qq.text-limit` | `1800` | 文本和 Markdown 分段的 Unicode 码点数，最低按 `100` 处理 |

网关以 `4013` 或 `4014` 拒绝订阅时，适配器会尝试去掉群成员事件位重连。默认订阅在此情况下变为 `33554432`。请核对实际事件权限。

QQ 适配器默认只记录 `WARN` 及以上级别的日志。要查看 `QQ bot online` 上线提示，可在启动命令末尾加上 `--logging.level.com.zincoid.nullbot.adapter.qq=INFO`。

群和用户使用平台 openid。消息以主动消息发送，不携带 `msg_id`。群内提及优先使用 Markdown，首段发送失败时回退到纯文本。C2C 提及只显示文本。成员查询、历史记录、通知、媒体格式与大小受平台限制，发送链接前检查域名白名单。

### stdin

[stdin 适配器](../adapters/adapter-stdin/)无需额外配置。机器人 ID 为 `1`，测试用户 `tester` 的 ID 为 `2`，群 ID 为 `100`。应用启动后在终端逐行输入事件，只在指令文本前加 `#`。

首次启动先输入 `msg g #Help` 登记群和用户。两者默认为 `NORMAL`，指令和 AI 对话都关闭，首次登记不会收到回复。在控制台「角色」页为群 `100` 开启指令并保存，再输入 `msg g #Echo ping`。日志应出现 `Send group message to 100: ping`。

| 输入 | 模拟事件 |
| --- | --- |
| `msg g #Echo ping` | 群聊消息 |
| `msg p #Help` | 私聊消息，先为用户 `2` 开启私聊指令 |
| `poke g`、`poke p` | 在群内或私聊戳机器人 |
| `recall g <序号>`、`recall ga <序号>`、`recall p <序号>` | 群内本人撤回、管理员撤回、私聊撤回 |
| `join`、`leave`、`leave kick` | 入群、主动退群、被移出群 |

撤回时使用本次启动内的消息序号，从 `1` 开始，收发共用计数。按上述首次启动流程，登记消息是 `1`，授权后输入的 `#Echo ping` 是 `2`，机器人回复是 `3`。若没有其他收发，输入 `recall g 2` 可模拟用户撤回 `#Echo ping`。要观察重发效果，先在群设置中开启防撤回。

## 控制台

默认应用日志级别为 `INFO`，启动时会输出带令牌的 `Console UI` 登录地址。固定令牌同样会出现在日志里。只在受信环境打开该链接，或访问 `/console/ui/login` 后手动输入令牌。

- **接口鉴权**　管理接口要求请求头 `token`。用 `GET /console/auth` 检查，成功返回 `204`，缺失或无效返回 `401`。`/console/ui`、`/console/ui/**` 和 `/console/about` 允许匿名访问。
- **接口文档**　`nullbot.docs.enabled=true` 时可访问 `/v3/api-docs` 和 `/swagger-ui.html`。文档路径在控制台鉴权范围之外，限制访问来源。
- **网络隔离**　优先绑定回环地址。远程管理使用受控隧道或带 HTTPS 和访问控制的代理。代理需支持 SSE 实时日志，避免缓存事件流。上传默认限制为单文件 256 MB、单请求 512 MB，代理也需设置对应上限。
- **凭据管理**　控制台可主动发消息、读取附件并加载插件。保护日志文件、浏览器历史、备份和代理访问记录。令牌泄露时重新设置并重启，清除留存的登录链接。

## 运行维护

**插件**　将可信 JAR 直接放在插件目录第一层，启动时加载，或从「插件」页上传和重载。插件数据保存在 `<插件目录>/<插件ID>/`，常见配置文件为 `config.properties`。`disabled.txt` 和 `plugin-ids.txt` 由宿主管理，按需生成。删除 JAR 后数据目录仍保留。不要让多个 JAR 使用相同的插件 ID。

**日志**　先看 `./logs/output.log` 和「日志」页。需要诊断插件时临时将 `nullbot.log.level.plugin` 调为 `INFO`，复现后恢复。对外提供日志前遮盖登录链接、密钥、账号和消息内容。

**清理数据**　在「消息」页清空会话时，应用先删除附件记录和消息，事务提交后再清理附件文件。已收藏的文件和语录单独保存。「记忆」页可独立清理摘要或长期事实，操作不影响聊天记录。

**备份**　将数据库、文件根目录、插件目录与部署配置作为一组保存，密钥单独保管。SQLite 停机后复制完整数据库目录，或用 SQLite 在线备份工具制作一致快照。MySQL 使用数据库备份工具。定期在隔离目录恢复，检查聊天附件、收藏文件和插件数据能否正确读取。

## 常见问题

| 现象 | 优先检查 |
| --- | --- |
| 找不到插件、数据或配置 | 核对进程工作目录、所选 profile、`nullbot.plugin.dir` 与插件构建输出目录 |
| 启动成功但收不到群消息 | 检查启动器名称、协议连接日志、端口与令牌，再核对平台事件权限 |
| 群内能收消息但指令无响应 | 检查前缀、群和用户等级、功能开关、禁用规则、插件状态与限速。默认群限速开启，同群请求间隔应至少为 500 毫秒 |
| 提示 `AI provider not configured` | 在「配置」页填齐服务地址、密钥和模型名，再核对当前会话的 AI 开关 |
| 控制台返回 `401` | 使用本次启动的令牌，确认代理转发 `token` 请求头 |
| 附件无法预览 | 核对 `nullbot.file.root`、文件权限和数据库记录是否与备份对应 |
| 图片出现方框或渲染失败 | 检查系统字体、字体配置库、插件字体资源和日志中的渲染错误 |
