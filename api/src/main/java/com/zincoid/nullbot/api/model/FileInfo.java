package com.zincoid.nullbot.api.model;

import java.time.LocalDateTime;

/**
 * 收藏文件的元数据，存储名由宿主生成。
 * <p>Metadata for a collected file with a host-generated storage name.</p>
 *
 * @param id          file ID
 * @param userId      source user's platform ID, or null for console uploads
 * @param original    editable display name
 * @param stored      filename in the host's storage directory
 * @param description optional description
 * @param size        file size in bytes
 * @param type        business type
 * @param createdAt   time of collection
 */
public record FileInfo(
        Long id, String userId, String original, String stored,
        String description, Long size, BizType type, LocalDateTime createdAt
) {
}
