package be.appify.prefab.core.binary;

import be.appify.prefab.core.domain.BinaryContent;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.WritingConverter;

/** Stores the content of a {@link be.appify.prefab.core.domain.Binary} as bytes. */
@WritingConverter
public class BinaryContentToByteArrayConverter implements Converter<BinaryContent, byte[]> {

    /** Constructs a new BinaryContentToByteArrayConverter. */
    public BinaryContentToByteArrayConverter() {
    }

    @Override
    public byte[] convert(BinaryContent source) {
        return source.bytes();
    }
}
