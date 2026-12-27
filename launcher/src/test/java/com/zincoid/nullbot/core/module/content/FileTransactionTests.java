package com.zincoid.nullbot.core.module.content;

import com.zincoid.nullbot.api.http.HttpService;
import com.zincoid.nullbot.api.model.BizType;
import com.zincoid.nullbot.api.model.FileInfo;
import com.zincoid.nullbot.core.platform.persistence.mapper.AttachmentMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.FileMapper;
import com.zincoid.nullbot.core.platform.persistence.po.Attachment;
import com.zincoid.nullbot.core.platform.storage.FileProperties;
import com.zincoid.nullbot.core.platform.storage.FileStorage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class FileTransactionTests {

    private static final byte[] DATA = {1, 2, 3};

    @Autowired
    private TransactionTemplate transactions;
    private FileService files;
    private AttachmentService attachments;

    @BeforeEach
    void prepare(
            @TempDir Path root, @Autowired FileMapper fileMapper, @Autowired AttachmentMapper attachmentMapper) {
        FileProperties properties = new FileProperties();
        properties.setRoot(root.toString());
        FileStorage storage = new FileStorage(properties);
        HttpService http = mock(HttpService.class);
        when(http.open("image")).thenAnswer(_ -> new ByteArrayInputStream(DATA));
        files = new FileService(fileMapper, storage, http);
        attachments = new AttachmentService(attachmentMapper, storage, http);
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

    private Pair save() {
        FileInfo file = files.saveFromUrl("u", BizType.IMAGE, "image", "test.png");
        Attachment attachment = attachments.save("transaction-test", "u", "image", "test.png");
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
