package be.appify.prefab.rest;

import jakarta.servlet.FilterChain;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.util.StreamUtils;
import org.springframework.util.unit.DataSize;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequestBodyLimitFilterTest {
    private final RequestBodyLimitFilter filter = new RequestBodyLimitFilter(DataSize.ofBytes(16));
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @Test
    void passesABodyWithinTheLimit() throws Exception {
        var request = json("x".repeat(16));

        var read = filterReading(request);

        assertThat(read).isEqualTo("x".repeat(16));
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void answers413WithoutReadingABodyThatAnnouncesTooManyBytes() throws Exception {
        var chain = new MockFilterChain();

        filter.doFilter(json("x".repeat(17)), response, chain);

        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentAsString()).startsWith("{\"code\":\"CONTENT_TOO_LARGE\"");
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void cutsOffABodyWithoutLengthThatPassesTheLimit() {
        var request = new MockHttpServletRequest() {
            @Override
            public long getContentLengthLong() {
                return -1;
            }
        };
        request.setContentType(MediaType.APPLICATION_JSON_VALUE);
        request.setContent("x".repeat(40).getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> filterReading(request)).isInstanceOf(IOException.class)
                .hasMessageContaining("larger than 16 bytes");
    }

    @Test
    void leavesMultipartRequestsToSpring() throws Exception {
        var request = json("x".repeat(100));
        request.setContentType(MediaType.MULTIPART_FORM_DATA_VALUE + "; boundary=abc");
        var chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).isSameAs(request);
    }

    private String filterReading(MockHttpServletRequest request) throws Exception {
        var body = new String[1];
        FilterChain chain = (servletRequest, servletResponse) ->
                body[0] = StreamUtils.copyToString(servletRequest.getInputStream(), StandardCharsets.UTF_8);
        filter.doFilter(request, response, chain);
        return body[0];
    }

    private static MockHttpServletRequest json(String body) {
        var request = new MockHttpServletRequest("POST", "/orders");
        request.setContentType(MediaType.APPLICATION_JSON_VALUE);
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        return request;
    }
}
