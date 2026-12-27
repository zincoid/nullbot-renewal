package com.zincoid.nullbot.api.i18n;

/**
 * 内置指令和插件共用的提示文案。
 * <p>Messages shared by built-in commands and plugins.</p>
 */
public enum CmdText implements LocalizedText {

    HELP_UNAVAILABLE("暂无帮助", "No help available"),
    CMD_UNSUPPORTED_GROUP_MSG("指令不支持群消息事件", "Command does not support group message events"),
    CMD_UNSUPPORTED_PRIVATE_MSG("指令不支持私聊消息事件", "Command does not support private message events"),

    ARG_MISSING("缺少参数", "Missing argument"),
    ARG_MALFORMED("参数格式错误", "Malformed argument"),
    ARG_MISSING_OPTION_WITH_ALIAS("缺少选项：--%s / -%s", "Missing option: --%s / -%s"),
    ARG_MISSING_OPTION("缺少选项：--%s", "Missing option: --%s"),

    NO_IMAGES("没有图片", "No images"),
    QUOTE_NOT_FOUND("语录不存在：%d", "Quote not found: %d"),
    NO_QUOTES("没有语录", "No quotes"),

    PAGE_HEADER("[%s] 🔍 共 %d 个结果", "[%s] 🔍 %d results"),
    PAGE_FOOTER("""
            [第 %d/%d 页，每页 %d 条]
            操作：Up / Down / End
            选择：发送序号""", """
            [Page %d/%d, %d per page]
            Controls: Up / Down / End
            Select: send the number"""),
    PAGE_TOP("💦 已经到顶了", "💦 Already at the top"),
    PAGE_BOTTOM("💦 已经到底了", "💦 Already at the bottom"),
    PAGE_END("⛔️ 查询结束", "⛔️ Query ended"),
    PAGE_TIMEOUT("⏳ 操作超时，查询结束", "⏳ Timed out; query ended"),
    PAGE_INVALID("❌ 无效序号：%s", "❌ Invalid index: %s");

    private final String zh;
    private final String en;

    CmdText(String zh, String en) {
        this.zh = zh;
        this.en = en;
    }

    @Override
    public String getZh() {
        return zh;
    }

    @Override
    public String getEn() {
        return en;
    }
}
