package be.appify.prefab.core.binary;

import be.appify.prefab.core.domain.BinaryContent;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;

/** Reads the stored bytes of a {@link be.appify.prefab.core.domain.Binary} into content held in memory. */
@ReadingConverter
public class ByteArrayToBinaryContentConverter implements Converter<byte[], BinaryContent> {

    /** Constructs a new ByteArrayToBinaryContentConverter. */
    public ByteArrayToBinaryContentConverter() {
    }

    @Override
    public BinaryContent convert(byte[] source) {
        return BinaryContent.of(source);
    }
}
