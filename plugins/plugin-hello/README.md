# plugin-hello

入门示例插件，演示指令、配置、图片渲染与 AI 工具。插件 ID `hello`。

`HelloPlugin` 继承 `Plugin.apiVersion()` 的默认值 `"2.0"`。运行时可用 `version()` 查询插件自身版本，用 `apiVersion()` 查询最低宿主 API 要求。

## 指令

`#Hello`（别名 `#你好`），群聊指令，权限 normal。

- 中文回复为 `示例插件向你问好！数据：<hello.data>`，英文回复为 `Hello from plugin! Data: <hello.data>`。
- 加上 `--image` 或 `-i` 可渲染对应语言的图片卡片。

## 配置

首次加载自动在插件数据目录创建 `config.properties`，已有文件不会覆盖。

| 键 | 默认值 | 说明 |
| --- | --- | --- |
| `hello.data` | `hello-plugin-test` | 文字回复中展示的数据 |

修改后需重载插件。

## AI 工具

`HelloPlugin.tools()` 注册独立的 `hello` 工具，接受可选参数 `text`，向模型返回问候语。`#Hello` 指令由 `cmds()` 单独注册。
