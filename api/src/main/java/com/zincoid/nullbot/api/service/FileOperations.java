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
     * @param userId   uploader's platform ID
     * @param type     business type
     * @param url      source URL
     * @param original optional original filename
     * @return the saved file metadata
     * @throws BotException if the owner or type is missing, or the download or save fails
     */
    FileInfo saveFromUrl(String userId, BizType type, String url, String original);

    /**
     * 从输入流保存文件，调用方负责关闭输入流。
     * <p>Stores the stream's contents. The caller retains ownership of the stream.</p>
     *
     * @param userId      uploader's platform ID
     * @param type        business type
     * @param original    optional original filename
     * @param input       source stream
     * @param description optional description
     * @return the saved file metadata
     * @throws BotException if required input is missing or storage fails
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
     * 按类型、描述或原始文件名搜索文件。
     * <p>Searches descriptions and original filenames within a business type.</p>
     *
     * @param type    business type
     * @param keyword optional search term
     * @param limit   result limit, at least one
     * @return matching files, newest first
     * @throws BotException if the type is missing
     */
    List<FileInfo> search(BizType type, String keyword, int limit);

    /**
     * 分页查询文件，最近收藏的排在前面。
     * <p>Pages matching files, newest first.</p>
     *
     * @param type    business type, or null for all types
     * @param keyword optional search term for descriptions and original filenames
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
     * 修改原始文件名和描述，保留存储名与文件内容。
     * <p>Updates the display name and description without moving or rewriting the file.</p>
     *
     * @param id          file ID
     * @param original    new display name
     * @param description new description, or null to clear it
     * @return the updated file metadata
     * @throws BotException if the name is blank or the record is missing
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
