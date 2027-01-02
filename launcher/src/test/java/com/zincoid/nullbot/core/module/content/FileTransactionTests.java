package com.zincoid.nullbot.core.module.content;

import com.zincoid.nullbot.api.http.HttpService;
import com.zincoid.nullbot.api.model.BizType;
import com.zincoid.nullbot.api.model.FileInfo;
import com.zincoid.nullbot.core.bot.middleware.HistoryMiddleware;
import com.zincoid.nullbot.core.bot.middleware.MiddlewareChain;
import com.zincoid.nullbot.core.module.config.ChatAiSettingsResolver;
import com.zincoid.nullbot.core.module.config.ConfigKey;
import com.zincoid.nullbot.core.module.config.ConfigService;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.enums.MessageRole;
import com.zincoid.nullbot.core.platform.persistence.mapper.AttachmentMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.FileMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.MessageMapper;
import com.zincoid.nullbot.core.platform.persistence.po.Attachment;
import com.zincoid.nullbot.core.platform.persistence.po.Message;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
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
    private final ConfigService config = mock(ConfigService.class);
    private MessageService messages;
    private FileService files;
    private AttachmentService attachments;
    private AttachmentMapper attachmentRows;
    private MessageMapper messageRows;

    @BeforeEach
    void prepare(
            @Autowired FileMapper fileMapper, @Autowired AttachmentMapper attachmentMapper,
            @Autowired MessageMapper messageMapper,
            @Autowired ApplicationEventPublisher events, @Autowired ChatAiSettingsResolver settings) {
        FileProperties properties = new FileProperties();
        properties.setRoot(root.toString());
        FileStorage storage = new FileStorage(properties);
        when(http.open("image")).thenAnswer(_ -> new ByteArrayInputStream(DATA));
        files = new FileService(fileMapper, storage, http);
        attachmentRows = mock(AttachmentMapper.class, delegatesTo(attachmentMapper));
        attachments = new AttachmentService(attachmentRows, storage, http);
        messageRows = mock(MessageMapper.class, delegatesTo(messageMapper));
        when(config.getInt(ConfigKey.MESSAGE_HISTORY_MAX_LENGTH)).thenReturn(300);
        messages = new MessageService(messageRows, config, attachments, events, settings, transactions);
    }

    @Test
    void failedAttachmentRemovalLeavesTheWholeBatchIntact(@Autowired AttachmentMapper mapper) throws IOException {
        String id = UUID.randomUUID().toString();
        recordImage(id, "image");
        var failure = new DataIntegrityViolationException("attachment deletion failed");
        doThrow(failure).doAnswer(delegatesTo(mapper)).when(attachmentRows).deleteByIds(anyCollection());
        try {
            assertThatThrownBy(() -> messages.clear("g:" + id)).isSameAs(failure);
            assertThat(messages.window("g:" + id)).hasSize(1);
            try (var paths = Files.list(root)) {
                assertThat(paths).hasSize(1);
            }
        } finally {
            messages.clear("g:" + id);
        }
        assertThat(root).isEmptyDirectory();
    }

    @Test
    void failedSecondBatchRestoresItsFilesAndCanBeRetried(@Autowired MessageMapper mapper) {
        String id = UUID.randomUUID().toString();
        String chat = "g:" + id;
        recordImage(id, "image");
        var first = attachments.listByMessageId(messages.find(chat, id).getId()).getFirst();
        var last = message(id, "last");
        transactions.executeWithoutResult(_ -> {
            for (int i = 0; i < 255; i++) {
                mapper.insert(message(id, String.valueOf(i)));
            }
            mapper.insert(last);
        });
        messages.attach(last, "image", "image.png");
        var retained = attachments.listByMessageId(last.getId()).getFirst();
        var failure = new DataIntegrityViolationException("message deletion failed");
        doAnswer(delegatesTo(mapper)).doThrow(failure).doAnswer(delegatesTo(mapper))
                .when(messageRows).deleteByIds(anyCollection());
        try {
            assertThatThrownBy(() -> messages.clear(chat)).isSameAs(failure);
            assertThat(attachments.path(first)).doesNotExist();
            assertThat(messages.window(chat)).extracting(Message::getId).containsExactly(last.getId());
            assertThat(attachments.read(attachments.find(retained.getId()))).isEqualTo(DATA);
        } finally {
            messages.clear(chat);
        }
        assertThat(root).isEmptyDirectory();
    }

    @Test
    void failedTrimKeepsTheNewMessageAndOldAttachments(@Autowired MessageMapper mapper) {
        String id = UUID.randomUUID().toString();
        String chat = "g:" + id;
        recordImage(id, "image");
        var first = attachments.listByMessageId(messages.find(chat, id).getId()).getFirst();
        when(config.getInt(ConfigKey.MESSAGE_HISTORY_MAX_LENGTH)).thenReturn(1);
        doThrow(new DataIntegrityViolationException("trim failed")).doAnswer(delegatesTo(mapper))
                .when(messageRows).deleteByIds(anyCollection());
        try {
            assertThat(messages.record(message(id, "next"))).isTrue();
            assertThat(messages.find(chat, "next")).isNotNull();
            assertThat(attachments.read(attachments.find(first.getId()))).isEqualTo(DATA);
        } finally {
            messages.clear(chat);
        }
    }

    @Test
    void redeliveryDoesNotDownloadAnImageTwice() throws Exception {
        String id = UUID.randomUUID().toString();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var start = new CyclicBarrier(2);
            var other = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return recordImage(id, "image");
            });
            start.await(5, TimeUnit.SECONDS);
            assertThat(recordImage(id, "image")).isNotEqualTo(other.get(5, TimeUnit.SECONDS));
            assertThat(recordImage(id, "image")).isTrue();
            verify(http).open("image");
        } finally {
            messages.clear("g:" + id);
        }
    }

    @Test
    void aLateImageCannotFollowAReusedPlatformId() throws IOException {
        String id = UUID.randomUUID().toString();
        when(http.open("pending")).thenAnswer(_ -> {
            assertThat(messages.clear("g:" + id)).isOne();
            recordImage(id, "image");
            return new ByteArrayInputStream(DATA);
        });
        try {
            recordImage(id, "pending");
            try (var files = Files.list(root)) {
                assertThat(files).hasSize(1);
            }
        } finally {
            messages.clear("g:" + id);
        }
        assertThat(root).isEmptyDirectory();
    }

    @Test
    void clearingHistoryDuringDownloadLeavesNoAttachment() {
        String id = UUID.randomUUID().toString();
        when(http.open("pending")).thenAnswer(_ -> {
            assertTimeoutPreemptively(Duration.ofSeconds(5), () -> assertThat(messages.clear("g:" + id)).isOne());
            return new ByteArrayInputStream(DATA);
        });

        recordImage(id, "pending");

        assertThat(messages.find("g:" + id, id)).isNull();
        assertThat(root).isEmptyDirectory();
    }

    @Test
    void retainedMessageKeepsItsAttachmentUntilCleared() {
        String id = UUID.randomUUID().toString();
        try {
            recordImage(id, "image");
            var rows = attachments.listByMessageId(messages.find("g:" + id, id).getId());
            assertThat(rows).hasSize(1);
            assertThat(attachments.read(rows.getFirst())).isEqualTo(DATA);
        } finally {
            messages.clear("g:" + id);
        }
        assertThat(root).isEmptyDirectory();
    }

    @Test
    void diskCleanupFailureDoesNotUndoCommittedDeletes() throws IOException {
        String id = UUID.randomUUID().toString();
        String chat = "g:" + id;
        recordImage(id, "image");
        var attachment = attachments.listByMessageId(messages.find(chat, id).getId()).getFirst();
        Path path = attachments.path(attachment);
        Files.delete(path);
        // A nonempty directory makes deletion fail without relying on permissions
        Files.createDirectory(path);
        Files.write(path.resolve("occupied"), DATA);

        assertThat(messages.clear(chat)).isOne();
        assertThat(attachments.find(attachment.getId())).isNull();
        assertThat(messages.window(chat)).isEmpty();
        assertThat(path).isDirectory();
    }

    @Test
    void collectionAndHistoryDeleteOnlyTheirOwnCopies() {
        String id = UUID.randomUUID().toString();
        String chat = "g:" + id;
        FileInfo saved = files.saveFromUrl("u", BizType.IMAGE, "image", "test.png");
        try {
            recordImage(id, "image");
            messages.clear(chat);
            assertThat(files.read(files.find(saved.id()))).isEqualTo(DATA);

            recordImage(id, "image");
            var attachment = attachments.listByMessageId(messages.find(chat, id).getId()).getFirst();
            files.delete(saved.id());
            assertThat(files.path(saved)).doesNotExist();
            assertThat(attachments.read(attachments.find(attachment.getId()))).isEqualTo(DATA);
        } finally {
            messages.clear(chat);
            if (files.find(saved.id()) != null) {
                files.delete(saved.id());
            }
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

    private boolean recordImage(String id, String url) {
        var history = new HistoryMiddleware(null, messages);
        var event = new GroupMsgEvent("self", id, "u", id, "User",
                MsgContent.of(new MsgSegment.Image(url, "test.png")), false);
        return new MiddlewareChain(List.of(history)).process(null, event);
    }

    private Pair save() {
        FileInfo file = files.saveFromUrl("u", BizType.IMAGE, "image", "test.png");
        String id = UUID.randomUUID().toString();
        recordImage(id, "image");
        long recordId = messages.find("g:" + id, id).getId();
        return new Pair(file, attachments.listByMessageId(recordId).getFirst());
    }

    private void delete(Pair pair) {
        files.delete(pair.file().id());
        messages.remove(List.of(pair.attachment().getMessageId()));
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

    private static Message message(String group, String externalId) {
        return Message.builder().chatType(ChatType.GROUP).targetId(group).externalId(externalId)
                .senderId("u").senderName("User").role(MessageRole.USER).content("hello")
                .createdAt(LocalDateTime.now()).build();
    }

    private record Pair(FileInfo file, Attachment attachment) {
    }
}
