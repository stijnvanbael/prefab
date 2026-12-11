package com.example.blog;

import be.appify.prefab.security.HttpSecurityCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;

/**
 * Permits anonymous reads of a single article. Listing and writing keep Prefab's authenticated fallback.
 */
@Configuration
class PublicArticleSecurity {

    @Bean
    HttpSecurityCustomizer publicArticleRead() {
        return http -> http.authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/articles/*").permitAll());
    }
}
