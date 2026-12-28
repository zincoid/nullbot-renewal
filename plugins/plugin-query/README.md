# plugin-query

查询插件 `query` 提供模型排行、PRTS 干员资料和图片溯源。三条指令均限群聊，最低权限为 `NORMAL`。模型排行和图片溯源需要各自的 API 密钥。

## 模型排行

`#AA` 的别名为 `#模型查询`。使用 `#AA [查询项] [数量]` 查看 Artificial Analysis 排行。默认显示「智能」前 10 项。要指定数量，请先写查询项，例如 `#AA 编程 5`。数量限制在 1–25。

| 查询项 | 英文 | 查询项 | 英文 |
| --- | --- | --- | --- |
| 智能 | `Intelligence` | 历史 | `History` |
| 性价比 | `Value` | 速度 | `Speed` |
| 编程 | `Coding` | 成本 | `Cost` |
| 定价 | `Pricing` | — | — |

## 干员资料

`#PRTS` 的别名为 `#PRTS查询`。发送 `#PRTS 能天使` 查看概要。指定栏目时放在关键词前，例如 `#PRTS 档案 能天使`。可选栏目有语音（`Voice`）、档案（`Archive`）、密录（`Record`）和悖论（`Paradox`）。正文超过 1800 字符时截断并附提示。

## 图片溯源

`#Trace` 的别名为 `#图溯源`、`#溯源`。引用包含图片的消息后发送 `#Trace`，默认查一条结果。`#Trace 3` 请求三条，数量限制在 1–5。插件使用引用消息中的第一张图片，显示匹配度、来源、标题、作者等信息。

**图片会上传到 SauceNAO。** 只查询允许交给第三方处理的图片。协议端需能读取引用消息，网络图片下载上限为 32 MiB。

## 配置

首次加载将[默认配置](src/main/resources/config.properties)提取到 `query/config.properties`，保留已有文件。参考[配置示例](config.properties.example)填写密钥后重载插件。不要在群聊中发送密钥或提交含密钥的文件。

| 配置键 | 默认值 | 作用 |
| --- | --- | --- |
| `aa.api-key` | 空 | `#AA` 使用的 Artificial Analysis 密钥 |
| `saucenao.api-key` | 空 | `#Trace` 使用的 SauceNAO 密钥 |
| `aa.cache-ttl` | `600` | 模型数据缓存秒数，最少 30 秒 |
| `prts.cache-ttl` | `600` | PRTS 页面缓存秒数，最少 30 秒 |
| `http.user-agent` | `NullBot-Query/1.0` | HTTP User-Agent |
