package com.zincoid.nullbot.core.module.content;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.http.HttpService;
import com.zincoid.nullbot.core.platform.persistence.mapper.AttachmentMapper;
import com.zincoid.nullbot.core.platform.persistence.po.Attachment;
import com.zincoid.nullbot.core.platform.storage.FileStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 管理消息附件及其本地文件。
 * <p>Stores message attachments and manages their local files.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AttachmentService {

    private final AttachmentMapper attachmentMapper;
    private final FileStorage fileStorage;
    private final HttpService http;

    public Attachment find(Long id) {
        return attachmentMapper.selectById(id);
    }

    /**
     * 从 URL 下载附件并保存为指定消息的附件。
     * <p>Downloads an attachment from a URL and stores it under the given message.</p>
     *
     * @param messageId owning message id
     * @param userId    uploader platform user id
     * @param url       source URL
     * @param original  original filename, null falls back to unnamed
     * @return the persisted record with generated id
     */
    public Attachment save(String messageId, String userId, String url, String original) {
        if (messageId == null || messageId.isBlank()) throw BotException.invalid("Missing key: messageId");
        if (userId == null || userId.isBlank()) throw BotException.invalid("Missing key: userId");
        FileStorage.StoredFile saved;
        try {
            saved = fileStorage.saveDownload(original, http.open(url));
        } catch (IOException e) {
            throw BotException.internal("Failed to store attachment: " + original, e);
        }
        Attachment attachment = Attachment.builder()
                .messageId(messageId)
                .userId(userId)
                .original(saved.original())
                .stored(saved.stored())
                .size(saved.size())
                .createdAt(LocalDateTime.now())
                .build();
        try {
            attachmentMapper.insert(attachment);
        } catch (RuntimeException e) {
            fileStorage.deleteQuietly(saved.stored());
            throw BotException.internal("Failed to save attachment record: " + saved.original(), e);
        }
        log.debug("Attachment saved: {}", attachment.getId());
        return attachment;
    }

    public byte[] read(Attachment attachment) {
        if (attachment == null) throw BotException.invalid("Missing key: attachment");
        try {
            return fileStorage.read(attachment.getStored());
        } catch (IOException e) {
            throw BotException.internal("Failed to read attachment: " + attachment.getStored(), e);
        }
    }

    public Path path(Attachment attachment) {
        if (attachment == null) throw BotException.invalid("Missing key: attachment");
        return fileStorage.path(attachment.getStored());
    }

    public List<Attachment> listByMessageId(String messageId) {
        return attachmentMapper.selectList(byMessage(messageId));
    }

    public List<Long> idsByMessageId(String messageId) {
        return attachmentMapper.<Number>selectObjs(byMessage(messageId).select(Attachment::getId))
                .stream()
                .map(Number::longValue)
                .toList();
    }

    /**
     * 按附件 ID 升序返回消息关联的本地文件 URI。
     * <p>Returns local file URIs for a message in ascending attachment ID order.</p>
     *
     * @param messageId source message identifier
     * @return the ordered file URIs
     */
    public List<String> urisByMessageId(String messageId) {
        return attachmentMapper.<String>selectObjs(byMessage(messageId).select(Attachment::getStored))
                .stream()
                .map(fileStorage::uri)
                .toList();
    }

    /**
     * 按消息统计附件数量，结果只包含有附件的消息。
     * <p>Counts attachments for each requested message that has at least one.</p>
     *
     * @param messageIds message identifiers to include
     * @return attachment counts keyed by message ID
     */
    public Map<String, Long> countByMessageIds(Collection<String> messageIds) {
        if (messageIds == null || messageIds.isEmpty()) return Map.of();
        return attachmentMapper.selectList(Wrappers.lambdaQuery(Attachment.class)
                .select(Attachment::getMessageId)
                .in(Attachment::getMessageId, messageIds))
                .stream()
                .collect(Collectors.groupingBy(Attachment::getMessageId, Collectors.counting()));
    }

    /**
     * 批量删除指定消息的附件及其磁盘文件。
     * <p>Deletes the attachments of the given messages and their stored files in a batch.</p>
     *
     * @param messageIds owning message ids
     */
    public void deleteByMessageIds(Collection<String> messageIds) {
        if (messageIds == null || messageIds.isEmpty()) return;
        List<Attachment> attachments = attachmentMapper.selectList(Wrappers.lambdaQuery(Attachment.class)
                .select(Attachment::getId, Attachment::getStored)
                .in(Attachment::getMessageId, messageIds));
        if (attachments.isEmpty()) return;
        attachmentMapper.deleteByIds(attachments.stream().map(Attachment::getId).toList());
        attachments.forEach(attachment -> fileStorage.deleteAfterCommit(attachment.getStored()));
        log.debug("Attachments deleted: count={}", attachments.size());
    }

    private static LambdaQueryWrapper<Attachment> byMessage(String messageId) {
        if (messageId == null || messageId.isBlank()) throw BotException.invalid("Missing key: messageId");
        return Wrappers.lambdaQuery(Attachment.class)
                .eq(Attachment::getMessageId, messageId)
                .orderByAsc(Attachment::getId);
    }
}
