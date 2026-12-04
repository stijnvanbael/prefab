package be.appify.prefab.rest;

import be.appify.prefab.core.annotations.validation.ContentType;
import be.appify.prefab.core.annotations.validation.FileSize;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import static org.assertj.core.api.Assertions.assertThat;

class MultipartConstraintConfigurationTest {

    @Test
    void registersMultipartValidatorsForCoreFileConstraints() {
        var configuration = Validation.byDefaultProvider().configure();
        new MultipartConstraintConfiguration()
                .prefabMultipartConstraintCustomizer()
                .customize(configuration);

        try (var factory = configuration.buildValidatorFactory()) {
            var upload = new Upload(new MockMultipartFile(
                    "file", "file.txt", "text/plain", new byte[]{1, 2, 3, 4, 5}));

            var violations = factory.getValidator().validate(upload);

            assertThat(violations).hasSize(2);
            assertThat(violations).anySatisfy(violation ->
                    assertThat(violation.getConstraintDescriptor().getAnnotation()).isInstanceOf(ContentType.class));
            assertThat(violations).anySatisfy(violation ->
                    assertThat(violation.getConstraintDescriptor().getAnnotation()).isInstanceOf(FileSize.class));
        }
    }

    private record Upload(
            @ContentType({"image/png"})
            @FileSize(max = 4)
            MultipartFile file
    ) {
    }
}
