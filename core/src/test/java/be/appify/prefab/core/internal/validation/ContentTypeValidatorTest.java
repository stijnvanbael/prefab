package be.appify.prefab.core.internal.validation;

import be.appify.prefab.core.annotations.validation.ContentType;
import be.appify.prefab.core.domain.Binary;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContentTypeValidatorTest {

    @ContentType({"image/jpeg", "image/png"})
    private static final class AnnotationHolder {}

    private static final ContentType ANNOTATION =
            AnnotationHolder.class.getDeclaredAnnotation(ContentType.class);

    @Test
    void nullValueIsValid() {
        var validator = new ContentTypeValidator();
        validator.initialize(ANNOTATION);
        assertTrue(validator.isValid(null, null));
    }

    @Test
    void matchingContentTypeIsValid() {
        var validator = new ContentTypeValidator();
        validator.initialize(ANNOTATION);
        var binary = Binary.of("test.jpg", "image/jpeg", new byte[0]);
        assertTrue(validator.isValid(binary, null));
    }

    @Test
    void nonMatchingContentTypeIsInvalid() {
        var validator = new ContentTypeValidator();
        validator.initialize(ANNOTATION);
        var binary = Binary.of("test.txt", "text/plain", new byte[0]);
        assertFalse(validator.isValid(binary, null));
    }

    @Test
    void anotherMatchingContentTypeIsValid() {
        var validator = new ContentTypeValidator();
        validator.initialize(ANNOTATION);
        var binary = Binary.of("test.png", "image/png", new byte[0]);
        assertTrue(validator.isValid(binary, null));
    }
}
