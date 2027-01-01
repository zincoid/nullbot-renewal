package com.zincoid.nullbot.api.model;

import java.time.LocalDateTime;

/**
 * 收藏文件的元数据，存储名由宿主生成。
 * <p>Metadata for a collected file with a host-generated storage name.</p>
 *
 * @param id          the file id
 * @param userId      the source user's platform id, or null for console uploads
 * @param original    the editable display name
 * @param stored      the filename in the host's storage directory
 * @param description the optional description
 * @param size        the file size in bytes
 * @param type        the business type
 * @param createdAt   the time of collection
 */
public record FileInfo(
        Long id, String userId, String original, String stored,
        String description, Long size, BizType type, LocalDateTime createdAt
) {
}
