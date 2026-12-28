package com.zincoid.nullbot.core.platform.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.zincoid.nullbot.api.model.BizType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 记录上传文件的归属、原始文件名和磁盘存储名。
 * <p>Links a file owner and original filename to the stored file.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
@TableName("file")
public class File {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String userId;
    private String original;
    @TableField("`stored`")
    private String stored;
    private String description;
    private Long size;
    private BizType type;
    private LocalDateTime createdAt;
}
