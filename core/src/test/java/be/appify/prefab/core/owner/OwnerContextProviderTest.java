package be.appify.prefab.core.owner;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OwnerContextProviderTest {

    private static OwnerContextProvider provider(String owner, Set<String> authorities, Set<String> bypass) {
        return new OwnerContextProvider() {
            @Override
            public Optional<String> currentOwnerId() {
                return Optional.ofNullable(owner);
            }

            @Override
            public Set<String> currentAuthorities() {
                return authorities;
            }

            @Override
            public Set<String> bypassAuthorities() {
                return bypass;
            }
        };
    }

    @Test
    void scope_ofAnAuthenticatedPrincipal_isItsOwnRecords() {
        var scope = provider("alice", Set.of("ROLE_USER"), Set.of()).scope(List.of("ROLE_ADMIN"));

        assertThat(scope).isEqualTo(OwnerScope.only("alice"));
        assertThat(scope.permits("alice")).isTrue();
        assertThat(scope.permits("bob")).isFalse();
        assertThat(scope.permits(null)).isFalse();
        assertThat(scope.restrictedTo()).contains("alice");
        assertThat(scope.isDenied()).isFalse();
    }

    @Test
    void scope_withoutAnOwner_failsClosed() {
        var scope = provider(null, Set.of(), Set.of()).scope(List.of("ROLE_ADMIN"));

        assertThat(scope).isEqualTo(OwnerScope.none());
        assertThat(scope.permits("alice")).isFalse();
        assertThat(scope.isDenied()).isTrue();
    }

    @Test
    void scope_withABlankOwner_failsClosed() {
        assertThat(provider("  ", Set.of(), Set.of()).scope(List.of())).isEqualTo(OwnerScope.none());
    }

    @Test
    void scope_ofAPrincipalWithTheAggregateBypassAuthority_isEveryRecord() {
        var scope = provider("admin", Set.of("ROLE_ADMIN"), Set.of()).scope(List.of("ROLE_ADMIN"));

        assertThat(scope).isEqualTo(OwnerScope.all());
        assertThat(scope.permits("anyone")).isTrue();
        assertThat(scope.restrictedTo()).isEmpty();
    }

    @Test
    void scope_ofAPrincipalWithTheApplicationBypassAuthority_isEveryRecord() {
        var scope = provider("auditor", Set.of("ROLE_AUDITOR"), Set.of("ROLE_AUDITOR")).scope(List.of());

        assertThat(scope).isEqualTo(OwnerScope.all());
    }

    @Test
    void scope_ofAPrincipalWithAnotherAuthority_isNotBypassed() {
        var scope = provider("alice", Set.of("ROLE_ADMIN"), Set.of("ROLE_AUDITOR")).scope(List.of("ROLE_SUPPORT"));

        assertThat(scope).isEqualTo(OwnerScope.only("alice"));
    }

    @Test
    void scope_ofAnAnonymousBypassCandidate_doesNotBypass() {
        assertThat(provider(null, Set.of(), Set.of("ROLE_ADMIN")).scope(List.of("ROLE_ADMIN")))
                .isEqualTo(OwnerScope.none());
    }

    @Test
    void requireOwnerId_returnsTheOwner() {
        assertThat(provider("alice", Set.of(), Set.of()).requireOwnerId()).isEqualTo("alice");
    }

    @Test
    void requireOwnerId_withoutAnOwner_isRejected() {
        assertThatThrownBy(() -> provider(null, Set.of(), Set.of()).requireOwnerId())
                .isInstanceOf(OwnerRequiredException.class);
    }

    @Test
    void only_withABlankOwner_isRejected() {
        assertThatThrownBy(() -> OwnerScope.only(" ")).isInstanceOf(IllegalArgumentException.class);
    }
}
