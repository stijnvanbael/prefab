package be.appify.prefab.security;

import be.appify.prefab.core.owner.OwnerContextProvider;
import be.appify.prefab.core.owner.OwnerScope;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;

class OwnerSecurityConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OwnerSecurityConfiguration.class));

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void owner_isTheNameOfTheAuthenticatedPrincipal() {
        authenticate("alice");

        runner.run(context -> assertThat(context.getBean(OwnerContextProvider.class).scope(List.of()))
                .isEqualTo(OwnerScope.only("alice")));
    }

    @Test
    void anonymousPrincipal_hasNoOwner() {
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                "key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));

        runner.run(context -> {
            var provider = context.getBean(OwnerContextProvider.class);

            assertThat(provider.currentOwnerId()).isEmpty();
            assertThat(provider.scope(List.of("ROLE_ANONYMOUS"))).isEqualTo(OwnerScope.none());
        });
    }

    @Test
    void withoutAuthentication_hasNoOwner() {
        runner.run(context -> assertThat(context.getBean(OwnerContextProvider.class).scope(List.of()))
                .isEqualTo(OwnerScope.none()));
    }

    @Test
    void unauthenticatedToken_hasNoOwner() {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.unauthenticated("mallory", "secret"));

        runner.run(context -> assertThat(context.getBean(OwnerContextProvider.class).currentOwnerId()).isEmpty());
    }

    @Test
    void aggregateBypassAuthority_reachesEveryRecord() {
        authenticate("admin", "ROLE_ADMIN");

        runner.run(context -> assertThat(context.getBean(OwnerContextProvider.class).scope(List.of("ROLE_ADMIN")))
                .isEqualTo(OwnerScope.all()));
    }

    @Test
    void applicationBypassProperty_reachesEveryRecord() {
        authenticate("auditor", "ROLE_AUDITOR");

        runner.withPropertyValues("prefab.security.owner.bypass-authorities=ROLE_SUPPORT, ROLE_AUDITOR")
                .run(context -> assertThat(context.getBean(OwnerContextProvider.class).scope(List.of()))
                        .isEqualTo(OwnerScope.all()));
    }

    @Test
    void otherAuthority_isNotBypassed() {
        authenticate("alice", "ROLE_USER");

        runner.withPropertyValues("prefab.security.owner.bypass-authorities=ROLE_AUDITOR")
                .run(context -> assertThat(context.getBean(OwnerContextProvider.class).scope(List.of()))
                        .isEqualTo(OwnerScope.only("alice")));
    }

    @Test
    void ownProvider_replacesTheDefault() {
        runner.withBean(OwnerContextProvider.class, () -> () -> java.util.Optional.of("custom"))
                .run(context -> assertThat(context).hasSingleBean(OwnerContextProvider.class)
                        .getBean(OwnerContextProvider.class).extracting(OwnerContextProvider::currentOwnerId)
                        .isEqualTo(java.util.Optional.of("custom")));
    }

    private static void authenticate(String name, String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                name, "credentials", List.of(authorities).stream().map(SimpleGrantedAuthority::new).toList()));
    }
}
