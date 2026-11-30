package be.appify.prefab.thymeleaf;

import be.appify.prefab.core.domain.BinaryUpload;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * What an operation demands of an uploaded file: that there is one, how large it may be and which media types it may
 * have. The generated service does not check these yet, and the form input cannot be trusted anyway, so the form page
 * enforces them on submit.
 *
 * @param required     whether a file must be given
 * @param maxSize      the largest accepted size in bytes; negative when the size is not limited
 * @param contentTypes the accepted media types; empty when any is accepted
 */
public record UploadRule(boolean required, long maxSize, List<String> contentTypes) {

    /** Copies the list so that the record stays immutable. */
    public UploadRule {
        contentTypes = List.copyOf(contentTypes);
    }

    /**
     * Checks a submitted file.
     *
     * @param upload the file; empty when none was chosen
     * @return what is wrong with it; empty when it is acceptable
     */
    public Optional<String> violation(Optional<BinaryUpload> upload) {
        if (upload.isEmpty()) {
            return required ? Optional.of("Choose a file.") : Optional.empty();
        }
        var file = upload.get();
        if (maxSize >= 0 && file.size() > maxSize) {
            return Optional.of("The file is too large. It may be at most %d bytes.".formatted(maxSize));
        }
        if (!contentTypes.isEmpty() && !accepts(file.contentType())) {
            return Optional.of("This type of file is not accepted. Use one of: %s."
                    .formatted(contentTypes.stream().collect(Collectors.joining(", "))));
        }
        return Optional.empty();
    }

    private boolean accepts(String contentType) {
        var type = contentType == null ? "" : contentType.split(";", 2)[0].trim();
        return contentTypes.stream().anyMatch(type::equalsIgnoreCase);
    }
}
