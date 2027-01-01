package com.zincoid.nullbot.console.service;

import com.zincoid.nullbot.api.model.GroupView;
import com.zincoid.nullbot.api.model.UserView;
import com.zincoid.nullbot.core.bot.account.BotNameResolver;
import com.zincoid.nullbot.core.bot.account.BotSessionHolder;
import com.zincoid.nullbot.core.module.identity.ChatIds;
import com.zincoid.nullbot.core.module.identity.GroupService;
import com.zincoid.nullbot.core.module.identity.UserService;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.spi.port.BotClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 为控制台批量查询群名和用户名，解析会话显示名称。
 * <p>Looks up stored group and user names and resolves chat display names for the console.</p>
 */
@Service
@RequiredArgsConstructor
public class ChatNameService {

    private final BotNameResolver nameResolver;
    private final GroupService groupService;
    private final UserService userService;
    private final BotSessionHolder sessionHolder;

    /**
     * 优先使用本地名称，缺失时查询平台，仍不可用时显示 ID。
     * <p>Prefers stored names, then platform names, falling back to ids.</p>
     *
     * @param chatIds the composite chat ids
     * @return the display names keyed by composite chat id
     */
    public Map<String, String> resolve(List<String> chatIds) {
        if (chatIds.isEmpty()) return Map.of();

        Map<String, String> names = new HashMap<>();
        groupNames(rawIds(chatIds, ChatType.GROUP))
                .forEach((id, name) -> names.put(ChatIds.ofGroup(id), name));
        userNames(rawIds(chatIds, ChatType.PRIVATE))
                .forEach((id, name) -> names.put(ChatIds.ofPrivate(id), name));

        BotSessionHolder.Session session = sessionHolder.current();
        BotClient client = session == null ? null : session.client();
        for (String chatId : chatIds) {
            names.put(chatId, displayName(chatId, names.get(chatId), client));
        }
        return names;
    }

    /**
     * 批量查询本地群名。
     * <p>Looks up stored group names without contacting the platform.</p>
     *
     * @param ids the raw group ids
     * @return the non-null names keyed by group id
     */
    public Map<String, String> groupNames(List<String> ids) {
        if (ids.isEmpty()) return Map.of();
        Map<String, String> names = new HashMap<>();
        for (GroupView group : groupService.findAll(ids)) {
            if (group.name() != null) {
                names.put(group.id(), group.name());
            }
        }
        return names;
    }

    /**
     * 批量查询本地用户名。
     * <p>Looks up stored user names without contacting the platform.</p>
     *
     * @param ids the raw user ids
     * @return the non-null names keyed by user id
     */
    public Map<String, String> userNames(List<String> ids) {
        if (ids.isEmpty()) return Map.of();
        Map<String, String> names = new HashMap<>();
        for (UserView user : userService.findAll(ids)) {
            if (user.name() != null) {
                names.put(user.id(), user.name());
            }
        }
        return names;
    }

    private String displayName(String chatId, String stored, BotClient client) {
        String rawId = ChatIds.rawId(chatId);
        if (rawId == null || rawId.isBlank()) return chatId;
        if (stored != null && !stored.isBlank() && !stored.equals(rawId)) {
            return stored;
        }
        if (client == null) return rawId;
        return ChatIds.type(chatId) == ChatType.GROUP
                ? nameResolver.groupName(client, rawId)
                : nameResolver.userName(client, rawId);
    }

    private static List<String> rawIds(List<String> chatIds, ChatType type) {
        return chatIds.stream()
                .filter(chatId -> ChatIds.type(chatId) == type)
                .map(ChatIds::rawId)
                .filter(id -> !id.isBlank())
                .distinct()
                .toList();
    }
}
