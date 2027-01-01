package com.zincoid.nullbot.console.dto;

import com.zincoid.nullbot.api.model.BizType;
import com.zincoid.nullbot.api.model.FileInfo;
import com.zincoid.nullbot.api.util.MimeUtils;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;

import java.time.LocalDateTime;

/**
 * 控制台文件视图。
 * <p>Console view of a stored file.</p>
 *
 * @param id          the record id
 * @param userId      the source user's platform id, or null for console uploads
 * @param original    the editable display name
 * @param description the file description
 * @param size        the file size in bytes
 * @param type        the business type
 * @param contentType the stored content type
 * @param createdAt   the creation time
 */
public record FileView(
        Long id,
        @Schema(types = {"string", "null"}, maxLength = 64, description = "Platform user ID, null for console uploads")
        String userId,
        @Schema(maxLength = 256, description = "Editable display name")
        String original,
        @Schema(types = {"string", "null"}, maxLength = 256)
        String description,
        long size,
        BizType type,
        String contentType,
        LocalDateTime createdAt
) {

    /**
     * 由文件记录构建视图。
     * <p>Builds the view from a file record.</p>
     *
     * @param file the file record
     * @return the view
     */
    public static FileView of(FileInfo file) {
        return new FileView(
                file.id(),
                file.userId(),
                file.original(),
                file.description(),
                file.size(),
                file.type(),
                contentType(file),
                file.createdAt());
    }

    /**
     * 推断文件的 MIME 类型，优先使用扩展名映射。
     * <p>Infers the file MIME type, preferring the extension mapping.</p>
     *
     * @param file the file record
     * @return the content type
     */
    private static String contentType(FileInfo file) {
        String mime = MimeUtils.mime(file.stored());
        if (mime == null) {
            mime = MimeUtils.mime(file.original());
        }
        if (mime != null) return mime;
        return MediaTypeFactory.getMediaType(file.stored())
                .orElse(MediaType.APPLICATION_OCTET_STREAM)
                .toString();
    }
}
