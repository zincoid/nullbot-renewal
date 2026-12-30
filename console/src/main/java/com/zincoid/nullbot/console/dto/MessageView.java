package com.zincoid.nullbot.console.dto;

import com.zincoid.nullbot.core.module.identity.ChatIds;
import com.zincoid.nullbot.core.platform.persistence.po.Message;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/**
 * 控制台消息视图。
 * <p>Console view of a retained message.</p>
 *
 * @param id              the platform message id
 * @param recordId        the internal message id as a decimal string for attachment requests
 * @param chatId          the composite chat id
 * @param userId          the sender platform user id
 * @param role            the role label
 * @param nickname        the sender nickname
 * @param content         the text content
 * @param reasoning       the assistant reasoning content, nullable
 * @param createdAt       the creation time
 * @param attachmentCount the attachment count
 */
public record MessageView(
        String id,
        @Schema(description = "Internal message id for attachment requests", example = "9007199254740993")
        String recordId,
        String chatId,
        String userId,
        String role,
        String nickname,
        String content,
        String reasoning,
        LocalDateTime createdAt,
        long attachmentCount
) {

    /**
     * 由消息记录构建视图。
     * <p>Builds the view from a message record.</p>
     *
     * @param message         the message record
     * @param attachmentCount the attachment count
     * @return the view
     */
    public static MessageView of(Message message, long attachmentCount) {
        return new MessageView(
                message.getExternalId(),
                message.getId().toString(),
                ChatIds.of(message.getChatType(), message.getTargetId()),
                message.getSenderId(),
                message.getRole().getLabel(),
                message.getSenderName(),
                message.getContent(),
                message.getReasoning(),
                message.getCreatedAt(),
                attachmentCount);
    }
}
