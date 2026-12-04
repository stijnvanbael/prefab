package be.appify.prefab.thymeleaf;

import be.appify.prefab.core.domain.Binary;
import be.appify.prefab.core.domain.BinaryUpload;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ServerErrorException;

/** Adapts binary values at the screen's web boundary without requiring the REST frontend. */
public final class ScreenBinary {
    private ScreenBinary() {
    }

    /**
     * Adapts a submitted file to the application-layer upload.
     *
     * @param file the submitted file
     * @return the upload
     */
    public static BinaryUpload upload(MultipartFile file) {
        return new ScreenUpload(file);
    }

    /**
     * Builds a download response for generated screen controllers.
     *
     * @param binary the stored binary
     * @return the download response
     */
    public static ResponseEntity<InputStreamResource> download(Binary binary) {
        try {
            return ResponseEntity.ok()
                    .header("Content-Disposition", "attachment; filename=\"" + binary.name() + "\"")
                    .contentType(MediaType.parseMediaType(binary.contentType()))
                    .body(new InputStreamResource(new FileInputStream(binary.data())));
        } catch (FileNotFoundException e) {
            throw new ServerErrorException("Failed to resolve binary file", e);
        }
    }

    private record ScreenUpload(MultipartFile file) implements BinaryUpload {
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
}
