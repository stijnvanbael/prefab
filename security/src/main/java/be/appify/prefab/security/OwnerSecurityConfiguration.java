package be.appify.prefab.security;

import be.appify.prefab.core.owner.OwnerContextProvider;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Registers an {@link OwnerContextProvider} that takes the owner from the Spring Security authentication.
 *
 * <p>The owner is {@link Authentication#getName()} of an authenticated, non-anonymous principal. Authorities listed
 * in the property {@code prefab.security.owner.bypass-authorities} (comma separated, for example
 * {@code ROLE_ADMIN}) see the records of every owner. Provide your own {@link OwnerContextProvider} bean to
 * replace it, for instance to use a claim other than the subject.</p>
 */
@AutoConfiguration
@ConditionalOnClass(SecurityContextHolder.class)
public class OwnerSecurityConfiguration {

    static final String BYPASS_AUTHORITIES_PROPERTY = "prefab.security.owner.bypass-authorities";

    OwnerSecurityConfiguration() {
    }

    /**
     * Registers the Spring Security based provider.
     *
     * @param environment source of the {@value #BYPASS_AUTHORITIES_PROPERTY} property
     * @return the provider
     */
    @Bean
    @ConditionalOnMissingBean
    OwnerContextProvider securityOwnerContextProvider(Environment environment) {
        var bypass = Arrays.stream(environment.getProperty(BYPASS_AUTHORITIES_PROPERTY, "").split(","))
                .map(String::strip)
                .filter(authority -> !authority.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
        return new SecurityOwnerContextProvider(bypass);
    }

    /** Resolves the owner and the authorities from the current {@link Authentication}. */
    record SecurityOwnerContextProvider(Set<String> bypassAuthorities) implements OwnerContextProvider {

        @Override
        public Optional<String> currentOwnerId() {
            return authentication().map(Authentication::getName);
        }

        @Override
        public Set<String> currentAuthorities() {
            return authentication()
                    .map(authentication -> authentication.getAuthorities().stream()
                            .map(GrantedAuthority::getAuthority)
                            .collect(Collectors.toUnmodifiableSet()))
                    .orElseGet(Set::of);
        }

        private static Optional<Authentication> authentication() {
            return Optional.ofNullable(SecurityContextHolder.getContext().getAuthentication())
                    .filter(Authentication::isAuthenticated)
                    .filter(authentication -> !(authentication instanceof AnonymousAuthenticationToken));
        }
    }
}
