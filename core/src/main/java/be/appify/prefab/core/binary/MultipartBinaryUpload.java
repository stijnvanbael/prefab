package be.appify.prefab.core.binary;

import be.appify.prefab.core.domain.BinaryUpload;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.web.multipart.MultipartFile;

/**
 * Adapts a Spring {@link MultipartFile} to the transport-neutral {@link BinaryUpload}. Only the REST frontend uses
 * it, so the application layer never sees a Spring MVC type.
 *
 * @param file the uploaded file
 */
record MultipartBinaryUpload(MultipartFile file) implements BinaryUpload {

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
