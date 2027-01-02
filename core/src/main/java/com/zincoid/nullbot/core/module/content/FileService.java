package com.zincoid.nullbot.core.module.content;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.http.HttpService;
import com.zincoid.nullbot.api.model.BizType;
import com.zincoid.nullbot.api.model.FileInfo;
import com.zincoid.nullbot.api.model.PageView;
import com.zincoid.nullbot.api.service.FileOperations;
import com.zincoid.nullbot.core.module.identity.IdentityValidation;
import com.zincoid.nullbot.core.platform.persistence.PageUtils;
import com.zincoid.nullbot.core.platform.persistence.mapper.FileMapper;
import com.zincoid.nullbot.core.platform.persistence.po.File;
import com.zincoid.nullbot.core.platform.storage.FileStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 管理用户文件及其存储记录。
 * <p>Manages user files and their storage records.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileService implements FileOperations {

    private final FileMapper fileMapper;
    private final FileStorage fileStorage;
    private final HttpService http;

    // ════ Save ════════════════════

    @Override
    public FileInfo saveFromUrl(String userId, BizType type, String url, String original) {
        IdentityValidation.checkId(userId, "userId");
        checkType(type);
        try {
            FileStorage.StoredFile saved = fileStorage.saveDownload(original, http.open(url));
            return insert(userId, type, saved, null);
        } catch (IOException e) {
            throw BotException.internal("Failed to store file: " + original, e);
        }
    }

    @Override
    public FileInfo save(String userId, BizType type, String original, InputStream input, String description) {
        IdentityValidation.checkId(userId, "userId");
        return saveStream(userId, type, original, input, description);
    }

    /**
     * 保存没有平台用户来源的控制台上传。
     * <p>Stores a console upload without a platform user id.
     */
    public FileInfo upload(BizType type, String original, InputStream input, String description) {
        return saveStream(null, type, original, input, description);
    }

    // ════ Query ═══════════════════

    @Override
    public FileInfo find(long id) {
        return info(fileMapper.selectById(id));
    }

    @Override
    public List<FileInfo> search(BizType type, String keyword, int limit) {
        checkType(type);
        int size = Math.max(1, limit);
        return fileMapper.selectList(query(type, keyword).last("LIMIT " + size))
                .stream()
                .map(FileService::info)
                .toList();
    }

    @Override
    public PageView<FileInfo> page(BizType type, String keyword, long page, long size) {
        Page<File> result = fileMapper.selectPage(PageUtils.of(page, size), query(type, keyword));
        return PageUtils.view(result, FileService::info);
    }

    @Override
    public FileInfo random(BizType type) {
        checkType(type);
        LambdaQueryWrapper<File> query = Wrappers.lambdaQuery(File.class).eq(File::getType, type);
        long count = fileMapper.selectCount(query);
        if (count == 0) return null;
        long offset = ThreadLocalRandom.current().nextLong(count);
        return info(fileMapper.selectOne(query.last("LIMIT 1 OFFSET " + offset)));
    }

    // ════ Read ════════════════════

    @Override
    public byte[] read(FileInfo file) {
        if (file == null) throw BotException.invalid("Missing key: file");
        try {
            return fileStorage.read(file.stored());
        } catch (IOException e) {
            throw BotException.internal("Failed to read file: " + file.stored(), e);
        }
    }

    @Override
    public Path path(FileInfo file) {
        if (file == null) throw BotException.invalid("Missing key: file");
        return fileStorage.path(file.stored());
    }

    @Override
    public String uri(FileInfo file) {
        if (file == null) throw BotException.invalid("Missing key: file");
        return fileStorage.uri(file.stored());
    }

    // ════ Records ═════════════════

    @Override
    public FileInfo update(Long id, String original, String description) {
        if (original == null || original.isBlank()) throw BotException.invalid("Missing filename: " + id);
        if (original.length() > 256) throw BotException.invalid("Display name must not exceed 256 characters");
        validateDescription(description);
        int updated = fileMapper.update(Wrappers.lambdaUpdate(File.class)
                .eq(File::getId, id)
                .set(File::getOriginal, original)
                .set(File::getDescription, description));
        FileInfo file = updated > 0 ? find(id) : null;
        if (file == null) throw BotException.notFound("File not found: " + id);
        return file;
    }

    @Override
    public void delete(Long id) {
        delete(id, null);
    }

    /**
     * 按 ID 删除文件，可限定收藏类型。类型不匹配时保留记录和文件。
     * <p>Deletes a file only when it matches the optional collection type.
     *
     * @param id       the file id
     * @param expected the expected collection type, or null for any type
     */
    public void delete(Long id, BizType expected) {
        File file = fileMapper.selectById(id);
        if (file == null) throw BotException.notFound("File not found: " + id);
        if (expected != null && file.getType() != expected) {
            throw BotException.conflict("File type mismatch: " + id);
        }
        if (fileMapper.deleteById(id) == 0) throw BotException.notFound("File not found: " + id);
        fileStorage.deleteAfterCommit(file.getStored());
        log.info("File deleted: {}", id);
    }

    // ════ Storage ═════════════════

    private FileInfo saveStream(
            String userId, BizType type, String original, InputStream input, String description) {
        checkType(type);
        validateDescription(description);
        if (input == null) throw BotException.invalid("Missing key: input");
        try {
            return insert(userId, type, fileStorage.save(original, input), description);
        } catch (IOException e) {
            throw BotException.internal("Failed to store file: " + original, e);
        }
    }

    private FileInfo insert(String userId, BizType type, FileStorage.StoredFile saved, String description) {
        File file = File.builder()
                .userId(userId)
                .original(saved.original())
                .stored(saved.stored())
                .description(description)
                .size(saved.size())
                .type(type)
                .createdAt(LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS))
                .build();
        try {
            fileMapper.insert(file);
        } catch (RuntimeException e) {
            fileStorage.deleteQuietly(saved.stored());
            throw BotException.internal("Failed to save file record: " + saved.original(), e);
        }
        log.info("File saved: {}", file.getId());
        return info(file);
    }

    private static FileInfo info(File file) {
        if (file == null) return null;
        return new FileInfo(file.getId(), file.getUserId(), file.getOriginal(), file.getStored(),
                file.getDescription(), file.getSize(), file.getType(), file.getCreatedAt());
    }

    private static void checkType(BizType type) {
        if (type == null) throw BotException.invalid("Missing key: type");
    }

    private static void validateDescription(String description) {
        if (description != null && description.length() > 256) {
            throw BotException.invalid("Description must not exceed 256 characters");
        }
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static LambdaQueryWrapper<File> query(BizType type, String keyword) {
        String key = normalize(keyword);
        return Wrappers.lambdaQuery(File.class)
                .eq(type != null, File::getType, type)
                .and(key != null, wrapper -> wrapper
                        .like(File::getDescription, key)
                        .or()
                        .like(File::getOriginal, key))
                .orderByDesc(File::getId);
    }
}
