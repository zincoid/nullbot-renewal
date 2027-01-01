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
import java.time.temporal.ChronoUnit;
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

    public List<Attachment> listByMessageId(Long messageId) {
        return attachmentMapper.selectList(byMessage(messageId));
    }

    public List<Long> idsByMessageId(Long messageId) {
        return attachmentMapper.<Number>selectObjs(byMessage(messageId).select(Attachment::getId))
                .stream()
                .map(Number::longValue)
                .toList();
    }

    /**
     * 按附件 ID 升序返回消息关联的本地文件 URI。
     * <p>Returns local file URIs for a message in ascending attachment id order.</p>
     *
     * @param messageId the source message id
     * @return the ordered file URIs
     */
    public List<String> urisByMessageId(Long messageId) {
        return attachmentMapper.<String>selectObjs(byMessage(messageId).select(Attachment::getStored))
                .stream()
                .map(fileStorage::uri)
                .toList();
    }

    /**
     * 按消息统计附件数量，结果只包含有附件的消息。
     * <p>Counts attachments for each requested message that has at least one.</p>
     *
     * @param messageIds the message ids to include
     * @return the attachment counts keyed by message id
     */
    public Map<Long, Long> countByMessageIds(Collection<Long> messageIds) {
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
     * @param messageIds the ids of the messages that own the attachments
     */
    void deleteByMessageIds(Collection<Long> messageIds) {
        if (messageIds == null || messageIds.isEmpty()) return;
        List<Attachment> attachments = attachmentMapper.selectList(Wrappers.lambdaQuery(Attachment.class)
                .select(Attachment::getId, Attachment::getStored)
                .in(Attachment::getMessageId, messageIds));
        if (attachments.isEmpty()) return;
        int deleted = attachmentMapper.deleteByIds(attachments.stream().map(Attachment::getId).toList());
        if (deleted != attachments.size()) throw BotException.conflict("Attachments changed during deletion");
        attachments.forEach(attachment -> fileStorage.deleteAfterCommit(attachment.getStored()));
        log.debug("Attachments deleted: count={}", attachments.size());
    }

    Attachment download(Long messageId, String url, String original) {
        FileStorage.StoredFile saved;
        try {
            saved = fileStorage.saveDownload(original, http.open(url));
        } catch (IOException e) {
            throw BotException.internal("Failed to store attachment: " + original, e);
        }
        return Attachment.builder()
                .messageId(messageId)
                .original(saved.original())
                .stored(saved.stored())
                .size(saved.size())
                .createdAt(LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS))
                .build();
    }

    void insert(Attachment attachment) {
        try {
            attachmentMapper.insert(attachment);
        } catch (RuntimeException e) {
            throw BotException.internal("Failed to save attachment record: " + attachment.getOriginal(), e);
        }
        log.debug("Attachment saved: {}", attachment.getId());
    }

    void discard(Attachment attachment) {
        fileStorage.deleteQuietly(attachment.getStored());
    }

    private static LambdaQueryWrapper<Attachment> byMessage(Long messageId) {
        if (messageId == null) throw BotException.invalid("Missing key: messageId");
        return Wrappers.lambdaQuery(Attachment.class)
                .eq(Attachment::getMessageId, messageId)
                .orderByAsc(Attachment::getId);
    }
}
