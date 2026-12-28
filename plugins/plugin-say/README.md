# plugin-say

语录插件 `say` 将宿主收藏的语录渲染成 PNG 卡片。

## 指令

`#Say` 的别名为 `#说`。仅限群聊，最低权限为 `NORMAL`。

| 示例 | 效果 |
| --- | --- |
| `#Say` | 从全部语录中随机抽一条 |
| `#Say @用户` 或 `#Say 12345` | 从指定用户的语录中随机抽一条 |
| `#Say --id=8` 或 `#Say -i=8` | 发送 ID 为 8 的语录卡片 |

优先按语录 ID 查询。未指定 ID 时，优先使用消息中第一个被提及的用户，再读取位置参数中的用户 ID。

## 数据与资源

引用纯文本消息发送 `#Save` 保存语录。可用 `#Get quot 8` 取回原文、`#Quote` 随机发送一条语录。删除使用 `#Delete quot 8`，最低权限为 `MANAGER`。

插件直接使用宿主语录库，无需单独配置。作者头像无法获取时会省略。卡片使用 Noto Serif CJK SC 字体，遵循[随附的 OFL](src/main/resources/fonts/NotoSerifCJKsc-OFL.txt)。
