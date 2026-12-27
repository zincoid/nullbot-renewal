package com.zincoid.nullbot.plugin.hello.cmd;

import com.zincoid.nullbot.core.module.i18n.LocalizedText;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Hello 指令的回复、卡片标题与帮助文案。
 * <p>Reply, card title, and help text for the Hello command.</p>
 */
@Getter
@RequiredArgsConstructor
enum HelloText implements LocalizedText {

    GREETING("示例插件向你问好！数据：%s", "Hello from plugin! Data: %s"),
    CARD_TITLE("来自插件的问候", "Hello from plugin!"),
    HELP("""
            Hello
            发送示例消息，使用 --image 输出图片卡片。
            用法：Hello [--image|-i]
            别名：你好
            权限：>=0(normal)""", """
            Hello
            Sends a hello message, or an image card with --image.
            Usage: Hello [--image|-i]
            Aliases: 你好
            Access: >=0(normal)""");

    private final String zh;
    private final String en;
}
