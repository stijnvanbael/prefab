package be.appify.prefab.rest;

import be.appify.prefab.core.problem.BadRequestException;
import be.appify.prefab.core.problem.ConflictException;
import be.appify.prefab.core.problem.NotFoundException;
import jakarta.validation.ConstraintViolationException;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class PrefabProblemExceptionHandlerTest {
    private final PrefabProblemExceptionHandler handler = new PrefabProblemExceptionHandler();

    @Test
    void mapsNotFoundExceptionsToNotFoundResponses() {
        var exception = new NotFoundException("Order with id 1");

        assertMapped(exception, HttpStatus.NOT_FOUND, "NOT_FOUND", "[Order with id 1] was not found");
    }

    @Test
    void mapsConflictExceptionsToConflictResponses() {
        var exception = new ConflictException("Order already exists");

        assertMapped(exception, HttpStatus.CONFLICT, "CONFLICT", "Order already exists");
    }

    @Test
    void mapsBadRequestExceptionsToBadRequestResponses() {
        var exception = new BadRequestException("Invalid order");

        assertMapped(exception, HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Invalid order");
    }

    @Test
    void mapsConstraintViolationsToBadRequestResponses() {
        var exception = new ConstraintViolationException("Invalid order", Set.of());

        assertMapped(exception, HttpStatus.BAD_REQUEST, "CONSTRAINT_VIOLATION", "Invalid order");
    }

    @Test
    void leavesUnknownExceptionsToTheDefaultHandling() {
        assertThat(handler.canHandle(new IllegalStateException("boom"))).isFalse();
    }

    private void assertMapped(Throwable exception, HttpStatus status, String code, String message) {
        assertThat(handler.canHandle(exception)).isTrue();
        var response = handler.handle(exception);
        assertThat(response.getHttpStatus()).isEqualTo(status);
        assertThat(response.getCode()).isEqualTo(code);
        assertThat(response.getMessage()).isEqualTo(message);
        assertThat(JsonMapper.builder().build().writeValueAsString(response))
                .isEqualTo("{\"code\":\"%s\",\"message\":\"%s\"}".formatted(code, message));
    }
}
