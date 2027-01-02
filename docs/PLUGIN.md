# 插件开发指南

NullBot 在运行时从 JAR 加载插件。每个 JAR 提供一个 [Plugin](../api/src/main/java/com/zincoid/nullbot/api/Plugin.java) 入口，可以注册多条指令和多个 AI 工具。插件通过 [PluginContext](../api/src/main/java/com/zincoid/nullbot/api/PluginContext.java) 获取所需服务，协议事件和消息由 [spi](../spi/) 定义。

[运行示例](#运行示例) · [创建插件](#创建插件) · [入口与生命周期](#入口与生命周期) · [宿主服务](#宿主服务) · [指令与参数](#指令与参数) · [多轮输入](#多轮输入) · [模型与工具](#模型与工具) · [打包与调试](#打包与调试)

## 运行示例

从 [plugin-hello](../plugins/plugin-hello/) 开始。准备 JDK 25，在仓库根目录构建 stdin 启动器和插件。以下命令使用 PowerShell，Linux 或 macOS 将 `.\mvnw.cmd` 换成 `sh mvnw`，将 `Set-Location` 换成 `cd`。

```powershell
.\mvnw.cmd -P adapter-stdin package
Set-Location workspace
java -jar ../launcher/target/stdin-launcher.jar --server.address=127.0.0.1
```

首次运行时先输入 `msg g #Help` 登记群和用户，在控制台「角色」页为群 `100` 开启指令并保存。输入 `msg g #Echo ping`，确认日志出现 `Send group message to 100: ping`。然后逐行输入以下内容，每次收到回复后间隔一秒再发下一条。

```text
msg g #Hello
msg g #Hello -H
msg g #Hello -i
msg g #Help -p=hello
```

第一条回复包含 `hello-plugin-test`，第二条显示用法，后两条返回图片。stdin 会在日志中输出图片的 Base64 表示。打开控制台「插件」页，修改 `hello` 的 `hello.data` 并保存后重载。再次发送 `msg g #Hello`，回复应包含新值。

## 创建插件

1. 参考[示例 POM](../plugins/plugin-hello/pom.xml) 在 `plugins/` 下创建 `plugin-<名称>` 子模块，在 [plugins/pom.xml](../plugins/pom.xml) 的 `modules` 中注册。
2. 在 `src/main/java/com/zincoid/nullbot/plugin/<名称>/` 下实现入口和指令。使用独立包名、插件 ID、指令名、别名和工具名，避免与其他插件冲突。
3. 在 `src/main/resources/META-INF/services/com.zincoid.nullbot.api.Plugin` 中写入入口类的全限定名。只注册一个公开、非抽象、有公共无参构造器的实现。入口由 `ServiceLoader` 创建，所需服务在 `start` 中传入。
4. 在 POM 声明 `maven-antrun-plugin` 启用插件校验和复制。用到 JTE 时再添加模板编译配置。构建后检查 JAR 内容和启动日志。

[Hello 的服务描述文件](../plugins/plugin-hello/src/main/resources/META-INF/services/com.zincoid.nullbot.api.Plugin)只有一行。

```text
com.zincoid.nullbot.plugin.hello.HelloPlugin
```

### Maven 依赖

仓库内插件继承 `com.zincoid.nullbot:plugins`，父 POM 已提供 `api`、`slf4j-api` 和 Lombok。`api` 传递引入 `spi`。下面是插件父 POM 中的 API 依赖，子模块无需重复声明。

```xml
<dependency>
    <groupId>com.zincoid.nullbot</groupId>
    <artifactId>api</artifactId>
    <version>${project.version}</version>
    <scope>provided</scope>
</dependency>
```

API 的 Maven 版本取自[根 POM](../pom.xml) 中的 `revision`，当前坐标为 `com.zincoid.nullbot:api:2.0.0-beta.5`。本指南使用仓库内的 Maven 多模块构建。独立工程需自行提供可解析的 API 和 SPI 依赖，配置编译、资源打包与版本清单。

宿主提供的类保持 `provided`。不要依赖 `core`、`console`、`launcher` 或协议实现，也不要把宿主类打进 JAR。加载器会拒绝 `com/zincoid/nullbot/` 下除 `plugin/` 以外的宿主类。插件私有依赖可参考 [GD 的打包配置](../plugins/plugin-gd/pom.xml)，仅合并插件运行所需的依赖并保留授权信息。

## 入口与生命周期

下面是示例模块的 [HelloPlugin.java](../plugins/plugin-hello/src/main/java/com/zincoid/nullbot/plugin/hello/HelloPlugin.java)。它在启动时组装 [HelloCmd](../plugins/plugin-hello/src/main/java/com/zincoid/nullbot/plugin/hello/cmd/HelloCmd.java)，通过 `tools()` 单独提供 [HelloTool](../plugins/plugin-hello/src/main/java/com/zincoid/nullbot/plugin/hello/tool/HelloTool.java)。

```java
package com.zincoid.nullbot.plugin.hello;

import com.zincoid.nullbot.api.Plugin;
import com.zincoid.nullbot.api.PluginContext;
import com.zincoid.nullbot.api.ai.tool.Tool;
import com.zincoid.nullbot.api.cmd.Cmd;
import com.zincoid.nullbot.plugin.hello.cmd.HelloCmd;
import com.zincoid.nullbot.plugin.hello.tool.HelloTool;

import java.util.List;

/**
 * 示例插件：注册 Hello 指令与测试工具。
 * <p>Sample plugin registering the Hello command and a test tool.
 */
public class HelloPlugin implements Plugin {

    private volatile List<Cmd> commands = List.of();

    @Override
    public String id() {
        return "hello";
    }

    @Override
    public List<Cmd> cmds() {
        return commands;
    }

    @Override
    public List<Tool> tools() {
        return List.of(new HelloTool());
    }

    @Override
    public void start(PluginContext context) {
        String subtitle = id() + " " + version();
        commands = List.of(new HelloCmd(context.properties(), context.renderer(), subtitle));
    }

    @Override
    public void stop() {
        commands = List.of();
    }
}
```

| 阶段 | 由宿主执行 | 插件注意事项 |
| --- | --- | --- |
| 发现 | 扫描插件目录第一层，按文件名检查禁用状态，创建 JAR 副本和类加载器 | 文件名主体限 1–128 个英文字母、数字、点、下划线或连字符，以 `.jar` 结尾 |
| 校验 | 加载入口，检查 `id()` 唯一性和 `apiVersion()` | ID 匹配 `[A-Za-z0-9_-]{1,64}`，同时决定数据目录 |
| 初始化 | 建数据目录，提取默认配置，准备上下文和字体，调用 `start(context)` | 加载配置、打开资源并创建指令实例。初始化中途失败时自行释放已申请的资源 |
| 注册 | 收集 `cmds()`、`tools()` 并注册 | 指令名、别名在指令表中唯一，工具名在工具表中唯一。指令实例可能同时处理多次请求 |
| 卸载 | 注销指令和工具，调用 `stop()`，关闭类加载器 | 停止任务，关闭文件和数据库连接，释放缓存及引用。重载时宿主创建新实例 |

`version()` 表示插件自身版本，默认读取 JAR 的 `Implementation-Version`，未提供时显示 `dev`。`apiVersion()` 表示所需的宿主 API 版本，格式为 `主版本.次版本`，默认 `"2.0"`。当前宿主 API 为 `2.0`，主版本须相同，要求的次版本不能高于宿主。

## 宿主服务

将实际需要的契约作为构造参数传给指令和工具。业务契约位于 [api.service](../api/src/main/java/com/zincoid/nullbot/api/service/)，相关数据类型位于 [api.model](../api/src/main/java/com/zincoid/nullbot/api/model/)。

| `PluginContext` 方法 | 返回类型 | 用途 |
| --- | --- | --- |
| `users()`、`groups()` | `UserOperations`、`GroupOperations` | 查询、注册和更新用户或群，读取权限，管理功能开关 |
| `userSettings()`、`groupSettings()` | `UserSettingOperations`、`GroupSettingOperations` | 读取或更新用户和群设置 |
| `languages()` | `LanguageResolver` | 解析默认语言和群语言 |
| `quotes()` | `QuoteOperations` | 查询、抽取、格式化和管理语录 |
| `files()` | `FileOperations` | 保存、检索、读取和管理宿主收藏文件 |
| `config()` | `ConfigOperations` | 读取和管理宿主全局配置，例如 `cmd_prefix` |
| `properties()`、`dataDir()` | `PluginConfigProperties`、`Path` | 读取插件自己的配置快照，定位私有数据 |
| `model()`、`http()`、`renderer()` | `Model`、`HttpService`、`PluginRenderer` | 调用模型、发起网络请求、渲染图片 |

平台用户 ID 和群 ID 最多 64 个 UTF-16 代码单元。新登记的用户和群默认为 `NORMAL`，指令和 AI 对话均关闭。重复登记只刷新名称。移除登记会清除权限和封禁，保留设置、规则、历史、记忆、收藏和用量。

用户和群组的设置在首次偏离默认值时保存。读取设置或原样提交默认值不会创建记录。调用 `userSettings().update(...)` 或 `groupSettings().update(...)` 时只填写要修改的字段。`null` 保留原值，提示词传入空字符串后恢复使用当前全局提示词。

群设置的 `limitCapacity`、`limitRefill` 和 `limitInterval`（分钟）必须为正整数。间隔上限为 `GroupSettings.MAX_LIMIT_INTERVAL_MINUTES`（153722867 分钟）。`aiChatFrequency` 必须是 0 到 1 之间的有限数，含两端。参数无效时宿主抛出 `BotException`（`Kind.INVALID`），本次更新不会写入。

插件运行在宿主进程内。写入全局配置、修改权限、删除文件等操作会影响其他会话。按业务需要主动检查权限，不要向聊天或模型返回密钥、异常堆栈或本机文件路径。

## 指令与参数

[Cmd](../api/src/main/java/com/zincoid/nullbot/api/cmd/Cmd.java) 的 `@CmdMapping({"Hello", "你好"})` 将第一个名字作为主名，后续名字作为别名。指令名不带前缀，默认忽略大小写。主名和每个别名均不得为空白，各自最多 128 个 UTF-16 代码单元，按 `String.length()` 计算。缺少注解、名称列表为空、任一名称无效或与其他指令实例冲突时，整批指令均不注册。

`Cmd.requiredName(name)` 可单独校验主名或别名的非空白和长度要求。校验通过时返回原字符串，失败时抛出 `BotException`。

按需实现 `run(CmdContext, GroupMsgEvent, CmdArgs)` 或 `run(CmdContext, PrivateMsgEvent, CmdArgs)`，没有实现的会话类型会收到不支持提示。

- `getAccess()` 默认返回 `Access.NORMAL`。群聊手动调用检查群与用户两级权限，私聊检查用户。关键词触发跳过常规指令等级检查。需要独立授权的敏感操作应在执行前再次检查。
- `getHelp(Language)` 返回指令帮助。在群里用 `#Hello -H` 或 `#Hello --help` 查看，帮助标志要放在第一个参数位置。
- `-B`、`--ban`、`-U`、`--unban` 由宿主处理禁用和解除，配合 `--user`、`--temp` 使用。避免复用这些选项。
- [CmdContext](../api/src/main/java/com/zincoid/nullbot/api/cmd/CmdContext.java) 的 `send` 自动选择群聊或私聊，接受字符串、本地化文案和 `MsgContent`。需要协议操作时使用 `ctx.client()`，以当前适配器支持的能力为准。

### 读取参数

宿主按连续空白切分文本。以 `#Demo red fox --count=3 -i` 为例，以下是 [CmdArgs](../api/src/main/java/com/zincoid/nullbot/api/cmd/CmdArgs.java) 的解析结果。

| 读取方式 | 结果 |
| --- | --- |
| `args.getRaw()` | 保留全部四个参数及原顺序 |
| `args.getPos()` | 两个位置参数 `red` 和 `fox` |
| `args.next()`，然后 `args.rest()` | 先取 `red`，再取剩余文本 `fox` |
| `args.optInt("count", "c", 1)` | 得到 `3`，未提供时使用默认值 `1` |
| `args.hasOpt("image", "i")` | 得到 `true` |

长选项名至少两个字符，不能以 `-` 开头。短选项为单个字母。选项名区分大小写，同名选项取最后一次的值，长名优先于短名。带值时用 `=` 连接，裸标志的值为 `"true"`。写成 `--count 3` 时，`3` 会被当成位置参数。

数值参数仅在缺失时使用指定的默认值，格式错误会抛出 `CmdException`。`getInt(0)` 读取第一个位置参数，不移动游标。`nextInt()` 先取走下一个参数，解析失败也不会回退。

关键词规则的参数可用 `{userId}` 和 `{groupId}` 引用当前用户与群。

### 文案与异常

将双语文案集中在实现 [LocalizedText](../api/src/main/java/com/zincoid/nullbot/api/i18n/LocalizedText.java) 的 `XxxText` 中，参考 [HelloText](../plugins/plugin-hello/src/main/java/com/zincoid/nullbot/plugin/hello/cmd/HelloText.java)。`ctx.text(...)` 按会话语言格式化，`ctx.send(...)` 直接发送。需要提前结束时，`throw ctx.info(...)` 发普通提示，`throw ctx.warn(...)` 发警告。两者都会交给指令分发器处理。

宿主服务用 [BotException](../api/src/main/java/com/zincoid/nullbot/api/exception/BotException.java) 表达参数错误、未找到、冲突、不可用、外部服务和内部错误。协议层使用 [SpiException](../spi/src/main/java/com/zincoid/nullbot/spi/SpiException.java)。指令和 AI 对话会向会话显示这两类异常的非空说明，其他未预期异常只显示通用提示。在能提供具体处理办法的边界转换错误，保留原因。异常说明中不要包含凭据、文件路径或原始响应。

## 多轮输入

使用 `ctx.input(mode, pattern, timeout)` 等待回复。超时单位为秒，正则表达式匹配整条输入。结果为 `List<InputResult>`，每项有 `userId()` 和 `message()`。无人回复时列表为空，读取第一项前要先检查。

| 模式 | 范围 | 结束条件 | 示例 |
| --- | --- | --- | --- |
| `PS` | 发起用户在当前会话内 | 首次匹配 | [QuizCmd](../plugins/plugin-game/src/main/java/com/zincoid/nullbot/plugin/game/cmd/QuizCmd.java) 只接受出题对象的选项字母 |
| `GS` | 当前群任意成员 | 首次匹配 | [GuessCmd](../plugins/plugin-game/src/main/java/com/zincoid/nullbot/plugin/game/cmd/GuessCmd.java) 接收一次抢答 |
| `GM` | 当前群任意成员 | 持续收集到超时、取消或被替换 | 统计一段时间内的多条回答 |

同一模式和范围默认只能有一个等待。第四个参数 `replaceable` 为 `true` 时，允许后续请求替换本次等待。用 `ctx.isInputting(mode)` 查询，`ctx.cancelInput(mode)` 结束。多种模式可能同时匹配一条消息，尽量缩小正则范围。群组模式要求群事件。

分页列表可复用 [CmdPager](../api/src/main/java/com/zincoid/nullbot/api/cmd/CmdPager.java)。默认从末页开始，每页 10 项，每次等候 30 秒。要从首页开始，可在构建时调用 `initialPage(1)`。发起人可输入 `Up`、`Down` 翻页，输入 `End` 退出，或按序号选择。序号从 1 开始，跨页连续编号。

## 模型与工具

**指令调用模型**　[GamePlugin](../plugins/plugin-game/src/main/java/com/zincoid/nullbot/plugin/game/GamePlugin.java) 在 `start` 中把 `context.model()` 返回的 [Model](../api/src/main/java/com/zincoid/nullbot/api/ai/model/Model.java) 传给 [QuizCmd](../plugins/plugin-game/src/main/java/com/zincoid/nullbot/plugin/game/cmd/QuizCmd.java)。指令用 `ModelRequest.of(messages, effort, maxTokens)` 构造请求并调用 `invoke`。先在[运行时配置](DEPLOY.md#运行时配置)中填齐服务地址、密钥和模型名。`ModelResponse` 提供 `content()`、`reasoning()`、`usage()` 和 `toolCalls()`。直接调用模型时，由调用方处理结果及工具请求。

**模型调用插件**　实现 [Tool](../api/src/main/java/com/zincoid/nullbot/api/ai/tool/Tool.java)，在 `definition()` 中声明名称、用途和参数，在 `run(ToolHost, String)` 中解析并校验 JSON。工具名匹配 `[A-Za-z0-9_-]{1,64}`。通过 `Plugin.tools()` 返回实例，工具与指令可以同名。

- [HelloTool](../plugins/plugin-hello/src/main/java/com/zincoid/nullbot/plugin/hello/tool/HelloTool.java) 使用 `ToolDefinition.builder` 定义可选参数 `text`，通过 `ToolResult.success(...)` 把文本交给模型。失败时可用 `ToolResult.error(...)` 返回可理解的错误。
- [ZincoidTool](../plugins/plugin-gallery/src/main/java/com/zincoid/nullbot/plugin/gallery/tool/ZincoidTool.java) 调用 `host.send(content, true)` 向当前会话发图。发送成功后，宿主跳过同批剩余工具并结束本轮。发送失败或 `last` 为 `false` 时，宿主继续处理后续调用。`ToolHost` 还提供 `chatId()`、`finalSent()`、`mute(...)` 和 `recall(...)`。

**工具不会经过指令权限和禁用检查。** 注册前逐项判断可读数据和可执行操作。不要直接把管理指令暴露给模型。需要限制工具时，可在宿主配置中调整 `ai_chat_max_tool_calls`，或停用提供该工具的插件。

## HTTP 与文件

[HttpService](../api/src/main/java/com/zincoid/nullbot/api/http/HttpService.java) 支持 `get`、`post` 和 `upload`。从 `HttpService.Options.defaults()` 开始，使用 `withHeader`、`withProxy` 等方法生成新选项，参考 [QueryHttp](../plugins/plugin-query/src/main/java/com/zincoid/nullbot/plugin/query/service/QueryHttp.java)。

| 选项 | 默认值 | 说明 |
| --- | --- | --- |
| `withConnectTimeout` | 10 秒 | 连接超时，传入正的 `Duration` |
| `withRequestTimeout` | 20 秒 | 请求超时，传入正的 `Duration` |
| `withMaxBytes` | 8 MiB | 响应体字节上限 |
| `withRetries` | 0 | I/O 失败时的重试次数，范围 0–5 |
| `withProxy` | 无 | HTTP 代理，格式为 `host:port` |

检查 `Response.ok()` 和 `status()` 后再解析 `text()` 或 `body()`，按需检查 `contentType()`。HTTP 错误状态码不会自动触发 I/O 重试。上传或其他有副作用的操作需考虑重复请求的影响。

`open(url)` 和 `download(url, target)` 只接受 2xx 响应，均不使用 `Options`，默认的 8 MiB 上限对它们无效。用 try-with-resources 关闭 `open` 返回的流。处理用户提供的 URL 和文件名时，限制访问来源、目标路径和下载大小。

需要纳入宿主收藏管理时，使用 [FileOperations](../api/src/main/java/com/zincoid/nullbot/api/service/FileOperations.java) 的 `saveFromUrl`、`save`、`find`、`search` 和 `read` 等方法。

插件收藏文件时必须提供来源用户 ID。控制台上传的文件在 `FileInfo.userId()` 中返回 `null`。展示名和描述各限 256 个 UTF-16 代码单元，展示名在修正扩展名后校验。修改展示名不会改动磁盘文件名。

`quotes().add(...)` 保留收录时的作者 ID、署名、正文空格和换行。署名最多 256 个 UTF-16 代码单元，正文不得为空白，按 UTF-8 编码最多 65,535 字节。

## 图片渲染与 JTE

1. 在 `src/main/resources/templates/` 编写 SVG 模板，参考 [hello.jte](../plugins/plugin-hello/src/main/resources/templates/hello.jte)。插件 POM 声明 `gg.jte:jte-runtime` 为 `provided`，启用 `gg.jte:jte-maven-plugin` 生成模板类。父 POM 使用 `Plain` 模式，外部文本写入 SVG 前要做 XML 转义。
2. 通过 `context.renderer()` 获取 [PluginRenderer](../api/src/main/java/com/zincoid/nullbot/api/render/PluginRenderer.java)。`template("hello.jte", model)` 和 `svg(svg)` 都返回 PNG 字节。模板名相对于模板根目录，模型键要与模板参数匹配。
3. [HelloCmd](../plugins/plugin-hello/src/main/java/com/zincoid/nullbot/plugin/hello/cmd/HelloCmd.java) 使用 `ctx.send(MsgContent.builder().imageBase64(png).build())` 发送图片。复杂表格和长文本可复用 [render.layout](../api/src/main/java/com/zincoid/nullbot/api/render/layout/) 中的排版类。

宿主提供 JetBrains Maple Mono NF 和 Noto Emoji。将 TTF 或 OTF 文件放入插件的 `src/main/resources/fonts/`，宿主加载插件时会自动注册 JAR 中 `fonts/` 下的字体。[Hello 示例](../plugins/plugin-hello/README.md#字体加载) 的英文标题使用插件自带的 Anton，中文标题使用宿主字体。Say 随包提供 Noto Serif CJK SC。

模板的 `font-family` 填写字体族名。动态加载时可将字体字节传给 `context.renderer().font(bytes)`。注册的字体在 JVM 内全局生效，卸载插件不会注销。分发前核对[字体许可](../README.md#许可)。

## 配置与资源

- **私有配置**　将默认 [config.properties](../plugins/plugin-hello/src/main/resources/config.properties) 放在 `src/main/resources/` 根目录。加载时宿主把它提取至 `<插件目录>/<插件ID>/`，保留已有文件。`context.properties()` 读取启动时的快照，支持 `get`、`getInt`、`getDouble`、`getBoolean` 和 `getDurationSeconds`。修改后重载插件。
- **持久数据**　通过 `context.dataDir()` 定位插件目录。只在该目录存放数据库、缓存和解压文件。把密钥留在运行环境，示例配置中的凭据保持空白。
- **随包资源**　[PluginResources.extract](../api/src/main/java/com/zincoid/nullbot/api/PluginResources.java) 按资源文件名提取到指定目录，若目标已是普通文件则保留。参见 [PUBG 插件](../plugins/plugin-pubg/src/main/java/com/zincoid/nullbot/plugin/pubg/PubgPlugin.java)。公共工具还有 [AtomicFiles](../api/src/main/java/com/zincoid/nullbot/api/util/AtomicFiles.java)、[JsonUtils](../api/src/main/java/com/zincoid/nullbot/api/util/JsonUtils.java) 和 [MimeUtils](../api/src/main/java/com/zincoid/nullbot/api/util/MimeUtils.java)。

## 打包与调试

回到仓库根目录。只改示例插件时，可单独构建，并用 `jar tf` 检查入口类和服务描述文件是否已打包。以下 PowerShell 命令适用于当前项目版本。

```powershell
.\mvnw.cmd -pl plugins/plugin-hello -am package
jar tf plugins/plugin-hello/target/plugin-hello-2.0.0-beta.5.jar
```

在 Linux 或 macOS 使用 `sh mvnw -pl plugins/plugin-hello -am package`。打包阶段的 [PluginJarCheck](../plugins/src/test/java/com/zincoid/nullbot/plugin/PluginJarCheck.java) 会验证清单版本、入口声明和宿主类边界。通过后复制到 `workspace/plugins/`。可用 `-Dnullbot.plugins.output=绝对路径` 指定其他输出目录。

控制台「插件」页显示实际加载状态、插件版本、API 版本、指令和工具。替换文件后执行重载。若插件已禁用，先检查状态再启用。查看插件日志时可暂时设置 `nullbot.log.level.plugin=INFO`。

| 现象 | 排查方向 |
| --- | --- |
| 插件列表没有新 JAR | 核对工作目录、`nullbot.plugin.enabled`、`nullbot.plugin.dir`、文件名和复制步骤 |
| 构建或加载时找不到入口 | 查看 JAR 内服务描述文件、入口类路径、公开无参构造器和依赖 |
| 注册失败 | 检查 ID、API 版本、指令名、别名、工具名和其他插件是否冲突 |
| 模板找不到或卡片异常 | 检查模板生成类、参数名、XML 转义与字体 |
| 修改配置没有效果 | 核对实际数据目录和配置文件，保存后重载插件 |

### 开发检查清单

- [ ] 每个 JAR 只有一个入口，版本和 ID 正确，未打包宿主类或私有配置。
- [ ] 手动指令、关键词和 AI 工具分别检查权限，帮助与中英文回复和实际参数一致。
- [ ] 输入有超时，网络请求和文件处理有合理边界，卸载后不保留任务或数据库连接。
- [ ] 在独立工作目录验证加载、调用、禁用、启用和重载，确认已有配置与数据保留。
- [ ] 插件 README 说明真实示例、权限、配置和资源来源，保留所需授权与归属声明。
