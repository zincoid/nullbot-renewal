# plugin-pubg

地图插件 `pubg` 提供六张 PUBG 资源地图，图片随插件分发。

## 指令

`#PUBG` 的别名为 `#吃鸡地图`。仅限群聊，最低权限为 `NORMAL`。不带参数时列出全部地图与拼音首字母。`#PUBG 艾伦格` 和 `#PUBG alg` 会发送同一张地图，首字母不区分大小写。

| 地图 | 首字母 | 文件 |
| --- | --- | --- |
| 艾伦格 | `alg` | `Erangel.png` |
| 米拉玛 | `mlm` | `Miramar.png` |
| 维寒迪 | `whd` | `Vikendi.png` |
| 帝斯顿 | `dsd` | `Deston.png` |
| 荣都 | `rd` | `Rondo.png` |
| 泰戈 | `tg` | `Tiger.png` |

## 数据与资源

加载时将[随包地图](src/main/resources/)提取到插件目录下的 `pubg/`，已有同名文件会保留。无需配置文件。发图使用本地文件 URI，独立部署的协议端需能读取相同路径。
