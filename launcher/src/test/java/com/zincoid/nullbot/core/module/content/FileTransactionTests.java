package com.zincoid.nullbot.core.module.content;

import com.zincoid.nullbot.api.http.HttpService;
import com.zincoid.nullbot.api.model.BizType;
import com.zincoid.nullbot.api.model.FileInfo;
import com.zincoid.nullbot.core.bot.middleware.HistoryMiddleware;
import com.zincoid.nullbot.core.bot.middleware.MiddlewareChain;
import com.zincoid.nullbot.core.module.config.ChatAiSettingsResolver;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.platform.persistence.mapper.AttachmentMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.FileMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.MessageMapper;
import com.zincoid.nullbot.core.platform.persistence.po.Attachment;
import com.zincoid.nullbot.core.platform.storage.FileProperties;
import com.zincoid.nullbot.core.platform.storage.FileStorage;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.model.MsgSegment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class FileTransactionTests {

    private static final byte[] DATA = {1, 2, 3};

    @Autowired
    private TransactionTemplate transactions;
    @TempDir
    private Path root;

    private final HttpService http = mock(HttpService.class);
    private MessageService messages;
    private FileService files;
    private AttachmentService attachments;

    @BeforeEach
    void prepare(
            @Autowired FileMapper fileMapper, @Autowired AttachmentMapper attachmentMapper,
            @Autowired MessageMapper messageMapper, @Autowired ConfigService config,
            @Autowired ApplicationEventPublisher events, @Autowired ChatAiSettingsResolver settings) {
        FileProperties properties = new FileProperties();
        properties.setRoot(root.toString());
        FileStorage storage = new FileStorage(properties);
        when(http.open("image")).thenAnswer(_ -> new ByteArrayInputStream(DATA));
        files = new FileService(fileMapper, storage, http);
        attachments = new AttachmentService(attachmentMapper, storage, http);
        messages = new MessageService(messageMapper, config, attachments, events, settings);
    }

    @Test
    void clearingHistoryDuringDownloadLeavesNoAttachment() {
        String id = UUID.randomUUID().toString();
        when(http.open("pending")).thenAnswer(_ -> {
            assertTimeoutPreemptively(Duration.ofSeconds(5), () -> assertThat(messages.clear("g:" + id)).isOne());
            return new ByteArrayInputStream(DATA);
        });

        recordImage(id, "pending");

        assertThat(messages.find(id)).isNull();
        assertThat(attachments.listByMessageId(id)).isEmpty();
        assertThat(root).isEmptyDirectory();
    }

    @Test
    void retainedMessageKeepsItsAttachmentUntilCleared() {
        String id = UUID.randomUUID().toString();
        try {
            recordImage(id, "image");
            var rows = attachments.listByMessageId(id);
            assertThat(rows).hasSize(1);
            assertThat(attachments.read(rows.getFirst())).isEqualTo(DATA);
        } finally {
            messages.clear("g:" + id);
        }
        assertThat(root).isEmptyDirectory();
    }

    @Test
    void rollbackRemovesNewFilesAndAttachments() {
        Pair pair = transactions.execute(status -> {
            Pair saved = save();
            status.setRollbackOnly();
            return saved;
        });

        assertRemoved(pair);
    }

    @Test
    void onlyCommittedDeletesRemoveFilesAndAttachments() {
        Pair pair = transactions.execute(_ -> save());
        try {
            transactions.executeWithoutResult(status -> {
                delete(pair);
                status.setRollbackOnly();
            });

            assertStored(pair);
        } finally {
            transactions.executeWithoutResult(_ -> delete(pair));
        }
        assertRemoved(pair);
    }

    @Test
    void savepointRollbackOnlyCancelsChangesMadeAfterTheSavepoint() {
        List<Pair> pairs = transactions.execute(status -> {
            Pair saved = save();
            Object point = status.createSavepoint();
            delete(saved);
            Pair canceled = save();
            status.rollbackToSavepoint(point);
            status.releaseSavepoint(point);
            return List.of(saved, canceled);
        });
        try {
            assertStored(pairs.getFirst());
            assertRemoved(pairs.getLast());
        } finally {
            delete(pairs.getFirst());
        }
    }

    private void recordImage(String id, String url) {
        var history = new HistoryMiddleware(null, messages);
        var event = new GroupMsgEvent("self", id, "u", id, "User",
                MsgContent.of(new MsgSegment.Image(url, "test.png")), false);
        history.handle(null, event, new MiddlewareChain(List.of()));
    }

    private Pair save() {
        FileInfo file = files.saveFromUrl("u", BizType.IMAGE, "image", "test.png");
        Attachment attachment = attachments.download("transaction-test", "u", "image", "test.png");
        attachments.insert(attachment);
        return new Pair(file, attachment);
    }

    private void delete(Pair pair) {
        files.delete(pair.file().id());
        attachments.deleteByMessageIds(List.of(pair.attachment().getMessageId()));
    }

    private void assertStored(Pair pair) {
        assertThat(files.read(files.find(pair.file().id()))).isEqualTo(DATA);
        assertThat(attachments.read(attachments.find(pair.attachment().getId()))).isEqualTo(DATA);
    }

    private void assertRemoved(Pair pair) {
        assertThat(files.find(pair.file().id())).isNull();
        assertThat(attachments.find(pair.attachment().getId())).isNull();
        assertThat(files.path(pair.file())).doesNotExist();
        assertThat(attachments.path(pair.attachment())).doesNotExist();
    }

    private record Pair(FileInfo file, Attachment attachment) {
    }
}
