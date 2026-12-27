package com.zincoid.nullbot.core.module.file;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.http.HttpService;
import com.zincoid.nullbot.api.model.BizType;
import com.zincoid.nullbot.api.model.FileInfo;
import com.zincoid.nullbot.api.model.PageView;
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
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * {@link FileService} 的默认实现。
 * <p>Default implementation of {@link FileService}.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileServiceImpl extends ServiceImpl<FileMapper, File> implements FileService {

    private final FileStorage fileStorage;
    private final HttpService http;

    // ════ Save ════════════════════

    @Override
    public FileInfo saveFromUrl(String userId, BizType type, String url, String original) {
        validate(userId, type);
        try (InputStream in = http.open(url)) {
            return store(userId, type, original, in, null);
        } catch (IOException e) {
            throw BotException.internal("Failed to close download body", e);
        }
    }

    @Override
    public FileInfo save(String userId, BizType type, String original, InputStream input, String description) {
        validate(userId, type);
        if (input == null) throw BotException.invalid("Missing key: input");
        return store(userId, type, original, input, description);
    }

    // ════ Query ═══════════════════

    @Override
    public FileInfo find(long id) {
        return info(getById(id));
    }

    @Override
    public List<FileInfo> search(BizType type, String keyword, int limit) {
        if (type == null) throw BotException.invalid("Missing key: type");
        int size = Math.max(1, limit);
        return baseMapper.selectList(query(type, keyword).last("LIMIT " + size))
                .stream()
                .map(FileServiceImpl::info)
                .toList();
    }

    @Override
    public PageView<FileInfo> page(BizType type, String keyword, long page, long size) {
        var result = baseMapper.selectPage(PageUtils.of(page, size), query(type, keyword));
        return PageUtils.view(result, FileServiceImpl::info);
    }

    @Override
    public FileInfo random(BizType type) {
        if (type == null) throw BotException.invalid("Missing key: type");
        long count = lambdaQuery().eq(File::getType, type).count();
        if (count == 0) return null;
        long offset = ThreadLocalRandom.current().nextLong(count);
        File file = lambdaQuery()
                .eq(File::getType, type)
                .last("LIMIT 1 OFFSET " + offset)
                .one();
        return info(file);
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
        boolean updated = lambdaUpdate()
                .eq(File::getId, id)
                .set(File::getOriginal, original)
                .set(File::getDescription, description)
                .update();
        FileInfo file = updated ? find(id) : null;
        if (file == null) throw BotException.notFound("File not found: " + id);
        return file;
    }

    @Override
    public void delete(Long id) {
        File file = getById(id);
        if (file == null || !removeById(id)) throw BotException.notFound("File not found: " + id);
        fileStorage.deleteQuietly(file.getStored());
        log.info("File deleted: {}", id);
    }

    // ════ Storage ═════════════════

    private FileInfo store(String userId, BizType type, String original, InputStream input, String description) {
        FileStorage.StoredFile saved;
        try {
            saved = fileStorage.save(original, input);
        } catch (IOException e) {
            throw BotException.internal("Failed to store file: " + original, e);
        }
        File file = File.builder()
                .userId(userId)
                .original(saved.original())
                .stored(saved.stored())
                .description(description)
                .size(saved.size())
                .type(type)
                .createdAt(LocalDateTime.now())
                .build();
        try {
            save(file);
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

    private static void validate(String userId, BizType type) {
        if (userId == null || userId.isBlank()) throw BotException.invalid("Missing key: userId");
        if (type == null) throw BotException.invalid("Missing key: type");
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
