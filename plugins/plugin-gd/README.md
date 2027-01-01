# plugin-gd

插件 `gd` 提供 Geometry Dash 关卡检索、本地进度记录和 GDDL 评分查询。`#GD`（别名 `#几何冲刺`）和 `#GDDL` 均限群聊，最低权限为 `NORMAL`。

## 关卡与歌曲

| 指令 | 效果 |
| --- | --- |
| `#GD search <关键词> [选项]` | 搜索关卡。只有一个结果时直接显示详情，否则发送搜索卡片 |
| `#GD level <关卡ID>` | 发送关卡详情卡片，尝试加载社区缩略图 |
| `#GD song <歌曲ID>` | 按 Newgrounds 音频 ID 获取 GD 歌曲库收录的 MP3，作为群文件发送 |

例如，`#GD search Bloodbath --demon=extreme -p=1` 从第一页搜索极限恶魔关卡。搜索卡片出现后，发起人可在当前群回复序号查看详情，回复 `next` 翻页，回复 `end` 退出。每次等候 30 秒。

| 搜索选项 | 可用值 |
| --- | --- |
| `--diff`、`-d` | `easy`、`normal`、`hard`、`harder`、`insane`、`demon` |
| `--demon` | `easy`、`medium`、`hard`、`insane`、`extreme`，自动按恶魔难度搜索，不能与 `--diff` 中的其他难度合用 |
| `--length`、`-l` | `tiny`、`short`、`medium`、`long`、`xl`、`platformer` |
| `--filter` | `star`、`no-star`、`featured`、`original`、`two-player`、`coins`、`epic`、`custom-song` |
| `--page`、`-p` | 从 `1` 开始的页码，默认 `1` |

选项与值之间使用 `=`。难度、长度和标签可用英文逗号分隔，例如 `-d=hard,harder -l=medium,long`。默认只搜索有星关卡，添加 `--filter=no-star` 可纳入未评级关卡。发送歌曲需要协议端支持群文件。

## 本地进度

| 指令 | 效果 |
| --- | --- |
| `#GD register` | 为当前聊天用户创建本地记录 |
| `#GD update <关卡ID> <进度>` | 通过 JDash 确认关卡存在后，记录或更新进度。输入 1–100 的整数，可带百分号，例如 `#GD update 10565740 75` |
| `#GD remove <关卡ID>` | 删除该关卡的本地记录 |
| `#GD b20` | 用本地进度和 GDDL 评级生成 B20 卡片 |
| `#GD unregister` | 注销并删除全部本地进度。有记录时需本人在 30 秒内回复 `确认` 或 `yes`，回复 `取消` 或 `no` 可终止 |

## GDDL 账号

`#GDDL bind <用户名或ID>` 绑定当前聊天用户的 GDDL 账号。每人只能绑定一个，换绑前先用 `#GDDL unbind` 解除。`#GDDL b20` 查询绑定账号，`#GDDL b20 <用户名或ID>` 可直接查询其他账号。

### B20 如何计算

- `#GD b20` 基于自己登记的进度。未取得评级的关卡会跳过并提示数量。登记本地进度不会向 GDDL 提交成绩。
- `#GDDL b20` 从 GDDL 的 `beaten` 和 `beating` 提交中筛选有评级的关卡。同一关卡只保留最高进度。
- 单关分数为 `rt = rating^E × (进度 / 100)^1.5`。`rating` 使用原始小数评级，`E` 默认 `1.5`。卡片中的 `25(25.33)` 同时展示取整与原始评级。
- 两种查询均取最高 20 项的平均分，不足 20 项按实际数量计算。默认展示前 5 项，追加 `--all` 或 `-a` 最多展示 20 项，例如 `#GDDL b20 --all`。

## 配置

首次加载将[默认配置](src/main/resources/config.properties)提取到 `gd/config.properties`，保留已有文件。可参考[配置示例](config.properties.example)，修改后重载插件。下表的时间单位均为秒。

| 配置键 | 默认值 | 作用 |
| --- | --- | --- |
| `http.proxy` | 空 | GDDL、头像、缩略图和歌曲信息请求使用的代理，格式为 `host:port`，不支持认证 |
| `http.connect-timeout` | `8` | 连接超时，范围 1–120 |
| `http.request-timeout` | `15` | 请求超时，范围 1–300 |
| `http.retries` | `1` | 首次请求后的重试次数，范围 0–5 |
| `http.user-agent` | `NullBot-GD/1.0` | HTTP User-Agent |
| `cache-ttl` | `600` | GDDL、B20 与缩略图缓存，至少 30 |
| `gddl.tier-cache-ttl` | `86400` | 已评级关卡缓存，范围 60 秒至 30 天 |
| `gddl.unrated-cache-ttl` | `3600` | 未评级或未收录关卡缓存，范围 60 秒至 7 天 |
| `score.tier-exponent` | `1.5` | 评级指数 `E`，范围 1–3，取 `2` 时按平方计算 |
| `gddl.api-base` | `https://gdladder.com/api` | GDDL API 基址 |
| `gddl.avatar-base` | `https://cdn.gdladder.com/avatars/` | GDDL 头像地址前缀 |
| `thumbnail.base` | `https://levelthumbs.prevter.me/thumbnail/` | 社区缩略图地址前缀 |

上述 `http.*` 配置不影响 JDash 发出的关卡搜索和基础信息请求。

## 数据与资源

插件目录下的 `gd/gd.db` 是独立 SQLite 数据库，保存本地注册用户、关卡名称、作者快照与进度。`gd/gddl-bindings.properties` 保存 GDDL 绑定。备份时同时保存这两个文件和配置。
