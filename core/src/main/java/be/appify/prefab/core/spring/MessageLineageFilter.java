package be.appify.prefab.core.spring;

import be.appify.prefab.core.domain.MessageLineage;
import be.appify.prefab.core.domain.MessageLineageHeaders;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.HashMap;

/**
 * Establishes lineage for incoming HTTP requests handled by Prefab endpoints.
 */
@Component
@ConditionalOnClass(OncePerRequestFilter.class)
@ConditionalOnProperty(prefix = "prefab.lineage", name = "enabled", havingValue = "true")
public final class MessageLineageFilter extends OncePerRequestFilter {
    private final MessageLineage lineage;

    /**
     * Creates the request filter.
     */
    public MessageLineageFilter(MessageLineage lineage) {
        this.lineage = lineage;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        var headers = new HashMap<String, Object>();
        headers.put(MessageLineageHeaders.MESSAGE_ID, request.getHeader(MessageLineageHeaders.MESSAGE_ID));
        headers.put(MessageLineageHeaders.CORRELATION_IDS, request.getHeader(MessageLineageHeaders.CORRELATION_IDS));
        var context = lineage.contextFromHeaders(headers);
        response.setHeader(MessageLineageHeaders.MESSAGE_ID, context.messageId());
        if (!context.correlationIds().isEmpty()) {
            response.setHeader(
                    MessageLineageHeaders.CORRELATION_IDS,
                    MessageLineageHeaders.encode(context.correlationIds()));
        }
        try {
            lineage.runWith(context, () -> filterChain.doFilter(request, response));
        } catch (Exception exception) {
            if (exception instanceof IOException ioException) {
                throw ioException;
            }
            if (exception instanceof ServletException servletException) {
                throw servletException;
            }
            if (exception instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new ServletException("Failed to process request with message lineage", exception);
        }
    }
}
