package com.zincoid.nullbot.core.bot.account;

import com.zincoid.nullbot.core.module.identity.GroupService;
import com.zincoid.nullbot.core.module.identity.UserService;
import com.zincoid.nullbot.spi.event.BotEvent;
import com.zincoid.nullbot.spi.event.GroupEvent;
import com.zincoid.nullbot.spi.event.MsgEvent;
import com.zincoid.nullbot.spi.port.BotClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 在处理事件前按需登记群和用户。
 * <p>Registers missing group and user records for incoming events.</p>
 */
@Component
@RequiredArgsConstructor
public class EventIdentityRegistrar {

    private final BotNameResolver nameResolver;
    private final GroupService groupService;
    private final UserService userService;

    /**
     * 确保事件涉及的群与用户记录存在。
     * <p>Ensures the group and user records referenced by the event exist.</p>
     *
     * @param client the outbound port
     * @param event  the inbound event
     */
    public void ensure(BotClient client, BotEvent event) {
        if (event == null || client == null) return;
        if (event instanceof GroupEvent e) {
            groupService.register(e.groupId(), nameResolver.groupName(client, e.groupId()));
        }
        String name = event instanceof MsgEvent e
                && e.nickname() != null && !e.nickname().isBlank()
                ? e.nickname()
                : nameResolver.userName(client, event.userId());
        userService.register(event.userId(), name);
    }
}
