package be.appify.prefab.rest;

import io.github.wimdeblauwe.errorhandlingspringbootstarter.ErrorHandlingProperties;
import io.github.wimdeblauwe.errorhandlingspringbootstarter.mapper.ErrorCodeMapper;
import io.github.wimdeblauwe.errorhandlingspringbootstarter.mapper.ErrorMessageMapper;
import io.github.wimdeblauwe.errorhandlingspringbootstarter.mapper.HttpStatusMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import static org.assertj.core.api.Assertions.assertThat;

class PrefabFallbackApiExceptionHandlerTest {
    private static final String SECRET = "could not execute statement [select * from orders where key = 'hunter2']";

    private final ErrorHandlingProperties properties = new ErrorHandlingProperties();

    @Test
    void anUnexpectedExceptionAnswersAGenericServerError() {
        var response = handler().handle(new IllegalStateException(SECRET));

        assertThat(response.getHttpStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getCode()).isEqualTo("INTERNAL_ERROR");
        assertThat(response.getMessage()).isEqualTo("Internal Server Error");
    }

    @Test
    void anExceptionMappedToAStatusKeepsItsStatusAndCodeButNotItsMessage() {
        properties.setHttpStatuses(Map.of(IllegalStateException.class.getName(), HttpStatus.CONFLICT));

        var response = handler().handle(new IllegalStateException(SECRET));

        assertThat(response.getHttpStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getCode()).isEqualTo("ILLEGAL_STATE");
        assertThat(response.getMessage()).isEqualTo("Conflict");
    }

    @Test
    void anApplicationExceptionWithAResponseStatusKeepsItsMessage() {
        var response = handler().handle(new QuotaExceededException());

        assertThat(response.getHttpStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(response.getMessage()).isEqualTo("Quota of 5 orders reached");
    }

    @Test
    void aMessageConfiguredByTheApplicationIsKept() {
        properties.setMessages(Map.of(IllegalStateException.class.getName(), "Try again later"));

        var response = handler().handle(new IllegalStateException(SECRET));

        assertThat(response.getMessage()).isEqualTo("Try again later");
    }

    private PrefabFallbackApiExceptionHandler handler() {
        return new PrefabFallbackApiExceptionHandler(
                new HttpStatusMapper(properties, List.of()),
                new ErrorCodeMapper(properties),
                new ErrorMessageMapper(properties));
    }

    @ResponseStatus(HttpStatus.TOO_MANY_REQUESTS)
    private static class QuotaExceededException extends RuntimeException {
        QuotaExceededException() {
            super("Quota of 5 orders reached");
        }
    }
}
