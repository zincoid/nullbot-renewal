package com.zincoid.nullbot.core.bot.command.handler;

import com.zincoid.nullbot.api.cmd.CmdContext;
import com.zincoid.nullbot.core.module.i18n.DurationText;
import com.zincoid.nullbot.core.module.i18n.Text;
import com.zincoid.nullbot.core.module.rule.CmdDisableService;
import com.zincoid.nullbot.core.platform.persistence.po.CmdDisable;
import com.zincoid.nullbot.spi.event.GroupEvent;
import com.zincoid.nullbot.spi.event.MsgEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 禁用拦截处理器：在执行前拦截被禁用的指令。
 * <p>Disable handler: blocks disabled commands before execution.</p>
 */
@Slf4j
@Order(4)
@Component
@RequiredArgsConstructor
public class DisableRuleCheckHandler implements CmdHandler {

    private final CmdDisableService cmdDisableService;

    @Override
    public void handle(CmdContext ctx, CmdChain chain) {
        CmdDisable rule = effective(ctx.event(), ctx.cmd().name());
        if (rule == null) {
            chain.next();
            return;
        }
        log.info("Command disabled: cmd={}, user={}, expires={}",
                ctx.cmd().name(), ctx.event().userId(), rule.getExpiresAt());
        Text text = CmdDisableService.WHOLE_GROUP.equals(rule.getUserId())
                ? Text.DISABLE_NOTICE_GROUP
                : Text.DISABLE_NOTICE_USER;
        ctx.send(text, DurationText.disableState(ctx.language(), rule.getExpiresAt()));
    }

    private CmdDisable effective(MsgEvent event, String cmd) {
        if (event instanceof GroupEvent e) {
            CmdDisable personal = cmdDisableService.findGroup(e.groupId(), event.userId(), cmd);
            if (personal != null) return personal;
            return cmdDisableService.findGroup(e.groupId(), CmdDisableService.WHOLE_GROUP, cmd);
        }
        return cmdDisableService.findPrivate(event.userId(), cmd);
    }
}
