package be.appify.prefab.mongodb.spring.data.mongodb;

import be.appify.prefab.core.domain.BinaryContent;
import org.bson.types.Binary;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;

/** Reads binary data stored in MongoDB into the in-memory content of a Prefab {@code Binary}. */
@ReadingConverter
public class BsonBinaryToBinaryContentConverter implements Converter<Binary, BinaryContent> {

    /** Constructs a new BsonBinaryToBinaryContentConverter. */
    public BsonBinaryToBinaryContentConverter() {
    }

    @Override
    public BinaryContent convert(Binary source) {
        return BinaryContent.of(source.getData());
    }
}
