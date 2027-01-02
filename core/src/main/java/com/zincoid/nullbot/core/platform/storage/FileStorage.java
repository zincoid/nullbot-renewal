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
 * 按存储名在同一目录读写文件，并随事务结果清理磁盘文件。
 * <p>Stores files in a single directory and coordinates cleanup with transaction completion.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FileStorage {

    private final FileProperties fileProperties;

    // ════ Save ════════════════════

    /**
     * 根据文件头推断扩展名并写入磁盘，事务回滚时清理新文件。
     * <p>Infers the extension, stores the stream and removes the file on rollback.
     *
     * @param original the original filename, which may be null or blank
     * @param in       the source stream, not closed by this method
     * @return the stored filename, corrected original filename, and bytes written
     * @throws IOException when the file cannot be written
     */
    public StoredFile save(String original, InputStream in) throws IOException {
        byte[] header = in.readNBytes(16);
        String mime = MimeUtils.mime(header);
        if (mime == null) {
            mime = MimeUtils.mime(original);
        }
        String extension = MimeUtils.extension(mime);
        String corrected = corrected(original, extension);
        if (corrected.length() > 256) throw BotException.invalid("Filename must not exceed 256 characters");
        String stored = stored(corrected);
        Path target = path(stored);
        Files.createDirectories(target.getParent());
        long size;
        try (OutputStream output = Files.newOutputStream(target)) {
            output.write(header);
            long transferred = in.transferTo(output);
            if (transferred < 0) throw new IOException("Invalid file size");
            size = Math.addExact(header.length, transferred);
        } catch (IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(target);
            } catch (IOException ignored) {
                // Preserve the original write failure
            }
            throw e;
        }
        deleteOnCompletion(stored, STATUS_ROLLED_BACK);
        return new StoredFile(stored, corrected, size);
    }

    /**
     * 保存下载内容并关闭响应流，关闭失败时一并清理新文件。
     * <p>Stores a download and removes it if closing the response stream fails.
     *
     * @param original the original filename
     * @param in       the response stream owned by the downloader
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
     * <p>Reads the stored bytes of a file.
     *
     * @param stored the stored filename
     * @return the stored bytes
     * @throws IOException when the file cannot be read
     */
    public byte[] read(String stored) throws IOException {
        return Files.readAllBytes(path(stored));
    }

    /**
     * 返回已存储文件的路径。
     * <p>Returns the path of a stored file.
     *
     * @param stored the stored filename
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
     * <p>Returns the local file URI of a stored file.
     *
     * @param stored the stored filename
     * @return the file URI
     */
    public String uri(String stored) {
        return path(stored).toAbsolutePath().normalize().toUri().toString();
    }

    // ════ Delete ══════════════════

    /**
     * 删除已存储的文件（若存在）。
     * <p>Removes the stored file when present.
     *
     * @param stored the stored filename
     * @throws IOException when the file cannot be removed
     */
    public void delete(String stored) throws IOException {
        Files.deleteIfExists(path(stored));
    }

    /**
     * 静默删除已存储的文件，失败时仅记录告警日志。
     * <p>Deletes the stored file quietly, logging a warning on failure.
     *
     * @param stored the stored filename
     */
    public void deleteQuietly(String stored) {
        try {
            delete(stored);
        } catch (IOException | RuntimeException e) {
            log.warn("Failed to delete stored file: {}", stored, e);
        }
    }

    /**
     * 删除记录的事务提交后再清理文件，无事务时立即清理。
     * <p>Deletes the file after commit, or immediately outside a transaction.
     *
     * @param stored the stored filename
     */
    public void deleteAfterCommit(String stored) {
        deleteOnCompletion(stored, STATUS_COMMITTED);
    }

    private void deleteOnCompletion(String stored, int outcome) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            if (outcome == STATUS_COMMITTED) {
                deleteQuietly(stored);
            }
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
                // Rolling back past this operation takes precedence over an outer commit
                if (!laterSavepoints.contains(savepoint)) {
                    rolledBack = true;
                }
            }

            @Override
            public void afterCompletion(int status) {
                if ((rolledBack ? STATUS_ROLLED_BACK : status) == outcome) {
                    deleteQuietly(stored);
                }
            }
        });
    }

    // ════ Helpers ═════════════════

    private Path root() {
        return Path.of(fileProperties.getRoot());
    }

    private static String corrected(String original, String extension) {
        String name = original == null ? "" : original;
        if (extension == null) return name.isBlank() ? "unnamed" : name;
        String base = FilenameUtils.removeExtension(name);
        if (base.isBlank()) {
            base = "unnamed";
        }
        return base + "." + extension;
    }

    private static String stored(String original) {
        String ext = FilenameUtils.getExtension(original);
        String id = UUID.randomUUID().toString();
        // Keep the stored name within 255 ASCII bytes regardless of the display name
        if (id.length() + 1 + ext.length() > 255 || !ext.matches("[a-zA-Z0-9]+")) {
            ext = "bin";
        }
        return id + "." + ext.toLowerCase(Locale.ROOT);
    }

    /**
     * 记录存储名、修正后的原始文件名和实际写入字节数。
     * <p>Captures the stored name, corrected filename and byte count.
     *
     * @param stored   the stored filename
     * @param original the extension-corrected original filename
     * @param size     the number of bytes written
     */
    public record StoredFile(String stored, String original, long size) {
    }
}
