package be.appify.prefab.rest;

import be.appify.prefab.core.security.RequestTarget;
import be.appify.prefab.core.security.RequestTargetResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Finds the controller method that a request would reach, so that a request rejected by the security filter chain,
 * before Spring MVC dispatches it, is still attributed to an aggregate and operation.
 */
class HandlerMappingRequestTargetResolver implements RequestTargetResolver {
    private static final Logger log = LoggerFactory.getLogger(HandlerMappingRequestTargetResolver.class);

    private final ObjectProvider<RequestMappingHandlerMapping> handlerMappings;

    HandlerMappingRequestTargetResolver(ObjectProvider<RequestMappingHandlerMapping> handlerMappings) {
        this.handlerMappings = handlerMappings;
    }

    @Override
    public RequestTarget resolve(HttpServletRequest request) {
        return handlerMappings.orderedStream()
                .map(mapping -> handlerOf(mapping, request))
                .flatMap(handler -> ApplicationEndpoints.targetOf(handler).stream())
                .findFirst()
                .orElseGet(RequestTarget::unknown);
    }

    private static Object handlerOf(RequestMappingHandlerMapping mapping, HttpServletRequest request) {
        try {
            var chain = mapping.getHandler(request);
            return chain != null ? chain.getHandler() : null;
        } catch (Exception e) {
            log.debug("No handler resolved for a rejected request", e);
            return null;
        }
    }
}
