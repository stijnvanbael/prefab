package be.appify.prefab.rest;

import io.github.wimdeblauwe.errorhandlingspringbootstarter.ApiErrorResponse;
import io.github.wimdeblauwe.errorhandlingspringbootstarter.DefaultFallbackApiExceptionHandler;
import io.github.wimdeblauwe.errorhandlingspringbootstarter.FallbackApiExceptionHandler;
import io.github.wimdeblauwe.errorhandlingspringbootstarter.mapper.ErrorCodeMapper;
import io.github.wimdeblauwe.errorhandlingspringbootstarter.mapper.ErrorMessageMapper;
import io.github.wimdeblauwe.errorhandlingspringbootstarter.mapper.HttpStatusMapper;
import java.util.Set;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Answers every exception that no handler claims without revealing what went wrong inside the application.
 *
 * <p>The error handling starter answers such an exception with its own message, which for a framework or library
 * exception can name a class, a SQL statement, a file path or a host. The exception is still logged in full by the
 * starter, so an operator finds the cause; the client gets the status and a standard reason phrase. A message is kept
 * when someone wrote it for the client: an exception that the application mapped to a status with
 * {@link ResponseStatus}, or whose message the application configured in {@code error.handling.messages}.</p>
 */
class PrefabFallbackApiExceptionHandler implements FallbackApiExceptionHandler {
    static final String INTERNAL_ERROR_CODE = "INTERNAL_ERROR";
    private static final Set<String> FRAMEWORK_PACKAGES = Set.of("org.springframework.", "jakarta.", "java.", "javax.");

    private final DefaultFallbackApiExceptionHandler delegate;
    private final ErrorMessageMapper messageMapper;

    PrefabFallbackApiExceptionHandler(
            HttpStatusMapper statusMapper,
            ErrorCodeMapper codeMapper,
            ErrorMessageMapper messageMapper
    ) {
        this.delegate = new DefaultFallbackApiExceptionHandler(statusMapper, codeMapper, messageMapper);
        this.messageMapper = messageMapper;
    }

    @Override
    public ApiErrorResponse handle(Throwable exception) {
        var response = delegate.handle(exception);
        if (isAuthoredForClient(exception)) {
            return response;
        }
        var status = response.getHttpStatus();
        var code = status.is5xxServerError() ? INTERNAL_ERROR_CODE : response.getCode();
        var safe = new ApiErrorResponse(status, code, reasonPhraseOf(status));
        safe.addErrorProperties(response.getProperties());
        return safe;
    }

    private boolean isAuthoredForClient(Throwable exception) {
        return messageMapper.getErrorMessageIfConfiguredInProperties(exception).isPresent()
                || (AnnotatedElementUtils.hasAnnotation(exception.getClass(), ResponseStatus.class)
                && FRAMEWORK_PACKAGES.stream().noneMatch(exception.getClass().getName()::startsWith));
    }

    private static String reasonPhraseOf(HttpStatusCode status) {
        var resolved = HttpStatus.resolve(status.value());
        return resolved != null ? resolved.getReasonPhrase() : "Error";
    }
}
