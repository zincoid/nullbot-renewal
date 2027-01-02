package com.zincoid.nullbot.adapter.stdin;

import com.zincoid.nullbot.spi.SpiException;
import com.zincoid.nullbot.spi.model.GroupInfo;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.model.MsgDetail;
import com.zincoid.nullbot.spi.model.UserInfo;
import com.zincoid.nullbot.spi.port.BotClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Stdin 出站适配器：在终端输出机器人操作，并在内存中记录消息。
 * <p>Stdin outbound adapter: logs bot actions to the terminal and keeps messages in memory.
 */
@Slf4j
@Component
public class StdinClient implements BotClient {

    public static final String SELF_ID = "1";
    public static final String SELF_NICKNAME = "stdin-bot";
    public static final String USER_ID = "2";
    public static final String USER_NICKNAME = "tester";
    public static final String ADMIN_ID = "3";
    public static final String GROUP_ID = "100";

    private final Map<String, MsgDetail> messages = new ConcurrentHashMap<>();
    private final String sessionPrefix = UUID.randomUUID() + ":";
    private final AtomicLong nextSequence = new AtomicLong(1);

    // ════ Messaging ═══════════════

    @Override
    public String sendGroupMsg(String groupId, MsgContent content) {
        log.info("Send group message to {}: {}", groupId, StdinMapper.toStdin(content));
        return record(SELF_ID, content);
    }

    @Override
    public String sendPrivateMsg(String userId, MsgContent content) {
        log.info("Send private message to {}: {}", userId, StdinMapper.toStdin(content));
        return record(SELF_ID, content);
    }

    @Override
    public MsgDetail getMsg(String messageId) {
        MsgDetail msg = messages.get(messageId);
        if (msg == null) throw SpiException.failure("Unknown message id: " + messageId);
        return msg;
    }

    @Override
    public void recall(String messageId) {
        MsgDetail msg = messages.remove(messageId);
        if (msg == null) throw SpiException.failure("Unknown message id: " + messageId);
        log.info("Recall message {}", messageId);
    }

    // ════ Files ═══════════════════

    @Override
    public void sendGroupFile(String groupId, String url, String name) {
        log.info("Send group file to {}: {} ({})", groupId, name, url);
        record(SELF_ID, MsgContent.of("[file " + name + "] " + url));
    }

    @Override
    public void sendPrivateFile(String userId, String url, String name) {
        log.info("Send private file to {}: {} ({})", userId, name, url);
        record(SELF_ID, MsgContent.of("[file " + name + "] " + url));
    }

    // ════ Poke ════════════════════

    @Override
    public void pokeGroup(String groupId, String userId) {
        log.info("Poke {} in group {}", userId, groupId);
    }

    @Override
    public void pokePrivate(String userId) {
        log.info("Poke {} in private chat", userId);
    }

    // ════ Mute ════════════════════

    @Override
    public void mute(String groupId, String userId, int seconds) {
        log.info("Mute {} in group {} for {}s", userId, groupId, seconds);
    }

    // ════ Info ════════════════════

    @Override
    public UserInfo getLoginInfo() {
        return new UserInfo(SELF_ID, SELF_NICKNAME, null);
    }

    @Override
    public UserInfo getUserInfo(String userId) {
        return new UserInfo(userId, nickname(userId), null);
    }

    @Override
    public GroupInfo getGroupInfo(String groupId) {
        return new GroupInfo(groupId, "group-" + groupId);
    }

    @Override
    public List<UserInfo> getGroupMembers(String groupId) {
        return List.of(
                getLoginInfo(),
                getUserInfo(USER_ID),
                getUserInfo(ADMIN_ID)
        );
    }

    String record(String userId, MsgContent content) {
        String id = messageId(Long.toString(nextSequence.getAndIncrement()));
        messages.put(id, new MsgDetail(id, userId, nickname(userId), content));
        return id;
    }

    String messageId(String sequence) {
        // Keep message ids unique across restarts
        return sessionPrefix + sequence;
    }

    private static String nickname(String userId) {
        if (SELF_ID.equals(userId)) return SELF_NICKNAME;
        if (USER_ID.equals(userId)) return USER_NICKNAME;
        return "user-" + userId;
    }
}
