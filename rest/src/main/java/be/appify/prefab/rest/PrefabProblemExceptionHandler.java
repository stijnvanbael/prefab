package be.appify.prefab.rest;

import be.appify.prefab.core.problem.BadRequestException;
import be.appify.prefab.core.problem.ConflictException;
import be.appify.prefab.core.problem.NotFoundException;
import io.github.wimdeblauwe.errorhandlingspringbootstarter.ApiErrorResponse;
import io.github.wimdeblauwe.errorhandlingspringbootstarter.ApiExceptionHandler;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ElementKind;
import jakarta.validation.Path;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Maps the shared service error vocabulary to REST error responses.
 *
 * <p>The messages of {@link NotFoundException}, {@link ConflictException} and {@link BadRequestException} are
 * written by Prefab or the domain and are returned as they are. The message of a
 * {@link ConstraintViolationException} lists property paths, which for a method validation contain the name of an
 * internal method and parameter, so the body only carries the property name and the violation message.</p>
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
                    new ApiErrorResponse(HttpStatus.BAD_REQUEST, "CONSTRAINT_VIOLATION", messageOf(violation));
            default -> throw new IllegalArgumentException(
                    "Unsupported Prefab REST exception: " + exception.getClass().getName(), exception);
        };
    }

    private static String messageOf(ConstraintViolationException violation) {
        var violations = violation.getConstraintViolations();
        if (violations == null || violations.isEmpty()) {
            return violation.getMessage();
        }
        return violations.stream()
                .map(PrefabProblemExceptionHandler::describe)
                .distinct()
                .sorted()
                .collect(Collectors.joining(", "));
    }

    private static String describe(ConstraintViolation<?> violation) {
        return propertyName(violation)
                .map(name -> name + ": " + violation.getMessage())
                .orElseGet(violation::getMessage);
    }

    private static Optional<String> propertyName(ConstraintViolation<?> violation) {
        Path.Node last = null;
        for (var node : violation.getPropertyPath()) {
            last = node;
        }
        return Optional.ofNullable(last)
                .filter(node -> node.getKind() == ElementKind.PROPERTY)
                .map(Path.Node::getName);
    }
}
