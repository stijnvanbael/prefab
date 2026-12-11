package be.appify.prefab.security;

import be.appify.prefab.core.owner.OwnerRequiredException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;

import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

@ControllerAdvice
class SecurityExceptionHandling {
    @ResponseStatus(value = UNAUTHORIZED)
    @ExceptionHandler(InsufficientAuthenticationException.class)
    void handleInsufficientAuthentication() {
        // Nothing to do
    }

    @ResponseStatus(value = UNAUTHORIZED)
    @ExceptionHandler(OwnerRequiredException.class)
    void handleOwnerRequired() {
        // Nothing to do
    }

    @ResponseStatus(value = FORBIDDEN)
    @ExceptionHandler(AccessDeniedException.class)
    void handleAccessDenied() {
        // Nothing to do
    }
}
