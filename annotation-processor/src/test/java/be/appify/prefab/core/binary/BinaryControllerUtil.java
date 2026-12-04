package be.appify.prefab.core.binary;

import be.appify.prefab.core.domain.BinaryUpload;
import be.appify.prefab.core.domain.Binary;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

/** Compile-time stub for generated REST controller tests that do not depend on prefab-rest. */
public final class BinaryControllerUtil {
    private BinaryControllerUtil() {
    }

    public static BinaryUpload toUpload(MultipartFile file) {
        throw new UnsupportedOperationException("This stub only supports generated-source compilation");
    }

    public static ResponseEntity<InputStreamResource> toResponseEntity(Binary binary) {
        throw new UnsupportedOperationException("This stub only supports generated-source compilation");
    }
}
