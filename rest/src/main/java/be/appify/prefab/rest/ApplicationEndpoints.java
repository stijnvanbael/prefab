package be.appify.prefab.rest;

import be.appify.prefab.core.security.RequestTarget;
import java.util.Optional;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerMethod;

/**
 * Recognises the REST controllers of the application, generated or hand-written, as opposed to Actuator, OpenAPI and
 * error endpoints.
 */
final class ApplicationEndpoints {
    private static final String CONTROLLER_SUFFIX = "Controller";

    private ApplicationEndpoints() {
    }

    static boolean isApplicationEndpoint(Object handler) {
        return handler instanceof HandlerMethod method
                && method.getBeanType().isAnnotationPresent(RestController.class)
                && !EndpointSecurityCheck.isFrameworkType(method.getBeanType());
    }

    /**
     * The aggregate and operation of an endpoint: the controller name without {@code Controller} (a generated
     * {@code OrderController} is the aggregate {@code Order}) and the name of the controller method.
     */
    static Optional<RequestTarget> targetOf(Object handler) {
        if (!isApplicationEndpoint(handler)) {
            return Optional.empty();
        }
        var method = (HandlerMethod) handler;
        var controller = method.getBeanType().getSimpleName();
        var aggregate = controller.endsWith(CONTROLLER_SUFFIX) && controller.length() > CONTROLLER_SUFFIX.length()
                ? controller.substring(0, controller.length() - CONTROLLER_SUFFIX.length())
                : controller;
        return Optional.of(new RequestTarget(aggregate, method.getMethod().getName()));
    }
}
