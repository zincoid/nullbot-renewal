package com.zincoid.nullbot.core.module.content;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.http.HttpService;
import com.zincoid.nullbot.core.platform.persistence.mapper.AttachmentMapper;
import com.zincoid.nullbot.core.platform.persistence.po.Attachment;
import com.zincoid.nullbot.core.platform.storage.FileProperties;
import com.zincoid.nullbot.core.platform.storage.FileStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataIntegrityViolationException;

import java.io.ByteArrayInputStream;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AttachmentServiceTests {

    @Test
    void failedInsertRemovesTheDownloadedFileAndPreservesTheCause(@TempDir Path root) {
        FileProperties properties = new FileProperties();
        properties.setRoot(root.toString());
        HttpService http = mock(HttpService.class);
        when(http.open("image")).thenReturn(new ByteArrayInputStream(new byte[]{1, 2, 3}));
        AttachmentMapper mapper = mock(AttachmentMapper.class);
        var failure = new DataIntegrityViolationException("insert failed");
        when(mapper.insert(any(Attachment.class))).thenThrow(failure);
        var attachments = new AttachmentService(mapper, new FileStorage(properties), http);

        assertThatThrownBy(() -> attachments.save("m", "u", "image", "image.png"))
                .isInstanceOf(BotException.class)
                .hasCause(failure);
        assertThat(root).isEmptyDirectory();
    }
}
