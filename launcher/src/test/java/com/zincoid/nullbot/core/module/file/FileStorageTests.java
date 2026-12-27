package com.zincoid.nullbot.core.module.file;

import com.zincoid.nullbot.core.platform.configuration.FileProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileStorageTests {

    @Test
    void interruptedWriteRemovesThePartialFileAndLeavesInputOpen(@TempDir Path root) {
        FileProperties properties = new FileProperties();
        properties.setRoot(root.toString());
        FileStorage storage = new FileStorage(properties);
        var input = new InputStream() {
            int remaining = 32;
            boolean closed;

            @Override
            public int read() throws IOException {
                if (remaining-- <= 0) throw new IOException("Interrupted");
                return 1;
            }

            @Override
            public void close() {
                closed = true;
            }
        };

        assertThatThrownBy(() -> storage.save("broken.bin", input))
                .isInstanceOf(IOException.class)
                .hasMessage("Interrupted");

        assertThat(root).isEmptyDirectory();
        assertThat(input.closed).isFalse();
    }
}
