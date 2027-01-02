# NullBot 协作指南

使用 JDK 25、Spring Boot 4 和仓库自带的 Maven Wrapper。先读[项目首页](README.md)，涉及部署和插件时分别参考[部署指南](docs/DEPLOY.md)与[插件开发指南](docs/PLUGIN.md)。

## 模块与包

根包为 `com.zincoid.nullbot`。每个 Maven 模块将 Java 源码放在 `src/main/java`，资源放在 `src/main/resources`。包名和文件路径保持一致。

| 模块 | 职责与依赖 |
| --- | --- |
| `spi` | 事件、消息和 `port` 下的协议接口。保持自包含，只使用 JDK 和本模块类型 |
| `api` | 公开插件、指令、AI、HTTP、渲染与业务契约。依赖 `spi`、Jackson 注解和数据绑定 |
| `core` | 依赖 `api` 与 `spi`，实现机器人流程、业务服务和基础设施。内置卡片模板放在 `templates/` |
| `console` | 依赖 `core`，负责 Web MVC、校验、鉴权、OpenAPI 和 `static/console/ui/`。包名为 `com.zincoid.nullbot.console` |
| `adapters` | 通过 `spi` 实现 Shiro、QQ 和 stdin。各适配器独立处理协议、消息映射与连接生命周期 |
| `launcher` | 装配 `core`、`console` 和一个适配器。Maven profile 与适配器 artifactId 同名，默认 `adapter-shiro` |
| `plugins` | 子模块通过父 POM 以 `provided` 使用 `api`、SLF4J 与 Lombok。插件相互独立，只通过公开契约使用宿主能力 |

### core 的职责边界

- `core.bot` 组织机器人流程。`account` 管理账号与会话，`middleware` 处理事件，`command` 解析并分发指令，`input` 交付多轮输入，`aichat` 处理聊天入口与内置工具，`plugin` 负责插件生命周期。`command` 直接放 `CmdParser`、`CmdRequest`、`CmdRegistry`、`CmdDispatcher` 和 `CmdProperties`，内置指令放 `builtin`，处理链放 `handler`。
- `core.module` 按业务划分。`identity` 管理用户和群，`config` 管理全局与会话设置，`content` 管理消息、附件、收藏文件和语录，`rule` 管理关键词、禁用和限速，`usage` 管理统计，`i18n` 管理语言和文案，`ai` 管理模型、对话、工具与记忆。`content` 和 `ai.memory` 直接放对应类型。
- `core.platform` 按技术能力划分为 `http`、`persistence`、`render`、`runtime` 和 `storage`。配置和辅助代码放在使用它们的技术包内。

项目内部依赖从机器人流程指向业务与技术实现，业务层可以使用技术能力。`platform` 可使用 `api`，保持独立于业务与机器人流程。`persistence.mapper` 和 `persistence.row` 只供持久化包与业务层使用。控制台和机器人流程通过业务服务读写数据。

[ArchitectureTests](launcher/src/test/java/com/zincoid/nullbot/ArchitectureTests.java) 检查 Maven 依赖与模块声明、控制台资源、插件入口、JTE 模板、包结构、业务服务和依赖环。新增模块、包或公共契约时核对这些规则，避免 Java 包之间和业务域之间形成循环。

## 实现与命名

- 优先构造器注入。业务服务使用具体的 `XxxService`，需要对插件公开的能力由 `api.service` 下的 `XxxOperations` 表达。避免单实现空接口、`ServiceImpl` 和向外暴露 MyBatis-Plus 通用 CRUD。
- 已引入 Lombok 的模块中，仅给字段赋值的公开构造器优先用 `@RequiredArgsConstructor`，保持参数类型和顺序不变。涉及校验、转换、初始化逻辑、参数注解、特殊访问权限或重载时保留显式构造器。无需为此引入 Lombok。
- 拆分类或方法前明确职责、复用或测试收益。保留清晰的顺序流程，合并转发包装和重复校验。把输入校验放在能解释错误的边界，保留异常原因。
- 宿主与公共 API 的业务错误使用 `BotException`，协议错误使用 `SpiException`。指令层通过 `ctx.info(...)` 或 `ctx.warn(...)` 生成可本地化的 `CmdException`。插件内部可按业务需要保留有明确语义的异常。
- 包名用小写名词。类名用 PascalCase，方法和变量用 camelCase，常量用 UPPER_SNAKE_CASE。保留 `Cmd`、`Msg`、`Ai`、`Id`、`Http`、`Svg`、`Json`、`Url`、`Uri`、`Jte`、`Qq` 和 `Db`。局部变量优先表达含义，例如 `groupId`、`toolCalls`。
- 获取必填值用 `required` 或 `requiredXxx`，获取可选值用 `optionalXxx`，只做校验用 `checkXxx`。解析和路径处理按实际动作命名，例如 `parseOption`、`resolveWithinRoot`。
- 指令、工具、配置属性、文案和测试类分别命名为 `XxxCmd`、`XxxTool`、`XxxProperties`、`XxxText` 和 `XxxTests`。修改公共方法、序列化字段、配置键或数据库映射时，逐项核对调用方和实际数据。

## 排版与注释

- 文件使用 UTF-8。Java 缩进 4 空格，续行增加 8 空格。行宽以 100 字符为宜，常规上限 120。导入分组排序，避免通配符。左花括号同行，方法之间空一行。
- Java 主源码中的局部变量显式声明类型，包括增强 `for` 循环变量和 `try` 资源变量，统一不用 `var`。
- 短签名和简单调用保持单行。长签名在左括号后换行，参数按语义分组。长链每行一次调用，跨行布尔表达式将运算符放在续行开头。
- 成员顺序为常量、其他静态字段、实例字段、构造器、公有方法、`protected` 方法、包级方法、私有实例方法、私有静态方法、内部类型。注入依赖放在内部状态前，同名重载相邻，保留必要的初始化顺序。
- 简单的 `return`、`continue`、`break` 或 `throw` 可写成单行守卫。相邻判断保持一致。复杂条件、带 `else` 的分支、循环和有业务副作用的条件使用花括号。
- 公共 API、主要业务类和重要行为契约使用精简双语 Javadoc。先写中文摘要，再另起一行写英文摘要，每种语言通常一句。英文段落以 `<p>` 开头，紧接正文，省略结束标签。按需补充单位、范围、并发或资源约束。`@param`、`@return`、`@throws` 使用英文，对齐参数说明。
- 简单覆写、访问器和一目了然的私有方法省略重复文档。实现注释用简短英文解释原因或约束，单句末尾不加句号。注释放在对应逻辑上方，避免穿插在连续字段之间。
- 只有职责分区清晰时才用 `// ════ Lifecycle ═══════════════`，整行除缩进外共 33 个字符。小类和单个方法无需分隔线。
- 测试目录下的 Java 类和方法不写 Javadoc 或分区注释。用测试方法名表达预期行为，仅在需要解释并发、事务或模拟环境等约束时保留简短英文行注释。
- 控制台页面、脚本和样式沿用各自目录的排版与命名。用户可见文案同步维护中英文。切换会话时检查异步响应与当前选择是否匹配。

## 插件开发

以 [plugin-hello](plugins/plugin-hello/) 为起点。每个子模块在 [plugins/pom.xml](plugins/pom.xml) 注册，并声明 `maven-antrun-plugin`。每个 JAR 在 `META-INF/services/com.zincoid.nullbot.api.Plugin` 中只注册一个本地入口。插件不得打包宿主类，模板依赖按[开发指南](docs/PLUGIN.md#图片渲染与-jte)配置。

入口在 `start` 中组装依赖，在 `stop` 中回收资源。插件文案放在 `XxxText`，配置和数据保存在 `context.dataDir()`。指令和 AI 工具分别注册，工具不会继承同名指令的权限与禁用规则。

## 构建与验证

在仓库根目录执行。以下 PowerShell 命令将打包输出隔离在 `target/verification/plugins/`，不会覆盖日常运行目录中的插件。

```powershell
git status --short
.\mvnw.cmd clean test
.\mvnw.cmd -pl launcher -am "-Dtest=ArchitectureTests" "-Dsurefire.failIfNoSpecifiedTests=false" test
$pluginOutput = Join-Path (Get-Location) 'target/verification/plugins'
.\mvnw.cmd "-Dnullbot.plugins.output=$pluginOutput" package
git diff --check
git diff --cached --check
git status --short
```

Linux 或 macOS 使用 `sh mvnw`，可用 `sh mvnw "-Dnullbot.plugins.output=$PWD/target/verification/plugins" package` 隔离插件输出。检查 `launcher/target/surefire-reports/` 的实际执行结果，核对新增文件、打包产物和插件入口。

- **回归测试**　使用 JUnit Jupiter，测试放在 `launcher/src/test/java`。修复缺陷先增加能复现问题的测试。Spring 集成测试同时使用 `@SpringBootTest` 和 `@ActiveProfiles("test")`，将日志、数据库、文件和插件隔离到 `launcher/target/test-runtime/`。
- **启动器**　默认打包生成 `launcher/target/shiro-launcher.jar`。实机检查前，在仓库根目录执行 `.\mvnw.cmd -pl launcher -am -P adapter-stdin package` 生成 `stdin-launcher.jar`。`StdinClientTests` 只在选择 stdin 适配器时执行。改动模块依赖、适配器或装配时，另用 `.\mvnw.cmd -pl launcher -am -P adapter-qq -DskipTests package` 生成 `qq-launcher.jar`，核对三种产物。
- **实机检查**　在 `target/verification/` 下执行 `java -jar ../../launcher/target/stdin-launcher.jar --server.address=127.0.0.1`。首次运行先输入 `msg g #Help` 登记，在控制台「角色」页为群 `100` 开启指令并保存。输入 `msg g #Echo ping`，确认日志包含 `Send group message to 100: ping`。插件改动还需验证加载、调用、重载和数据保留。
- **控制台**　使用 Node.js 24 对改动脚本执行 `node --check`，运行 `node --test "launcher/src/test/js/*.test.js"`。涉及交互时验证登录、异常状态和会话切换，涉及图片时实际渲染检查。
- **数据库与配置**　调整持久化时同步核对 [SQLite](core/src/main/resources/schema/schema-sqlite.sql) 与 [MySQL](schema-mysql.sql) 的列顺序、主外键、索引、枚举和 JSON 映射。显式声明 `NULL` 或 `NOT NULL`，按需指定默认值。应用负责业务校验和毫秒时间戳。调整配置时核对[部署模板](application.yaml.template)、默认值与相关文档。
- **双库回归**　默认测试使用隔离的 SQLite。验证 MySQL 时仅使用一次性实例，在空实例执行两遍 `schema-mysql.sql`，为测试账号授予 `nullbot_renewal` 库的读写权限。按 [application-test.yaml](launcher/src/test/resources/application-test.yaml) 在测试进程中设置 `NULLBOT_DB_TYPE=mysql`、`NULLBOT_TEST_MYSQL_HOST`、`NULLBOT_TEST_MYSQL_PORT`、`NULLBOT_TEST_MYSQL_USERNAME` 和 `NULLBOT_TEST_MYSQL_PASSWORD`。用 Maven Wrapper 运行测试，核对 `DatabaseContractTests` 的报告。

## 提交与评审

每个提交聚焦一个可独立验证的改动。沿用 `type(scope): 中文摘要`，例如 `fix(content): 让文件与附件清理遵循事务结果`。提交前检查暂存范围，保留无关的本地改动。

拉取请求说明行为变化、关联问题与实际执行的验证。可见的控制台或卡片改动附截图。日志、截图和示例需遮盖令牌、账号及密钥。不要提交运行目录、私有配置或本机部署资料。
