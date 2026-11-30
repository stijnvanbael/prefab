package be.appify.prefab.thymeleaf;

import be.appify.prefab.core.problem.BadRequestException;
import be.appify.prefab.core.problem.ConflictException;
import be.appify.prefab.core.problem.NotFoundException;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.ModelAndView;

/**
 * Renders the failures of the generated screen controllers as server-rendered error screens: not found, invalid
 * request, conflict and unexpected failures. It maps the error vocabulary of the generated services to the screen
 * protocol, as the REST frontend maps it to problem responses. Security decisions are not handled here: an access
 * exception reaches the security filter chain, which redirects to the login or answers 403.
 */
@ControllerAdvice(annotations = PrefabScreens.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ScreenExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ScreenExceptionHandler.class);

    private final ScreenViews views;

    /**
     * Creates the handler.
     *
     * @param views resolves the error template
     */
    public ScreenExceptionHandler(ScreenViews views) {
        this.views = views;
    }

    /**
     * Renders a missing aggregate.
     *
     * @param exception the failure
     * @return the error screen with status 404
     */
    @ExceptionHandler(NotFoundException.class)
    public ModelAndView notFound(NotFoundException exception) {
        return render(ErrorScreen.notFound("The page you asked for does not exist."));
    }

    /**
     * Renders a request that the application cannot process.
     *
     * @param exception the failure
     * @return the error screen with status 400
     */
    @ExceptionHandler({BadRequestException.class, ConstraintViolationException.class,
            MethodArgumentTypeMismatchException.class})
    public ModelAndView badRequest(Exception exception) {
        log.debug("Rejected a screen request", exception);
        return render(ErrorScreen.badRequest("The request could not be processed. Check the values and try again."));
    }

    /**
     * Renders a conflicting request.
     *
     * @param exception the failure
     * @return the error screen with status 409
     */
    @ExceptionHandler(ConflictException.class)
    public ModelAndView conflict(ConflictException exception) {
        return render(ErrorScreen.conflict("The item was changed in the meantime. Reload the page and try again."));
    }

    /**
     * Renders every other failure with its own status when it knows one, and as a plain failure otherwise. The
     * cause is logged; it is never shown.
     *
     * @param exception the failure
     * @return the error screen
     * @throws Exception when the failure is a security decision, which the security filter chain must handle
     */
    @ExceptionHandler(Exception.class)
    public ModelAndView failure(Exception exception) throws Exception {
        if (SecurityExceptions.isAccessDenied(exception)) {
            throw exception;
        }
        if (exception instanceof ErrorResponse response && response.getStatusCode().is4xxClientError()) {
            return render(statusOf(response.getStatusCode()));
        }
        log.error("Screen request failed", exception);
        return render(ErrorScreen.failure());
    }

    private static ErrorScreen statusOf(HttpStatusCode status) {
        return status.value() == 404
                ? ErrorScreen.notFound("The page you asked for does not exist.")
                : ErrorScreen.badRequest("The request could not be processed.");
    }

    private ModelAndView render(ErrorScreen screen) {
        var view = new ModelAndView(views.error());
        view.addObject("screen", screen);
        view.setStatus(screen.httpStatus());
        return view;
    }
}
