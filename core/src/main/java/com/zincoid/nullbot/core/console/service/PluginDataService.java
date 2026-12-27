package com.zincoid.nullbot.core.console.service;

import com.zincoid.nullbot.core.console.dto.PluginDataResult;
import com.zincoid.nullbot.core.console.dto.PluginDataView;
import com.zincoid.nullbot.core.platform.exception.BotException;
import com.zincoid.nullbot.core.platform.util.AtomicFiles;
import lombok.RequiredArgsConstructor;
import org.apache.commons.io.FilenameUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * 管理插件数据目录下的文件和文件夹。
 * <p>Lists and manages files and folders in a plugin's data directory.</p>
 */
@Service
@RequiredArgsConstructor
public class PluginDataService {

    private final PluginDataPaths paths;

    // ════ Query ═══════════════════

    /**
     * 列出插件数据目录中的条目。
     * <p>Lists the entries in a plugin data directory.</p>
     *
     * @param jar  the plugin jar filename
     * @param path the directory path relative to the data root, empty for the root
     * @return the directory view
     */
    public PluginDataView list(String jar, String path) {
        Path root = paths.root(jar);
        Path dir = PluginDataPaths.directory(root, path);
        List<PluginDataView.Entry> entries = new ArrayList<>();
        try (Stream<Path> stream = Files.list(dir)) {
            stream.forEach(item -> {
                try {
                    entries.add(entry(item));
                } catch (NoSuchFileException e) {
                    // The entry vanished between listing and reading its attributes.
                } catch (IOException e) {
                    throw BotException.internal("Cannot read plugin data entry: " + e.getMessage(), e);
                }
            });
        } catch (NoSuchFileException e) {
            throw BotException.notFound("Directory not found: " + path);
        } catch (IOException e) {
            throw BotException.internal("Cannot list plugin data directory: " + e.getMessage(), e);
        }
        entries.sort(Comparator.comparing((PluginDataView.Entry value) -> !"dir".equals(value.type()))
                .thenComparing(PluginDataView.Entry::name, String.CASE_INSENSITIVE_ORDER));
        return new PluginDataView(PluginDataPaths.relative(root, dir), entries);
    }

    // ════ Modify ══════════════════

    /**
     * 在插件数据目录中新建文件夹。
     * <p>Creates a folder in a plugin data directory.</p>
     *
     * @param jar  the plugin jar filename
     * @param path the parent path relative to the data root, empty for the root
     * @param name the new folder name
     * @return the created entry
     */
    public PluginDataView.Entry createFolder(String jar, String path, String name) {
        Path root = paths.root(jar);
        Path parent = PluginDataPaths.directory(root, path);
        String folder = PluginDataPaths.childName(name, true);
        Path target = parent.resolve(folder);
        try {
            Files.createDirectory(target);
            return entry(target);
        } catch (FileAlreadyExistsException e) {
            throw BotException.conflict("Folder already exists: " + folder);
        } catch (IOException e) {
            throw BotException.internal("Cannot create folder: " + e.getMessage(), e);
        }
    }

    /**
     * 批量上传文件，同名文件直接覆盖。
     * <p>Uploads files in batch, overwriting files with the same name.</p>
     *
     * @param jar   the plugin jar filename
     * @param path  the target directory path relative to the data root, empty for the root
     * @param files the uploaded files
     * @return the per-file results
     */
    public PluginDataResult upload(String jar, String path, List<MultipartFile> files) {
        if (files == null || files.isEmpty())
            throw BotException.invalid("No files");
        Path root = paths.root(jar);
        Path dir = PluginDataPaths.directory(root, path);
        List<PluginDataResult.Item> items = new ArrayList<>();
        for (MultipartFile file : files) {
            if (file == null) continue;
            String original = file.getOriginalFilename();
            String name = FilenameUtils.getName(original);
            String label = name == null || name.isBlank() ? "?" : name;
            try {
                String targetName = PluginDataPaths.childName(name, false);
                Path target = dir.resolve(targetName);
                if (Files.isDirectory(target))
                    throw new IOException("Target is a directory");
                write(file, target);
                items.add(new PluginDataResult.Item(targetName, true, null));
            } catch (IOException | BotException e) {
                items.add(failed(label, e));
            }
        }
        return new PluginDataResult(items);
    }

    // ════ Delete ══════════════════

    /**
     * 批量删除插件数据条目，文件夹递归删除。
     * <p>Deletes plugin data entries in batch, removing folders recursively.</p>
     *
     * @param jar   the plugin jar filename
     * @param path  the parent path relative to the data root, empty for the root
     * @param names the entry names to delete
     * @return the per-item results
     */
    public PluginDataResult delete(String jar, String path, List<String> names) {
        if (names == null || names.isEmpty())
            throw BotException.invalid("Names are required");
        Path root = paths.root(jar);
        Path dir = PluginDataPaths.directory(root, path);
        List<PluginDataResult.Item> items = new ArrayList<>();
        for (String name : names) {
            String label = name == null ? "?" : name;
            try {
                String targetName = PluginDataPaths.childName(name, false);
                Path target = dir.resolve(targetName);
                if (!Files.exists(target, LinkOption.NOFOLLOW_LINKS))
                    throw new IOException("Not found");
                deleteRecursively(root, target, targetName);
                items.add(new PluginDataResult.Item(targetName, true, null));
            } catch (IOException | BotException e) {
                items.add(failed(label, e));
            }
        }
        return new PluginDataResult(items);
    }

    // ════ Download ════════════════

    /**
     * 返回可下载的插件数据文件路径。
     * <p>Returns the path of a downloadable plugin data file.</p>
     *
     * @param jar  the plugin jar filename
     * @param path the file path relative to the data root
     * @return the file path
     */
    public Path file(String jar, String path) {
        Path root = paths.root(jar);
        return PluginDataPaths.file(root, path);
    }

    // ════ Helpers ═════════════════

    private static PluginDataView.Entry entry(Path path) throws IOException {
        BasicFileAttributes attrs = Files.readAttributes(path, BasicFileAttributes.class,
                LinkOption.NOFOLLOW_LINKS);
        boolean directory = !attrs.isSymbolicLink() && attrs.isDirectory();
        return new PluginDataView.Entry(path.getFileName().toString(),
                directory ? "dir" : "file",
                directory ? 0 : attrs.size(),
                LocalDateTime.ofInstant(attrs.lastModifiedTime().toInstant(), ZoneId.systemDefault())
                        .toString());
    }

    private static PluginDataResult.Item failed(String name, Exception e) {
        String message = e.getMessage();
        return new PluginDataResult.Item(name, false,
                message == null || message.isBlank() ? e.getClass().getSimpleName() : message);
    }

    private static void write(MultipartFile file, Path target) throws IOException {
        try (InputStream in = file.getInputStream()) {
            AtomicFiles.copy(in, target);
        }
    }

    private static void deleteRecursively(Path root, Path target, String name) throws IOException {
        if (Files.isSymbolicLink(target)
                || !Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
            Files.delete(target);
            return;
        }
        PluginDataPaths.requireInside(root, target, name);
        Files.walkFileTree(target, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException error) throws IOException {
                if (error != null) throw error;
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
