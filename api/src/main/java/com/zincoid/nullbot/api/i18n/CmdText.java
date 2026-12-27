package com.zincoid.nullbot.api.i18n;

/**
 * 指令的默认帮助、参数错误与分页提示。
 * <p>Default command help, argument errors and paging prompts.</p>
 */
public enum CmdText implements LocalizedText {

    HELP_UNAVAILABLE("暂无帮助", "No help available"),
    CMD_UNSUPPORTED_GROUP_MSG("指令不支持群消息事件", "Command does not support group message events"),
    CMD_UNSUPPORTED_PRIVATE_MSG("指令不支持私聊消息事件", "Command does not support private message events"),

    ARG_MISSING("缺少参数", "Missing argument"),
    ARG_MALFORMED("参数格式错误", "Malformed argument"),
    ARG_MISSING_OPTION_WITH_ALIAS("缺少选项：--%s / -%s", "Missing option: --%s / -%s"),
    ARG_MISSING_OPTION("缺少选项：--%s", "Missing option: --%s"),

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
