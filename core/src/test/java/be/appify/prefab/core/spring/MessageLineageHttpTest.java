package be.appify.prefab.core.spring;

import be.appify.prefab.core.domain.MessageLineage;
import be.appify.prefab.core.domain.MessageLineageHeaders;
import java.net.URI;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpRequest;
import org.springframework.http.HttpMethod;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class MessageLineageHttpTest {

    @Test
    void requestFilterPreservesOrCreatesTheRequestIdForTheWholeRequest() throws Exception {
        var lineage = new MessageLineage(true);
        var filter = new MessageLineageFilter(lineage);
        var request = new MockHttpServletRequest("POST", "/orders");
        request.addHeader(MessageLineageHeaders.MESSAGE_ID, "client-request");
        request.addHeader(MessageLineageHeaders.CORRELATION_IDS, "prior-message");
        var response = new MockHttpServletResponse();
        FilterChain chain = (servletRequest, servletResponse) -> {
            assertThat(lineage.currentMessageId()).contains("client-request");
            assertThat(lineage.currentCorrelationIds()).containsExactly("prior-message");
        };

        filter.doFilter(request, response, chain);

        assertThat(response.getHeader(MessageLineageHeaders.MESSAGE_ID)).isEqualTo("client-request");
        assertThat(response.getHeader(MessageLineageHeaders.CORRELATION_IDS)).isEqualTo("prior-message");
        assertThat(lineage.current()).isEmpty();
    }

    @Test
    void restClientInterceptorAddsFreshIdAndCurrentMessageAsCorrelation() throws Exception {
        var lineage = new MessageLineage(true);
        var interceptor = new MessageLineageClientHttpRequestInterceptor(lineage);
        var captured = new AtomicReference<HttpRequest>();
        var request = new MockClientHttpRequest(HttpMethod.GET, URI.create("https://example.test/items"));

        lineage.runWith(new MessageLineage.Context("incoming-event", List.of()), () ->
                interceptor.intercept(request, new byte[0], (outgoingRequest, body) -> {
                    captured.set(outgoingRequest);
                    return new MockClientHttpResponse(new byte[0], HttpStatus.OK);
                }));

        assertThat(captured.get().getHeaders().getFirst(MessageLineageHeaders.MESSAGE_ID))
                .isNotEqualTo("incoming-event");
        assertThat(captured.get().getHeaders().getFirst(MessageLineageHeaders.CORRELATION_IDS))
                .isEqualTo("incoming-event");
    }

    @Test
    void restClientInterceptorAddsAnIdButNoCorrelationWithoutAnActiveCause() throws Exception {
        var interceptor = new MessageLineageClientHttpRequestInterceptor(new MessageLineage(true));
        var captured = new AtomicReference<HttpRequest>();
        var request = new MockClientHttpRequest(HttpMethod.GET, URI.create("https://example.test/items"));
        request.getHeaders().set(MessageLineageHeaders.CORRELATION_IDS, "stale-cause");

        interceptor.intercept(request, new byte[0], (outgoingRequest, body) -> {
            captured.set(outgoingRequest);
            return new MockClientHttpResponse(new byte[0], HttpStatus.OK);
        });

        assertThat(captured.get().getHeaders().getFirst(MessageLineageHeaders.MESSAGE_ID)).isNotBlank();
        assertThat(captured.get().getHeaders().getFirst(MessageLineageHeaders.CORRELATION_IDS)).isNull();
    }

    @Test
    @SuppressWarnings("removal")
    void registersLineageAndAddsAnInterceptorToSpringManagedClients() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MessageLineageConfiguration.class))
                .withUserConfiguration(MessageLineageHttpConfiguration.class)
                .withBean(RestTemplate.class, RestTemplate::new)
                .withBean(RestClient.Builder.class, RestClient::builder)
                .withPropertyValues("prefab.lineage.enabled=true")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(MessageLineage.class).enabled()).isTrue();
                    assertThat(context.getBean(RestTemplate.class).getInterceptors())
                            .anyMatch(MessageLineageClientHttpRequestInterceptor.class::isInstance);
                    context.getBean(RestClient.Builder.class).requestInterceptors(interceptors ->
                            assertThat(interceptors)
                                    .anyMatch(MessageLineageClientHttpRequestInterceptor.class::isInstance));
                });
    }

    @Test
    void springManagedRestClientSendsLineage() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MessageLineageConfiguration.class))
                .withUserConfiguration(MessageLineageHttpConfiguration.class)
                .withBean(RestClient.Builder.class, RestClient::builder)
                .withPropertyValues("prefab.lineage.enabled=true")
                .run(context -> {
                    var builder = context.getBean(RestClient.Builder.class);
                    var server = MockRestServiceServer.bindTo(builder).build();
                    server.expect(requestTo("https://example.test/items"))
                            .andExpect(request -> {
                                assertThat(request.getHeaders().getFirst(MessageLineageHeaders.MESSAGE_ID)).isNotBlank();
                                assertThat(request.getHeaders().getFirst(MessageLineageHeaders.CORRELATION_IDS))
                                        .isEqualTo("incoming-event");
                            })
                            .andRespond(withSuccess());

                    context.getBean(MessageLineage.class).runWith(
                            new MessageLineage.Context("incoming-event", List.of()),
                            () -> builder.build().get().uri("https://example.test/items").retrieve().toBodilessEntity());
                    server.verify();
                });
    }

    @Test
    @SuppressWarnings("removal")
    void doesNotInstallHttpInterceptorsWhenDisabled() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MessageLineageConfiguration.class))
                .withUserConfiguration(MessageLineageHttpConfiguration.class)
                .withBean(RestTemplate.class, RestTemplate::new)
                .withBean(RestClient.Builder.class, RestClient::builder)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(MessageLineage.class).enabled()).isFalse();
                    assertThat(context.getBean(RestTemplate.class).getInterceptors())
                            .noneMatch(MessageLineageClientHttpRequestInterceptor.class::isInstance);
                    context.getBean(RestClient.Builder.class).requestInterceptors(interceptors ->
                            assertThat(interceptors)
                                    .noneMatch(MessageLineageClientHttpRequestInterceptor.class::isInstance));
                });
    }
}
