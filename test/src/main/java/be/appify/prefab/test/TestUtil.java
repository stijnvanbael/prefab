package be.appify.prefab.test;

import be.appify.prefab.core.api.GeneratedCodeSupport;
import be.appify.prefab.core.domain.BinaryUpload;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.multipart.MultipartFile;

/**
 * Utility class for test-related operations.
 */
@GeneratedCodeSupport
public class TestUtil {

    private TestUtil() {
    }

    /**
     * Extracts the ID from the "Location" header of a ResultActions object.
     *
     * @param result the ResultActions object containing the response
     * @return the extracted ID from the "Location" header
     */
    public static String idOf(ResultActions result) {
        var location = result.andReturn().getResponse().getHeader("Location");
        assert location != null;
        return location.substring(location.lastIndexOf('/') + 1);
    }

    /**
     * Converts a MultipartFile to a MockMultipartFile.
     *
     * @param file the MultipartFile to convert
     * @return the converted MockMultipartFile
     */
    public static MockMultipartFile mockMultipartFile(MultipartFile file) {
        if (file instanceof MockMultipartFile) {
            return (MockMultipartFile) file;
        } else {
            try {
                return new MockMultipartFile(
                        file.getName(),
                        file.getOriginalFilename(),
                        file.getContentType(),
                        file.getBytes()
                );
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
    }

    /**
     * Converts a MultipartFile to the transport-neutral upload that request records hold.
     *
     * @param file the MultipartFile to convert
     * @return the upload
     */
    public static BinaryUpload upload(MultipartFile file) {
        return new TestUpload(file);
    }

    private record TestUpload(MultipartFile file) implements BinaryUpload {
        @Override
        public String name() {
            return file.getOriginalFilename();
        }

        @Override
        public String contentType() {
            return file.getContentType();
        }

        @Override
        public long size() {
            return file.getSize();
        }

        @Override
        public InputStream content() throws IOException {
            return file.getInputStream();
        }
    }

    /**
     * Converts an upload to a MockMultipartFile that is sent as the given request part.
     *
     * @param partName the name of the multipart request part
     * @param upload   the upload to convert
     * @return the converted MockMultipartFile
     */
    public static MockMultipartFile mockMultipartFile(String partName, BinaryUpload upload) {
        try (var content = upload.content()) {
            return new MockMultipartFile(partName, upload.name(), upload.contentType(), content.readAllBytes());
        } catch (IOException e) {
            throw new RuntimeException("Could not read upload: " + upload.name(), e);
        }
    }
}
