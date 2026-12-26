package com.zincoid.nullbot.core.module.message;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.zincoid.nullbot.core.module.config.Conf;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.module.setting.ChatSettings;
import com.zincoid.nullbot.core.platform.exception.BotException;
import com.zincoid.nullbot.core.platform.persistence.enums.MessageStatus;
import com.zincoid.nullbot.core.platform.persistence.mapper.MessageMapper;
import com.zincoid.nullbot.core.platform.persistence.po.Message;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * {@link MessageService} 的默认实现。
 * <p>Default implementation of {@link MessageService}.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MessageServiceImpl extends ServiceImpl<MessageMapper, Message> implements MessageService {

    private static final int LOCK_STRIPES = 64;
    private static final int DELETE_BATCH_SIZE = 256;

    private final ReentrantLock[] locks = initLocks();

    private final ConfigService configService;
    private final AttachmentService attachmentService;
    private final ApplicationEventPublisher eventPublisher;
    private final ChatSettings settings;

    @Override
    public Message find(String id) {
        return getById(id);
    }

    // ════ Locking ═════════════════

    @Override
    public <T> T callLocked(String chatId, Supplier<T> action) {
        ReentrantLock lock = lock(chatId);
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }

    // ════ Record ══════════════════

    @Override
    public Message record(Message message) {
        if (message == null)
            throw BotException.invalid("Missing key: message");
        if (message.getId() == null || message.getId().isBlank())
            throw BotException.invalid("Missing key: id");
        if (message.getChatId() == null || message.getChatId().isBlank())
            throw BotException.invalid("Missing key: chatId");
        if (message.getUserId() == null || message.getUserId().isBlank())
            throw BotException.invalid("Missing key: userId");
        if (message.getRole() == null)
            throw BotException.invalid("Missing key: role");
        if (message.getNickname() == null)
            throw BotException.invalid("Missing key: nickname");
        if (message.getContent() == null || message.getContent().isEmpty())
            throw BotException.invalid("Missing content");
        if (message.getStatus() == null)
            message.setStatus(MessageStatus.UNREAD);
        message.setReasoning(message.getReasoning() == null || message.getReasoning().isEmpty()
                ? null : message.getReasoning());
        String chatId = message.getChatId();
        boolean blocked = callLocked(chatId, () -> {
            message.setCreatedAt(LocalDateTime.now());
            save(message);
            log.debug("Message saved: {}", message.getId());
            return trimMessages(chatId);
        });
        if (blocked) {
            try {
                eventPublisher.publishEvent(new MessageTrimBlockedEvent(chatId));
            } catch (RuntimeException e) {
                log.warn("Failed to publish trim blocked event: {}", e.getMessage());
            }
        }
        return message;
    }

    // ════ Window ══════════════════

    @Override
    public int windowSize() {
        int size = configService.getInt(Conf.MESSAGE_HISTORY_MAX_LENGTH);
        if (size <= 0) throw BotException.invalid("Malformed value: " + size);
        return size;
    }

    @Override
    public List<Message> window(String chatId) {
        requireChatId(chatId);
        List<Message> newest = lambdaQuery()
                .eq(Message::getChatId, chatId)
                .orderByDesc(Message::getCreatedAt)
                .orderByDesc(Message::getId)
                .last("LIMIT " + windowSize())
                .list();
        Collections.reverse(newest);
        return newest;
    }

    // ════ Status ══════════════════

    @Override
    public List<Message> getRead(String chatId) {
        return getRead(chatId, Integer.MAX_VALUE);
    }

    @Override
    public List<Message> getRead(String chatId, int limit) {
        requireChatId(chatId);
        if (limit <= 0) return List.of();
        return lambdaQuery()
                .eq(Message::getChatId, chatId)
                .eq(Message::getStatus, MessageStatus.READ)
                .orderByAsc(Message::getCreatedAt)
                .orderByAsc(Message::getId)
                .last("LIMIT " + limit)
                .list();
    }

    @Override
    public List<Message> getUncompacted(String chatId) {
        requireChatId(chatId);
        return lambdaQuery()
                .eq(Message::getChatId, chatId)
                .ne(Message::getStatus, MessageStatus.COMPACTED)
                .orderByAsc(Message::getCreatedAt)
                .orderByAsc(Message::getId)
                .list();
    }

    @Override
    public void markRead(Collection<String> ids) {
        updateStatus(ids, MessageStatus.UNREAD, MessageStatus.READ);
    }

    @Override
    public int markCompacted(Collection<String> ids) {
        return updateStatus(ids, MessageStatus.READ, MessageStatus.COMPACTED);
    }

    // ════ Chats ═══════════════════

    @Override
    public List<ChatSummary> chats() {
        return baseMapper.chats().stream()
                .map(row -> new ChatSummary(
                        row.getChatId(),
                        row.getMessages() == null ? 0L : row.getMessages(),
                        row.getLastAt()))
                .toList();
    }

    // ════ Remove ══════════════════

    @Override
    public int remove(Collection<String> ids) {
        List<String> distinct = distinctIds(ids);
        if (distinct.isEmpty()) return 0;
        int removed = baseMapper.deleteByIds(distinct);
        try {
            attachmentService.deleteByMessageIds(distinct);
        } catch (RuntimeException e) {
            log.warn("Failed to delete attachments for {} messages", distinct.size(), e);
        }
        log.debug("Messages removed: {}", removed);
        return removed;
    }

    @Override
    public int clear(String chatId) {
        requireChatId(chatId);
        return callLocked(chatId, () -> {
            int removed = 0;
            while (true) {
                List<Message> batch = lambdaQuery()
                        .select(Message::getId)
                        .eq(Message::getChatId, chatId)
                        .last("LIMIT " + DELETE_BATCH_SIZE)
                        .list();
                if (batch.isEmpty()) break;
                int count = remove(batch.stream().map(Message::getId).toList());
                removed += count;
                if (count == 0 || batch.size() < DELETE_BATCH_SIZE) break;
            }
            log.info("Chat history cleared: {}, messages={}", chatId, removed);
            return removed;
        });
    }

    // ════ Helpers ═════════════════

    private static List<String> distinctIds(Collection<String> ids) {
        if (ids == null) return List.of();
        return ids.stream()
                .filter(id -> id != null && !id.isBlank())
                .distinct()
                .toList();
    }

    /**
     * 将消息从一种状态条件更新为另一种状态。
     * <p>Conditionally updates messages from one status to another.</p>
     *
     * @param ids  the message ids
     * @param from the required current status
     * @param to   the target status
     * @return the number of messages that changed state
     */
    private int updateStatus(Collection<String> ids, MessageStatus from, MessageStatus to) {
        List<String> distinct = distinctIds(ids);
        if (distinct.isEmpty()) return 0;
        LambdaUpdateWrapper<Message> update = new LambdaUpdateWrapper<>();
        update.in(Message::getId, distinct)
                .eq(Message::getStatus, from)
                .set(Message::getStatus, to);
        return baseMapper.update(null, update);
    }

    /**
     * 将会话窗口修剪至配置长度；情景记忆开启时从最旧开始删除并在已读消息处停止，关闭时可删除已读消息。
     * <p>Trims the chat window to the configured size, stopping at a read message while episodic memory is enabled and allowing read messages to be removed otherwise.</p>
     *
     * @param chatId chat identifier
     * @return true when trimming stopped at an uncompacted read message
     */
    private boolean trimMessages(String chatId) {
        int offset = windowSize() - 1;
        while (true) {
            List<Message> excess = baseMapper.overflow(chatId, offset, DELETE_BATCH_SIZE);
            if (excess.isEmpty()) return false;
            boolean blocked = excess.stream().anyMatch(message -> message.getStatus() == MessageStatus.READ)
                    && settings.get(chatId).episodicMemory();
            List<String> ids = excess.stream()
                    .takeWhile(message -> !blocked || message.getStatus() != MessageStatus.READ)
                    .map(Message::getId)
                    .toList();
            int removed = remove(ids);
            if (blocked || removed == 0 || excess.size() < DELETE_BATCH_SIZE) return blocked;
        }
    }

    /**
     * 选择会话对应的条带锁。
     * <p>Selects the striped lock for the chat.</p>
     *
     * @param chatId chat identifier
     * @return the striped lock
     */
    private ReentrantLock lock(String chatId) {
        int hash = chatId == null ? 0 : chatId.hashCode();
        return locks[Math.floorMod(hash, locks.length)];
    }

    /**
     * 创建固定数量的条带锁。
     * <p>Creates the fixed set of striped locks.</p>
     *
     * @return the striped locks
     */
    private static ReentrantLock[] initLocks() {
        ReentrantLock[] locks = new ReentrantLock[LOCK_STRIPES];
        for (int i = 0; i < locks.length; i++) locks[i] = new ReentrantLock();
        return locks;
    }

    /**
     * 校验会话标识。
     * <p>Validates the chat identifier.</p>
     *
     * @param chatId chat identifier
     */
    private static void requireChatId(String chatId) {
        if (chatId == null || chatId.isBlank())
            throw BotException.invalid("Missing key: chatId");
    }
}
