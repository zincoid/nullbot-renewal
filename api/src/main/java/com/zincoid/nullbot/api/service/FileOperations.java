package com.zincoid.nullbot.api.service;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.BizType;
import com.zincoid.nullbot.api.model.FileInfo;
import com.zincoid.nullbot.api.model.PageView;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;

/**
 * 管理宿主收藏的文件，聊天附件单独存储。
 * <p>Manages the host's file collection separately from chat attachments.</p>
 */
public interface FileOperations {

    // ════ Save ════════════════════

    /**
     * 下载并收藏 URL 指向的文件。
     * <p>Downloads and stores a file from a URL.</p>
     *
     * @param userId   required platform user ID, up to 64 UTF-16 code units
     * @param type     business type
     * @param url      source URL
     * @param original optional filename, up to 256 UTF-16 code units after extension correction
     * @return the saved file metadata
     * @throws BotException if the input is invalid or the download or save fails
     */
    FileInfo saveFromUrl(String userId, BizType type, String url, String original);

    /**
     * 从输入流保存文件，调用方负责关闭输入流。
     * <p>Stores the stream's contents. The caller retains ownership of the stream.</p>
     *
     * @param userId      required platform user ID, up to 64 UTF-16 code units
     * @param type        business type
     * @param original    optional filename, up to 256 UTF-16 code units after extension correction
     * @param input       source stream
     * @param description optional description, up to 256 UTF-16 code units
     * @return the saved file metadata
     * @throws BotException if the input is invalid or storage fails
     */
    FileInfo save(String userId, BizType type, String original, InputStream input, String description);

    // ════ Query ═══════════════════

    /**
     * 按 ID 查找文件。
     * <p>Finds a file by ID.</p>
     *
     * @param id file ID
     * @return the file metadata, or null if absent
     */
    FileInfo find(long id);

    /**
     * 按类型搜索展示名或描述。
     * <p>Searches descriptions and display names within a business type.</p>
     *
     * @param type    business type
     * @param keyword optional search term
     * @param limit   result limit, at least one
     * @return matching files in descending file ID order
     * @throws BotException if the type is missing
     */
    List<FileInfo> search(BizType type, String keyword, int limit);

    /**
     * 按文件 ID 降序分页查询。
     * <p>Pages matching files by descending file ID.</p>
     *
     * @param type    business type, or null for all types
     * @param keyword optional search term for descriptions and display names
     * @param page    one-based page number
     * @param size    page size, clamped to 1..100
     * @return matching files
     */
    PageView<FileInfo> page(BizType type, String keyword, long page, long size);

    /**
     * 随机选取指定类型的文件。
     * <p>Picks a random file of the given type.</p>
     *
     * @param type business type
     * @return a matching file, or null if none exist
     * @throws BotException if the type is missing
     */
    FileInfo random(BizType type);

    // ════ Read ════════════════════

    /**
     * 读取文件的全部字节。
     * <p>Reads the entire stored file.</p>
     *
     * @param file metadata returned by the host
     * @return file contents
     * @throws BotException if the file is missing or cannot be read
     */
    byte[] read(FileInfo file);

    /**
     * 返回本地路径，供流式读取。
     * <p>Returns the local path for streaming reads.</p>
     *
     * @param file metadata returned by the host
     * @return the stored file path
     */
    Path path(FileInfo file);

    /**
     * 返回本地文件 URI。
     * <p>Returns the local file URI.</p>
     *
     * @param file metadata returned by the host
     * @return the file URI
     */
    String uri(FileInfo file);

    // ════ Records ═════════════════

    /**
     * 修改展示名和描述，保留磁盘名与文件内容。
     * <p>Updates the display name and description without moving or rewriting the file.</p>
     *
     * @param id          file ID
     * @param original    non-blank display name, up to 256 UTF-16 code units
     * @param description description up to 256 UTF-16 code units, or null to clear it
     * @return the updated file metadata
     * @throws BotException if the input is invalid or the record is missing
     */
    FileInfo update(Long id, String original, String description);

    /**
     * 删除记录并尝试清理对应的磁盘文件。
     * <p>Deletes the record and attempts to remove its stored file.</p>
     *
     * @param id file ID
     * @throws BotException if the record is missing
     */
    void delete(Long id);
}
