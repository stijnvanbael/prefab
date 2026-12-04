package be.appify.prefab.processor;

import be.appify.prefab.processor.frontend.ExposedOperations;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.RestEndpoints;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.FieldSpec;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.TypeSpec;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

/** Generates REST endpoint security conformance tests. */
final class RestSecurityConformanceWriter {
    private static final ClassName INTEGRATION_TEST = ClassName.get("be.appify.prefab.test", "IntegrationTest");
    private static final ClassName TEST_PROPERTY_SOURCE = ClassName.get("org.springframework.test.context", "TestPropertySource");
    private static final ClassName ASSERTIONS = ClassName.get("org.assertj.core.api", "Assertions");
    private static final ClassName JUNIT_TEST = ClassName.get("org.junit.jupiter.api", "Test");
    private static final ClassName MOCK_MVC = ClassName.get("org.springframework.test.web.servlet", "MockMvc");
    private static final ClassName MOCK_MVC_REQUEST_BUILDERS =
            ClassName.get("org.springframework.test.web.servlet.request", "MockMvcRequestBuilders");
    private static final ClassName SECURITY_REQUEST_POST_PROCESSORS =
            ClassName.get("org.springframework.security.test.web.servlet.request", "SecurityMockMvcRequestPostProcessors");
    private static final ClassName SIMPLE_GRANTED_AUTHORITY =
            ClassName.get("org.springframework.security.core.authority", "SimpleGrantedAuthority");

    private final TestJavaFileWriter writer;
    private final Set<String> writtenTests;

    RestSecurityConformanceWriter(PrefabContext context, Set<String> writtenTests) {
        this.writer = new TestJavaFileWriter(context, null);
        this.writtenTests = writtenTests;
    }

    void write(List<ExposedOperations> aggregates) {
        aggregates.forEach(this::writeSecurityTest);
    }

    private void writeSecurityTest(ExposedOperations exposed) {
        var aggregate = exposed.aggregate();
        if (aggregate.isPolymorphic()
                || !ControllerUtil.SECURITY_INCLUDED
                || !writtenTests.add(aggregate.aggregate().canonicalName() + ":security")) {
            return;
        }
        var typeElement = (TypeElement) aggregate.source();
        var endpoints = RestEndpoints.of(exposed);
        if (endpoints.isEmpty()) {
            return;
        }
        var testName = aggregate.simpleName() + "SecurityConformanceTest";
        var type = TypeSpec.classBuilder(testName)
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(INTEGRATION_TEST)
                .addAnnotation(inMemoryTestProperty())
                .addField(FieldSpec.builder(MOCK_MVC, "mockMvc", Modifier.PRIVATE)
                        .addAnnotation(Autowired.class)
                        .build());
        for (var index = 0; index < endpoints.size(); index++) {
            type.addMethod(securityTest(endpoints.get(index), index));
        }
        type.addMethod(securityAssertionHelper());
        writer.setPreferredElement(typeElement);
        writer.writeFile(aggregate.packageName(), testName, type.build());
    }

    private MethodSpec securityTest(RestEndpoints.Endpoint endpoint, int index) {
        var testName = "checks" + capitalize(endpoint.name()) + "EndpointSecurity" + index;
        var access = endpoint.operation().access();
        return MethodSpec.methodBuilder(testName)
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(JUNIT_TEST)
                .addException(Exception.class)
                .addStatement("assertEndpointSecurity($S, $S, $L, $S, $S)",
                        endpoint.method(), endpoint.path().replaceAll("\\{[^}]+}", "conformance-test-id"),
                        !access.secured(), access.role(), access.authority())
                .build();
    }

    private MethodSpec securityAssertionHelper() {
        var method = MethodSpec.methodBuilder("assertEndpointSecurity")
                .addModifiers(Modifier.PRIVATE)
                .addParameter(String.class, "httpMethod")
                .addParameter(String.class, "path")
                .addParameter(boolean.class, "anonymousAllowed")
                .addParameter(String.class, "role")
                .addParameter(String.class, "authority")
                .addException(Exception.class)
                .addStatement("var request = $T.request($T.valueOf(httpMethod), path)",
                        MOCK_MVC_REQUEST_BUILDERS, HttpMethod.class)
                .addStatement("var anonymousStatus = mockMvc.perform(request).andReturn().getResponse().getStatus()")
                .beginControlFlow("if (anonymousAllowed)")
                .addStatement("$T.assertThat(anonymousStatus).as($S, httpMethod, path).isNotIn(401, 403)",
                        ASSERTIONS,
                        "Anonymous request to %s %s was declared public; a competing SecurityFilterChain may be blocking it")
                .nextControlFlow("else")
                .addStatement("$T.assertThat(anonymousStatus).as($S, httpMethod, path).isIn(401, 403)",
                        ASSERTIONS,
                        "Anonymous request to secured endpoint %s %s should be rejected")
                .endControlFlow()
                .addStatement("var user = $T.user($S)", SECURITY_REQUEST_POST_PROCESSORS, "prefab-conformance");
        method.beginControlFlow("if (!authority.isBlank())")
                .addStatement("user.authorities(new $T(authority))", SIMPLE_GRANTED_AUTHORITY)
                .nextControlFlow("else if (!role.isBlank())")
                .addStatement("user.roles(role)")
                .endControlFlow()
                .addStatement("var authenticatedRequest = $T.request($T.valueOf(httpMethod), path).with(user)",
                        MOCK_MVC_REQUEST_BUILDERS, HttpMethod.class)
                .addStatement("var authenticatedStatus = mockMvc.perform(authenticatedRequest).andReturn().getResponse().getStatus()")
                .addStatement("$T.assertThat(authenticatedStatus).as($S, httpMethod, path).isNotIn(401, 403)",
                        ASSERTIONS,
                        "Authenticated request to %s %s should reach the generated endpoint; Prefab's SecurityFilterChain may have been replaced");
        return method.build();
    }

    private static AnnotationSpec inMemoryTestProperty() {
        return AnnotationSpec.builder(TEST_PROPERTY_SOURCE)
                .addMember("properties", "$S", "prefab.test.containers=false")
                .build();
    }

    private static String capitalize(String value) {
        if (value.isEmpty()) {
            return value;
        }
        return value.substring(0, 1).toUpperCase(Locale.ROOT) + value.substring(1);
    }
}
