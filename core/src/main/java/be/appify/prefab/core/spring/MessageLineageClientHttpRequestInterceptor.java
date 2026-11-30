package be.appify.prefab.core.spring;

import be.appify.prefab.core.domain.MessageLineage;
import be.appify.prefab.core.domain.MessageLineageHeaders;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.support.HttpRequestWrapper;

/** Adds lineage metadata to outbound Spring HTTP client requests. */
public final class MessageLineageClientHttpRequestInterceptor implements ClientHttpRequestInterceptor {
    private final MessageLineage lineage;

    /** Creates the interceptor. */
    public MessageLineageClientHttpRequestInterceptor(MessageLineage lineage) {
        this.lineage = lineage;
    }

    @Override
    public ClientHttpResponse intercept(
            HttpRequest request,
            byte[] body,
            ClientHttpRequestExecution execution
    ) throws IOException {
        var outgoingHeaders = lineage.outgoingHeaders();
        if (outgoingHeaders.isEmpty()) {
            return execution.execute(request, body);
        }
        var headers = new HttpHeaders();
        headers.putAll(request.getHeaders());
        headers.remove(MessageLineageHeaders.CORRELATION_IDS);
        outgoingHeaders.forEach(headers::set);
        var wrapped = new HttpRequestWrapper(request) {
            @Override
            public HttpHeaders getHeaders() {
                return headers;
            }
        };
        return execution.execute(wrapped, body);
    }
}
