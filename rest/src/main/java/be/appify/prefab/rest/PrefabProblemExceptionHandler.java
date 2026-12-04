package be.appify.prefab.rest;

import be.appify.prefab.core.problem.BadRequestException;
import be.appify.prefab.core.problem.ConflictException;
import be.appify.prefab.core.problem.NotFoundException;
import io.github.wimdeblauwe.errorhandlingspringbootstarter.ApiErrorResponse;
import io.github.wimdeblauwe.errorhandlingspringbootstarter.ApiExceptionHandler;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Maps the shared service error vocabulary to REST error responses.
 */
@Component
public class PrefabProblemExceptionHandler implements ApiExceptionHandler {

    @Override
    public boolean canHandle(Throwable exception) {
        return exception instanceof NotFoundException
                || exception instanceof ConflictException
                || exception instanceof BadRequestException
                || exception instanceof ConstraintViolationException;
    }

    @Override
    public ApiErrorResponse handle(Throwable exception) {
        return switch (exception) {
            case NotFoundException notFound ->
                    new ApiErrorResponse(HttpStatus.NOT_FOUND, "NOT_FOUND", notFound.getMessage());
            case ConflictException conflict ->
                    new ApiErrorResponse(HttpStatus.CONFLICT, "CONFLICT", conflict.getMessage());
            case BadRequestException badRequest ->
                    new ApiErrorResponse(HttpStatus.BAD_REQUEST, "BAD_REQUEST", badRequest.getMessage());
            case ConstraintViolationException violation ->
                    new ApiErrorResponse(HttpStatus.BAD_REQUEST, "CONSTRAINT_VIOLATION", violation.getMessage());
            default -> throw new IllegalArgumentException(
                    "Unsupported Prefab REST exception: " + exception.getClass().getName(), exception);
        };
    }
}
