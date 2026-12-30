package com.zincoid.nullbot.core.module.content;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.http.HttpService;
import com.zincoid.nullbot.api.model.BizType;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.mapper.AttachmentMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.FileMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.MessageMapper;
import com.zincoid.nullbot.core.platform.persistence.po.Attachment;
import com.zincoid.nullbot.core.platform.persistence.po.Message;
import com.zincoid.nullbot.core.platform.storage.FileProperties;
import com.zincoid.nullbot.core.platform.storage.FileStorage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataIntegrityViolationException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AttachmentServiceTests {

    @TempDir
    private Path root;

    private final HttpService http = mock(HttpService.class);
    private final AttachmentMapper mapper = mock(AttachmentMapper.class);
    private final MessageMapper owners = mock(MessageMapper.class);
    private FileStorage storage;
    private AttachmentService attachments;
    private MessageService messages;

    @BeforeEach
    void prepare() {
        FileProperties properties = new FileProperties();
        properties.setRoot(root.toString());
        storage = new FileStorage(properties);
        attachments = new AttachmentService(mapper, storage, http);
        messages = new MessageService(owners, null, attachments, null, null, null);
    }

    @Test
    void failedInsertRemovesTheDownloadedFileAndPreservesTheCause() {
        when(http.open("image")).thenReturn(new ByteArrayInputStream(new byte[]{1, 2, 3}));
        var failure = new DataIntegrityViolationException("insert failed");
        when(mapper.insert(any(Attachment.class))).thenThrow(failure);

        Message message = owner("a");
        when(owners.selectById(1L)).thenReturn(message);

        assertThatThrownBy(() -> messages.attach(message, "image", "image.png"))
                .isInstanceOf(BotException.class)
                .hasCause(failure);
        assertThat(root).isEmptyDirectory();
    }

    @Test
    void ignoresReusedMessageIdInAnotherChat() {
        when(http.open("image")).thenReturn(new ByteArrayInputStream(new byte[]{1}));
        when(owners.selectById(1L)).thenReturn(owner("b"));

        messages.attach(owner("a"), "image", "photo.png");

        verifyNoInteractions(mapper);
        assertThat(root).isEmptyDirectory();
    }

    @Test
    void failedDownloadCloseLeavesNoFileOrRecord() {
        when(http.open("image")).thenAnswer(_ -> new ByteArrayInputStream(new byte[]{1}) {
            @Override
            public void close() throws IOException {
                throw new IOException("close failed");
            }
        });
        FileMapper fileMapper = mock(FileMapper.class);
        var files = new FileService(fileMapper, storage, http);

        assertThatThrownBy(() -> files.saveFromUrl("u", BizType.IMAGE, "image", "test.png"))
                .isInstanceOf(BotException.class).hasCauseInstanceOf(IOException.class);
        assertThatThrownBy(() -> attachments.download(1L, "image", "test.png"))
                .isInstanceOf(BotException.class).hasCauseInstanceOf(IOException.class);
        verifyNoInteractions(fileMapper, mapper);
        assertThat(root).isEmptyDirectory();
    }

    private static Message owner(String groupId) {
        return Message.builder().id(1L).chatType(ChatType.GROUP).targetId(groupId).senderId("u").build();
    }
}
