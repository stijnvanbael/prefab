package be.appify.prefab.rest;

import be.appify.prefab.core.problem.BadRequestException;
import be.appify.prefab.core.problem.ConflictException;
import be.appify.prefab.core.problem.NotFoundException;
import jakarta.validation.ConstraintViolationException;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;

class PrefabProblemExceptionHandlerTest {
    private final PrefabProblemExceptionHandler handler = new PrefabProblemExceptionHandler();

    @Test
    void mapsNotFoundExceptionsToNotFoundResponses() {
        var exception = new NotFoundException("Order with id 1");

        assertThat(handler.canHandle(exception)).isTrue();
        assertThat(handler.handle(exception).getHttpStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void mapsConflictExceptionsToConflictResponses() {
        var exception = new ConflictException("Order already exists");

        assertThat(handler.canHandle(exception)).isTrue();
        assertThat(handler.handle(exception).getHttpStatus()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void mapsBadRequestExceptionsToBadRequestResponses() {
        var exception = new BadRequestException("Invalid order");

        assertThat(handler.canHandle(exception)).isTrue();
        assertThat(handler.handle(exception).getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void mapsConstraintViolationsToBadRequestResponses() {
        var exception = new ConstraintViolationException("Invalid order", Set.of());

        assertThat(handler.canHandle(exception)).isTrue();
        assertThat(handler.handle(exception).getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void leavesUnknownExceptionsToTheDefaultHandling() {
        assertThat(handler.canHandle(new IllegalStateException("boom"))).isFalse();
    }
}
