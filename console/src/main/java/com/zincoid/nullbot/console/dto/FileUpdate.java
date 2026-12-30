package com.zincoid.nullbot.console.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 文件信息更新请求。
 * <p>Request to update file information.</p>
 *
 * @param original    the new display name
 * @param description the new description, null clears it
 */
public record FileUpdate(
        @NotBlank(message = "Display name is required")
        @Size(max = 256, message = "Display name must not exceed {max} characters")
        String original,

        @Size(max = 256, message = "Description must not exceed {max} characters")
        String description
) {
}
