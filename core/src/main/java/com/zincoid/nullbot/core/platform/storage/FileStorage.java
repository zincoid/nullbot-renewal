package com.zincoid.nullbot.core.platform.storage;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.util.MimeUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.FilenameUtils;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import static org.springframework.transaction.support.TransactionSynchronization.STATUS_COMMITTED;
import static org.springframework.transaction.support.TransactionSynchronization.STATUS_ROLLED_BACK;

/**
 * 文件服务的平铺磁盘存储：存储名生成与原始字节读写。
 * <p>Flat disk storage for the file service: stored naming and raw byte IO.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FileStorage {

    private final FileProperties fileProperties;

    // ════ Save ════════════════════

    /**
     * 根据文件头推断扩展名并写入磁盘，事务回滚时清理新文件。
     * <p>Infers the extension, stores the stream and removes the file on rollback.</p>
     *
     * @param original original filename, may be null or blank
     * @param in       source stream, not closed by this method
     * @return the stored filename, corrected original filename, and bytes written
     * @throws IOException when the file cannot be written
     */
    public StoredFile save(String original, InputStream in) throws IOException {
        byte[] header = in.readNBytes(16);
        String mime = MimeUtils.mime(header);
        if (mime == null) mime = MimeUtils.mime(original);
        String extension = MimeUtils.extension(mime);
        String corrected = corrected(original, extension);
        String stored = stored(corrected);
        Path root = root();
        Path target = root.resolve(stored);
        Files.createDirectories(root);
        long size;
        try (OutputStream output = Files.newOutputStream(target)) {
            output.write(header);
            size = header.length + in.transferTo(output);
        } catch (IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(target);
            } catch (IOException ignored) {
                // keep the original failure
            }
            throw e;
        }
        deleteOnCompletion(stored, STATUS_ROLLED_BACK);
        return new StoredFile(stored, corrected, size);
    }

    /**
     * 保存下载内容并关闭响应流，关闭失败时一并清理新文件。
     * <p>Stores a download and removes it if closing the response stream fails.</p>
     *
     * @param original original filename
     * @param in       response stream owned by the downloader
     * @return the stored file
     * @throws IOException when writing the file fails
     */
    public StoredFile saveDownload(String original, InputStream in) throws IOException {
        StoredFile saved = null;
        try (in) {
            saved = save(original, in);
            return saved;
        } catch (IOException | RuntimeException e) {
            if (saved == null) throw e;
            deleteQuietly(saved.stored());
            throw BotException.internal("Failed to close download body", e);
        }
    }

    // ════ Read ════════════════════

    /**
     * 读取已存储文件的字节内容。
     * <p>Reads the stored bytes of a file.</p>
     *
     * @param stored stored filename
     * @return the stored bytes
     * @throws IOException when the file cannot be read
     */
    public byte[] read(String stored) throws IOException {
        return Files.readAllBytes(path(stored));
    }

    /**
     * 返回已存储文件的路径。
     * <p>Returns the path of a stored file.</p>
     *
     * @param stored stored filename
     * @return the stored file path
     */
    public Path path(String stored) {
        if (stored == null || stored.isBlank() || stored.equals(".") || stored.equals("..")
                || stored.contains("/") || stored.contains("\\") || stored.contains(":")) {
            throw BotException.invalid("Invalid stored filename");
        }
        return root().resolve(stored);
    }

    /**
     * 返回已存储文件的本地 file URI。
     * <p>Returns the local file URI of a stored file.</p>
     *
     * @param stored stored filename
     * @return the file URI
     */
    public String uri(String stored) {
        return path(stored).toAbsolutePath().normalize().toUri().toString();
    }

    // ════ Delete ══════════════════

    /**
     * 删除已存储的文件（若存在）。
     * <p>Removes the stored file when present.</p>
     *
     * @param stored stored filename
     * @throws IOException when the file cannot be removed
     */
    public void delete(String stored) throws IOException {
        Files.deleteIfExists(path(stored));
    }

    /**
     * 静默删除已存储的文件，失败时仅记录告警日志。
     * <p>Deletes the stored file quietly, logging a warning on failure.</p>
     *
     * @param stored stored filename
     */
    public void deleteQuietly(String stored) {
        try {
            delete(stored);
        } catch (IOException e) {
            log.warn("Failed to delete stored file: {}", stored, e);
        }
    }

    /**
     * 删除记录的事务提交后再清理文件，无事务时立即清理。
     * <p>Deletes the file after commit, or immediately outside a transaction.</p>
     *
     * @param stored stored filename
     */
    public void deleteAfterCommit(String stored) {
        deleteOnCompletion(stored, STATUS_COMMITTED);
    }

    private void deleteOnCompletion(String stored, int outcome) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            if (outcome == STATUS_COMMITTED) deleteQuietly(stored);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            private final Set<Object> laterSavepoints = new HashSet<>();
            private boolean rolledBack;

            @Override
            public void savepoint(Object savepoint) {
                laterSavepoints.add(savepoint);
            }

            @Override
            public void savepointRollback(Object savepoint) {
                // 回滚到文件操作之前的保存点时，该操作不再随外层事务提交。
                if (!laterSavepoints.contains(savepoint)) rolledBack = true;
            }

            @Override
            public void afterCompletion(int status) {
                if ((rolledBack ? STATUS_ROLLED_BACK : status) == outcome) deleteQuietly(stored);
            }
        });
    }

    // ════ Helpers ═════════════════

    /**
     * 返回存储根目录。
     * <p>Returns the storage root directory.</p>
     *
     * @return the storage root
     */
    private Path root() {
        return Path.of(fileProperties.getRoot());
    }

    /**
     * 用推断出的扩展名纠正原始文件名的后缀。
     * <p>Corrects the extension of the original filename with the inferred extension.</p>
     *
     * @param original  original filename, may be null or blank
     * @param extension inferred extension, nullable
     * @return the corrected filename, or the original when no extension was inferred
     */
    private static String corrected(String original, String extension) {
        String name = original == null ? "" : original;
        if (extension == null) return name.isBlank() ? "unnamed" : name;
        String base = FilenameUtils.removeExtension(name);
        if (base.isBlank()) base = "unnamed";
        return base + "." + extension;
    }

    /**
     * 根据纠正后的文件名生成随机存储名，缺少扩展名时使用 bin。
     * <p>Builds a random stored name from the corrected filename, falling back to bin.</p>
     *
     * @param original corrected filename, may be null or blank
     * @return UUID-based stored name that always carries an extension
     */
    private static String stored(String original) {
        String ext = original == null ? "" : FilenameUtils.getExtension(original);
        if (ext.isEmpty()) ext = "bin";
        String id = UUID.randomUUID().toString();
        return id + "." + ext.toLowerCase(Locale.ROOT);
    }

    /**
     * 存储结果：生成的存储名、纠正后缀后的原始文件名与实际写入字节数。
     * <p>Storage result: the generated stored name, the extension-corrected original filename, and the bytes written.</p>
     *
     * @param stored   stored filename
     * @param original extension-corrected original filename
     * @param size     bytes written
     */
    public record StoredFile(String stored, String original, long size) {
    }
}
