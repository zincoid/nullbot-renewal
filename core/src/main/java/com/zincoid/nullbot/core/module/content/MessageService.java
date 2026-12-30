package com.zincoid.nullbot.core.module.content;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.core.module.config.ChatAiSettingsResolver;
import com.zincoid.nullbot.core.module.config.ConfigKey;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.module.identity.ChatIds;
import com.zincoid.nullbot.core.module.identity.IdentityValidation;
import com.zincoid.nullbot.core.platform.persistence.enums.MessageRole;
import com.zincoid.nullbot.core.platform.persistence.enums.MessageStatus;
import com.zincoid.nullbot.core.platform.persistence.mapper.MessageMapper;
import com.zincoid.nullbot.core.platform.persistence.po.Attachment;
import com.zincoid.nullbot.core.platform.persistence.po.Message;
import com.zincoid.nullbot.core.platform.runtime.ChatLocks;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * 按会话记录消息、维护历史窗口和压缩状态。
 * <p>Maintains per-chat message history, windows and compaction status.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MessageService {

    private static final int DELETE_BATCH_SIZE = 256;

    private final MessageMapper messageMapper;
    private final ConfigService configService;
    private final AttachmentService attachmentService;
    private final ApplicationEventPublisher eventPublisher;
    private final ChatAiSettingsResolver settings;
    private final TransactionTemplate transactions;
    private final ChatLocks locks = new ChatLocks();

    public Message find(String chatId, String externalId) {
        IdentityValidation.requireId(externalId, "externalId");
        Message row = messageMapper.selectOne(inChat(chatId).eq(Message::getExternalId, externalId));
        return row != null && externalId.equals(row.getExternalId()) && belongsTo(row, chatId) ? row : null;
    }

    public Message findRecord(String chatId, long recordId) {
        ChatIds.requireTarget(chatId);
        Message row = messageMapper.selectById(recordId);
        return row != null && belongsTo(row, chatId) ? row : null;
    }

    /**
     * 协议只能按平台消息号撤回，历史中必须能唯一定位到当前会话。
     * <p>Allows an ID-only recall only when the retained history identifies this chat unambiguously.</p>
     */
    public boolean canRecall(String chatId, String externalId) {
        List<Message> matches = messageMapper.selectList(Wrappers.lambdaQuery(Message.class)
                .select(Message::getChatType, Message::getTargetId, Message::getExternalId)
                .eq(Message::getExternalId, externalId)
                .last("LIMIT 2"));
        return matches.size() == 1 && externalId.equals(matches.getFirst().getExternalId())
                && belongsTo(matches.getFirst(), chatId);
    }

    /**
     * 在会话锁内执行一段有返回值的组合操作，同一会话的操作互斥，异常原样抛出。
     * <p>Runs an operation under the chat lock and propagates its exceptions.</p>
     *
     * @param chatId chat identifier
     * @param action the operation to run
     * @param <T>    the result type
     * @return the result of the operation
     */
    public <T> T callLocked(String chatId, Supplier<T> action) {
        return locks.call(chatId, action);
    }

    /**
     * 记录消息并裁剪历史，开启情景记忆时保留待压缩的已读消息。
     * <p>Records a message and protects pending summaries when episodic memory is enabled.</p>
     *
     * @param message the message to record
     * @return true for a new record with a generated id, false for a redelivered user message
     */
    public boolean record(Message message) {
        if (message == null) throw BotException.invalid("Missing key: message");
        if (message.getId() != null) throw BotException.invalid("Message already has a record id");
        if (message.getChatType() == null) throw BotException.invalid("Missing key: chatType");
        IdentityValidation.requireId(message.getTargetId(), "targetId");
        IdentityValidation.requireId(message.getExternalId(), "externalId");
        IdentityValidation.requireId(message.getSenderId(), "senderId");
        if (message.getSenderName() == null) throw BotException.invalid("Missing key: senderName");
        if (message.getSenderName().length() > 256) throw BotException.invalid("Sender name exceeds 256 characters");
        if (message.getRole() == null) throw BotException.invalid("Missing key: role");
        if (message.getContent() == null || message.getContent().isEmpty()) {
            throw BotException.invalid("Missing content");
        }
        if (message.getStatus() == null) {
            message.setStatus(MessageStatus.UNREAD);
        }
        if (message.getReasoning() != null && message.getReasoning().isEmpty()) {
            message.setReasoning(null);
        }
        String chatId = ChatIds.of(message.getChatType(), message.getTargetId());
        RecordResult result = callLocked(chatId, () -> insertAndTrim(chatId, message));
        if (result == RecordResult.TRIM_BLOCKED) {
            try {
                eventPublisher.publishEvent(new MessageTrimBlockedEvent(chatId));
            } catch (RuntimeException e) {
                log.warn("Failed to publish trim blocked event: chat={}", chatId, e);
            }
        }
        return result != RecordResult.DUPLICATE;
    }

    /**
     * 在锁外下载附件，仅在原消息仍属于该会话和发送者时保存。
     * <p>Downloads outside the chat lock and attaches the file only if the message still has the same owner.</p>
     *
     * @param message  recorded message
     * @param url      media source URL
     * @param original original filename, nullable
     */
    public void attach(Message message, String url, String original) {
        String chatId = ChatIds.of(message.getChatType(), message.getTargetId());
        long recordId = message.getId();
        Attachment attachment = attachmentService.download(recordId, url, original);
        boolean saved = false;
        try {
            saved = callLocked(chatId, () -> {
                Message owner = findRecord(chatId, recordId);
                if (owner == null || !message.getSenderId().equals(owner.getSenderId())) return false;
                attachmentService.insert(attachment);
                return true;
            });
        } finally {
            if (!saved) {
                attachmentService.discard(attachment);
            }
        }
    }

    // ════ Window ══════════════════

    /**
     * 读取消息保留窗口大小，拒绝非正数。
     * <p>Reads the configured retention window and rejects nonpositive sizes.</p>
     *
     * @return the number of messages to retain
     * @throws BotException if the configured value is invalid
     */
    public int windowSize() {
        int size = configService.getInt(ConfigKey.MESSAGE_HISTORY_MAX_LENGTH);
        if (size <= 0) throw BotException.invalid("Malformed value: " + size);
        return size;
    }

    /**
     * 返回会话最近的消息，按时间正序。
     * <p>Returns the newest messages of the chat in chronological order.</p>
     *
     * @param chatId chat identifier
     * @return the chat window, oldest first
     */
    public List<Message> window(String chatId) {
        List<Message> newest = messageMapper.selectList(inChat(chatId)
                .orderByDesc(Message::getCreatedAt)
                .orderByDesc(Message::getId)
                .last("LIMIT " + windowSize()));
        Collections.reverse(newest);
        return newest;
    }

    // ════ Status ══════════════════

    /**
     * 按时间顺序读取已读且未压缩的消息。
     * <p>Reads all messages marked as read and awaiting compaction.</p>
     *
     * @param chatId chat identifier
     * @return the matching messages in chronological order
     */
    public List<Message> getRead(String chatId) {
        return getRead(chatId, Integer.MAX_VALUE);
    }

    /**
     * 从最早的已读消息开始读取待压缩批次。
     * <p>Reads a bounded batch of messages awaiting compaction, oldest first.</p>
     *
     * @param chatId chat identifier
     * @param limit  maximum batch size, with nonpositive values yielding an empty batch
     * @return the matching messages in chronological order
     */
    public List<Message> getRead(String chatId, int limit) {
        if (limit <= 0) return List.of();
        return messageMapper.selectList(inChat(chatId)
                .eq(Message::getStatus, MessageStatus.READ)
                .orderByAsc(Message::getCreatedAt)
                .orderByAsc(Message::getId)
                .last("LIMIT " + limit));
    }

    /**
     * 返回会话中尚未压缩的消息，按时间正序。
     * <p>Returns the uncompacted messages of the chat in chronological order.</p>
     *
     * @param chatId chat identifier
     * @return the uncompacted messages, oldest first
     */
    public List<Message> getUncompacted(String chatId) {
        return messageMapper.selectList(inChat(chatId)
                .ne(Message::getStatus, MessageStatus.COMPACTED)
                .orderByAsc(Message::getCreatedAt)
                .orderByAsc(Message::getId));
    }

    /**
     * 只将未读消息标为已读，保留已经压缩的状态。
     * <p>Marks unread messages as read while preserving the state of compacted messages.</p>
     *
     * @param ids message identifiers
     */
    public void markRead(Collection<Long> ids) {
        updateStatus(ids, MessageStatus.UNREAD, MessageStatus.READ);
    }

    /**
     * 将已读消息标记为已压缩，未读的消息不变。
     * <p>Marks read messages as compacted; unread messages are unchanged.</p>
     *
     * @param ids the message ids
     * @return the number of messages that changed state
     */
    public int markCompacted(Collection<Long> ids) {
        return updateStatus(ids, MessageStatus.READ, MessageStatus.COMPACTED);
    }

    /**
     * 按最后消息时间倒序列出有历史消息的会话。
     * <p>Lists chats in descending order of their latest retained message time.</p>
     *
     * @return message counts and last message times by chat
     */
    public List<ChatSummary> chats() {
        return messageMapper.chats().stream()
                .map(row -> new ChatSummary(
                        ChatIds.of(row.getChatType(), row.getTargetId()),
                        row.getMessages() == null ? 0L : row.getMessages(),
                        row.getLastAt()))
                .toList();
    }

    // ════ Remove ══════════════════

    /**
     * 按 id 删除指定消息及其聊天附件。
     * <p>Deletes the given messages and their chat attachments by id.</p>
     *
     * @param ids the message ids
     * @return the number of deleted messages
     */
    public int remove(Collection<Long> ids) {
        List<Long> distinct = distinctIds(ids);
        if (distinct.isEmpty()) return 0;
        transactions.executeWithoutResult(_ -> {
            attachmentService.deleteByMessageIds(distinct);
            int deleted = messageMapper.deleteByIds(distinct);
            if (deleted != distinct.size()) throw BotException.conflict("Messages changed during deletion");
        });
        return distinct.size();
    }

    /**
     * 在会话锁内分批删除消息及其附件。
     * <p>Deletes messages and attachments in batches under the chat lock.</p>
     *
     * @param chatId chat identifier
     * @return the number of messages removed
     */
    public int clear(String chatId) {
        return callLocked(chatId, () -> {
            int removed = 0;
            while (true) {
                List<Message> batch = messageMapper.selectList(inChat(chatId)
                        .select(Message::getId)
                        .orderByAsc(Message::getId)
                        .last("LIMIT " + DELETE_BATCH_SIZE));
                if (batch.isEmpty()) break;
                removed += remove(batch.stream().map(Message::getId).toList());
                if (batch.size() < DELETE_BATCH_SIZE) break;
            }
            log.info("Chat history cleared: {}, messages={}", chatId, removed);
            return removed;
        });
    }

    private RecordResult insertAndTrim(String chatId, Message message) {
        message.setCreatedAt(LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS));
        try {
            messageMapper.insert(message);
        } catch (DataAccessException e) {
            if (!isDuplicateKey(e)) throw e;
            Message existing = find(chatId, message.getExternalId());
            if (existing == null) throw e;
            if (existing.getRole() == MessageRole.USER && message.getRole() == MessageRole.USER
                    && existing.getSenderId().equals(message.getSenderId())
                    && existing.getContent().equals(message.getContent())) {
                return RecordResult.DUPLICATE;
            }
            throw BotException.conflict("Message id conflict in " + chatId + ": " + message.getExternalId(), e);
        }
        // 消息已写入，裁剪失败不能让发送方误判为发送失败。
        try {
            if (trimMessages(chatId)) return RecordResult.TRIM_BLOCKED;
        } catch (RuntimeException e) {
            log.warn("Failed to trim history: chat={}, record={}", chatId, message.getId(), e);
        }
        return RecordResult.SAVED;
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
    private int updateStatus(Collection<Long> ids, MessageStatus from, MessageStatus to) {
        List<Long> distinct = distinctIds(ids);
        if (distinct.isEmpty()) return 0;
        return messageMapper.update(Wrappers.lambdaUpdate(Message.class)
                .in(Message::getId, distinct)
                .eq(Message::getStatus, from)
                .set(Message::getStatus, to));
    }

    /**
     * 从最旧消息开始裁剪，开启情景记忆时在第一条已读消息处停止。
     * <p>Trims oldest messages first, stopping at the first read message when episodic memory is enabled.</p>
     *
     * @param chatId chat identifier
     * @return true when trimming stopped at an uncompacted read message
     */
    private boolean trimMessages(String chatId) {
        int offset = windowSize() - 1;
        while (true) {
            List<Message> excess = messageMapper.overflow(
                    ChatIds.type(chatId), ChatIds.rawId(chatId), offset, DELETE_BATCH_SIZE);
            if (excess.isEmpty()) return false;
            boolean blocked = excess.stream().anyMatch(message -> message.getStatus() == MessageStatus.READ)
                    && settings.resolve(chatId).episodicMemory();
            List<Long> ids = excess.stream()
                    .takeWhile(message -> !blocked || message.getStatus() != MessageStatus.READ)
                    .map(Message::getId)
                    .toList();
            int removed = remove(ids);
            if (blocked || removed == 0 || excess.size() < DELETE_BATCH_SIZE) {
                return blocked;
            }
        }
    }

    private static LambdaQueryWrapper<Message> inChat(String chatId) {
        String targetId = ChatIds.requireTarget(chatId);
        return Wrappers.lambdaQuery(Message.class)
                .eq(Message::getChatType, ChatIds.type(chatId))
                .eq(Message::getTargetId, targetId);
    }

    private static boolean belongsTo(Message row, String chatId) {
        return ChatIds.of(row.getChatType(), row.getTargetId()).equals(chatId);
    }

    private static boolean isDuplicateKey(DataAccessException failure) {
        return failure instanceof DuplicateKeyException
                || (failure.getMostSpecificCause() instanceof SQLException sql
                    && sql.getMessage() != null && sql.getMessage().startsWith("[SQLITE_CONSTRAINT_UNIQUE]"));
    }

    private static List<Long> distinctIds(Collection<Long> ids) {
        if (ids == null) return List.of();
        return ids.stream().filter(Objects::nonNull).distinct().toList();
    }

    private enum RecordResult {
        SAVED, TRIM_BLOCKED, DUPLICATE
    }

    /**
     * 会话摘要：会话标识、保留消息数与最后消息时间。
     * <p>Chat summary: chat identifier, retained message count, and last message time.</p>
     *
     * @param chatId   the composite chat id
     * @param messages the retained message count
     * @param lastAt   the last message time
     */
    public record ChatSummary(String chatId, long messages, LocalDateTime lastAt) {
    }
}
