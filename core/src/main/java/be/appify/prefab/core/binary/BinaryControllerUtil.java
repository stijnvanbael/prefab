package be.appify.prefab.core.binary;

import be.appify.prefab.core.api.GeneratedCodeSupport;
import be.appify.prefab.core.domain.Binary;
import be.appify.prefab.core.domain.BinaryUpload;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ServerErrorException;

import java.io.FileInputStream;
import java.io.FileNotFoundException;

/** Utility class for Binary controller operations */
@GeneratedCodeSupport
public class BinaryControllerUtil {

    private BinaryControllerUtil() {
        // Utility class
    }

    /**
     * Adapt an uploaded multipart file to the transport-neutral upload the application layer works with.
     * @param file the uploaded file
     * @return the upload
     */
    public static BinaryUpload toUpload(MultipartFile file) {
        return new MultipartBinaryUpload(file);
    }

    /**
     * Convert a Binary object to a ResponseEntity for file download
     * @param binary the Binary object to convert
     * @return ResponseEntity containing the binary data as an InputStreamResource
     */
    public static ResponseEntity<InputStreamResource> toResponseEntity(Binary binary) {
        try {
            return ResponseEntity.ok()
                    .header("Content-Disposition", "attachment; filename=\"" + binary.name() + "\"")
                    .contentType(MediaType.parseMediaType(binary.contentType()))
                    .body(new InputStreamResource(new FileInputStream(binary.data())));
        } catch (FileNotFoundException e) {
            throw new ServerErrorException("Failed to resolve binary file", e);
        }
    }
}
