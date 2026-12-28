package com.zincoid.nullbot.core.bot.command;

import com.zincoid.nullbot.api.cmd.Cmd;
import com.zincoid.nullbot.api.cmd.CmdContext;
import com.zincoid.nullbot.api.cmd.CmdException;
import com.zincoid.nullbot.api.input.InputOperations;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.core.bot.account.EventIdentityRegistrar;
import com.zincoid.nullbot.core.bot.command.handler.CmdChain;
import com.zincoid.nullbot.core.bot.command.handler.CmdHandler;
import com.zincoid.nullbot.core.module.i18n.LanguageService;
import com.zincoid.nullbot.core.module.i18n.Text;
import com.zincoid.nullbot.core.module.identity.GroupService;
import com.zincoid.nullbot.core.module.identity.UserService;
import com.zincoid.nullbot.spi.event.GroupEvent;
import com.zincoid.nullbot.spi.event.MsgEvent;
import com.zincoid.nullbot.spi.port.BotClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 分发解析后的指令请求并运行处理器链。
 * <p>Dispatches parsed command requests and runs them through the handler chain.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CmdDispatcher {

    private final CmdRegistry registry;
    private final CmdParser parser;
    private final List<CmdHandler> handlers;
    private final InputOperations inputs;
    private final LanguageService languageService;
    private final EventIdentityRegistrar identityRegistrar;
    private final GroupService groupService;
    private final UserService userService;

    // ════ Dispatch ════════════════

    /**
     * 入站消息解析为指令时进行分发。
     * <p>Dispatches an inbound message when it parses as a command.</p>
     *
     * @param client the outbound port
     * @param event  the inbound message event
     */
    public void dispatch(BotClient client, MsgEvent event) {
        CmdRequest request = parser.parse(event);
        if (request != null) {
            dispatch(client, event, request, true);
        }
    }

    /**
     * 按显式请求分发指令处理链，可选择是否执行权限校验。
     * <p>Dispatches an explicit command request through the handler chain with optional access checks.</p>
     *
     * @param client      the outbound port
     * @param event       the inbound message event
     * @param request     the explicit command request
     * @param checkAccess whether to run access checks
     */
    public void dispatch(BotClient client, MsgEvent event, CmdRequest request, boolean checkAccess) {
        Cmd cmd = registry.get(request.name());
        if (cmd == null) {
            log.info("Unknown command: {}", request.name());
            return;
        }
        identityRegistrar.ensure(client, event);
        if (!enabled(event)) {
            log.info("Command disabled: {}", request.name());
            return;
        }
        CmdContext ctx = new CmdContext(
                client, inputs, event, cmd,
                request.params(), language(event), checkAccess
        );
        log.info("Command start: {}", request.name());
        try {
            new CmdChain(handlers, ctx).next();
        } catch (CmdException e) {
            switch (e.kind()) {
                case INFO -> {
                    log.info("Cmd info: {}", e.getMessage());
                    ctx.send(e.getMessage());
                }
                case WARN -> {
                    log.warn("Cmd warning: {}", e.getMessage());
                    ctx.send(Text.CMD_WARN, e.getMessage());
                }
            }
        } catch (Exception e) {
            log.error("Cmd fatal: {}", e.getMessage(), e);
            ctx.send(Text.CMD_ERROR, e.getMessage());
        }
        log.info("Command done: {}", request.name());
    }

    // ════ Helpers ═════════════════

    private boolean enabled(MsgEvent event) {
        return event instanceof GroupEvent e
                ? groupService.isCmdEnabled(e.groupId())
                : userService.isPrivateCmdEnabled(event.userId());
    }

    private Language language(MsgEvent event) {
        return event instanceof GroupEvent e
                ? languageService.group(e.groupId())
                : languageService.defaultLanguage();
    }
}
