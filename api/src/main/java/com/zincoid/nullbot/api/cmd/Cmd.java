package com.zincoid.nullbot.api.cmd;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.i18n.CmdText;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.event.PrivateMsgEvent;

/**
 * 机器人指令：群聊消息与私聊消息各一个 run 槽位。
 * <p>A bot command: one run slot each for group and private message events.</p>
 */
public interface Cmd {

    int MAX_NAME_LENGTH = 128;

    /**
     * 校验主名或别名，长度按 {@link String#length()} 计算。
     * <p>Validates a command name or alias in UTF-16 code units.</p>
     *
     * @param name the name to validate
     * @return the original name
     * @throws BotException if the name is blank or exceeds {@link #MAX_NAME_LENGTH}
     */
    static String requireName(String name) {
        if (name == null || name.isBlank()) throw BotException.invalid("Missing key: cmd");
        if (name.length() > MAX_NAME_LENGTH) {
            throw BotException.invalid("Command must not exceed " + MAX_NAME_LENGTH + " characters");
        }
        return name;
    }

    /**
     * 在群聊消息事件上执行指令。
     * <p>Runs the command on a group message event.</p>
     *
     * @param ctx   the command context
     * @param event the triggering event
     * @param args  the parsed arguments
     */
    default void run(CmdContext ctx, GroupMsgEvent event, CmdArgs args) {
        throw ctx.warn(CmdText.CMD_UNSUPPORTED_GROUP_MSG);
    }

    /**
     * 在私聊消息事件上执行指令。
     * <p>Runs the command on a private message event.</p>
     *
     * @param ctx   the command context
     * @param event the triggering event
     * @param args  the parsed arguments
     */
    default void run(CmdContext ctx, PrivateMsgEvent event, CmdArgs args) {
        throw ctx.warn(CmdText.CMD_UNSUPPORTED_PRIVATE_MSG);
    }

    /**
     * 指令的规范名称，取第一个别名。
     * <p>The canonical command name, taken from the first alias.</p>
     *
     * @return the command name
     */
    default String name() {
        CmdMapping mapping = getClass().getAnnotation(CmdMapping.class);
        return mapping == null || mapping.value().length == 0
                ? getClass().getSimpleName()
                : mapping.value()[0];
    }

    /**
     * 展示给用户的帮助文本。
     * <p>Help text shown to users.</p>
     *
     * @param language the reply language
     * @return the localized help text
     */
    default String getHelp(Language language) {
        return CmdText.HELP_UNAVAILABLE.of(language);
    }

    /**
     * 指令所需限权等级。
     * <p>Required access level of the command.</p>
     *
     * @return the required access level
     */
    default Access getAccess() {
        return Access.NORMAL;
    }
}
