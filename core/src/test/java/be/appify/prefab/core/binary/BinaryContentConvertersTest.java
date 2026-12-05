package be.appify.prefab.core.binary;

import be.appify.prefab.core.domain.BinaryContent;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BinaryContentConvertersTest {

    @Test
    void storedBytesReadBackAsEqualContent() {
        var content = BinaryContent.of(new byte[] {1, 2, 3});

        var stored = new BinaryContentToByteArrayConverter().convert(content);
        var read = new ByteArrayToBinaryContentConverter().convert(stored);

        assertThat(stored).containsExactly(1, 2, 3);
        assertThat(read).isEqualTo(content);
    }
}
