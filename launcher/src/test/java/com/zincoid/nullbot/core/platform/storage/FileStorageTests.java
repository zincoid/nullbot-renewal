package com.zincoid.nullbot.core.platform.storage;

import com.zincoid.nullbot.api.exception.BotException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileStorageTests {

    @Test
    void correctedDisplayNamesFitTheColumnAndLongSuffixesStayOffDisk(@TempDir Path root) throws IOException {
        FileProperties properties = new FileProperties();
        properties.setRoot(root.toString());
        FileStorage storage = new FileStorage(properties);
        byte[] header = {(byte) 0x89, 'P', 'N', 'G'};
        String base = "图".repeat(252);
        assertThatThrownBy(() -> storage.save(base + "x", new ByteArrayInputStream(header)))
                .isInstanceOf(BotException.class);
        var invalid = new ByteArrayInputStream(header) {
            @Override
            public long transferTo(OutputStream output) {
                return -1;
            }
        };
        assertThatThrownBy(() -> storage.save("broken.png", invalid)).isInstanceOf(IOException.class);
        assertThat(root).isEmptyDirectory();
        var image = storage.save(base, new ByteArrayInputStream(header));
        assertThat(image.original()).isEqualTo(base + ".png");
        var empty = storage.save("a." + "x".repeat(254), InputStream.nullInputStream());
        assertThat(empty.stored()).endsWith(".bin");
        assertThat(empty.size()).isZero();
    }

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
