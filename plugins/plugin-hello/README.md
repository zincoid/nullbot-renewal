# plugin-hello

示例插件 `hello` 展示双语指令、配置读取、字体加载、JTE 图片渲染和 AI 工具注册。想用它开发插件，可从[运行示例](../../docs/PLUGIN.md#运行示例)开始。

## 指令

`#Hello` 的别名为 `#你好`。仅限群聊，最低权限为 `NORMAL`。

| 示例 | 效果 |
| --- | --- |
| `#Hello` | 按会话语言问好，显示 `hello.data` 的值 |
| `#Hello -i` 或 `#Hello --image` | 发送[问候卡片](src/main/resources/templates/hello.jte)，副标题为插件 ID 和版本 |
| `#Hello -H` | 查看用法 |

## 配置

首次加载时将[默认配置](src/main/resources/config.properties)提取到 `hello/config.properties`，保留已有文件。修改后重载插件。

| 配置键 | 默认值 | 作用 |
| --- | --- | --- |
| `hello.data` | `hello-plugin-test` | 文字问候中展示的数据，群成员可见。配置文件缺少此键时显示 `hello-plugin-default` |

## AI 工具

`hello` 工具接受可选字符串 `text`。不传时返回 `Hello from the hello plugin.`，传入 `NullBot` 时返回 `Hello, NullBot!`。结果交给模型，工具本身不会向群里发送卡片。

## 字体加载

在控制台「角色」页打开「群设置」，将语言设为 `en` 并保存。发送 `#Hello -i`，英文标题使用插件自带的 **Anton**。将语言切换为 `zh` 后再次发送，中文标题使用宿主提供的 JetBrains Maple Mono NF。

宿主加载插件时会自动注册 [fonts/](src/main/resources/fonts/) 下的 `Anton-Regular.ttf`。[卡片模板](src/main/resources/templates/hello.jte) 根据 `english` 参数将标题的 `font-family` 设为 `Anton` 或 `JetBrains Maple Mono`。字体来自 [Google Fonts](https://github.com/google/fonts/tree/main/ofl/anton)，随包附带 [SIL OFL 1.1 许可](src/main/resources/fonts/Anton-OFL.txt)。
