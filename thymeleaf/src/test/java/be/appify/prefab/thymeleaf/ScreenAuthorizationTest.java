package be.appify.prefab.thymeleaf;

import be.appify.prefab.thymeleaf.fixture.application.ProductQuery;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.expression.method.DefaultMethodSecurityExpressionHandler;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class ScreenAuthorizationTest {
    private final ScreenAuthorization authorization =
            new SpringMethodSecurityScreenAuthorization(new DefaultMethodSecurityExpressionHandler());

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void evaluatesOperationAccessWithTheCurrentUserAuthorities() {
        authenticateWith("ROLE_CATALOG_READER");

        assertThat(authorization.allows("hasRole(\"CATALOG_READER\")")).isTrue();
        assertThat(authorization.allows("hasRole(\"PRICE_EDITOR\")")).isFalse();
    }

    @Test
    void deniesRestrictedOperationsWithoutAnAuthenticatedUser() {
        assertThat(authorization.allows("permitAll()")).isTrue();
        assertThat(authorization.allows("hasRole(\"CATALOG_READER\")")).isFalse();
    }

    @Test
    void doesNotRenderCreateLinksForUsersWithoutTheCreateRole() throws Exception {
        authenticateWith("ROLE_CATALOG_READER");
        var fixture = new ScreenFixture(authorization);
        when(fixture.products.getList(any(ProductQuery.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        var result = fixture.mvc.perform(MockMvcRequestBuilders.get("/ui/products")).andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain("/ui/products/new");
    }

    @Test
    void omitsNavigationEntriesWhenTheUserCannotReadTheirScreens() throws Exception {
        authenticateWith();
        var fixture = new ScreenFixture(authorization);

        var result = fixture.mvc.perform(MockMvcRequestBuilders.get("/ui")).andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain("/ui/products");
    }

    private static void authenticateWith(String... authorities) {
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                "user", "credentials",
                List.of(authorities).stream().map(SimpleGrantedAuthority::new).toList());
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }
}
