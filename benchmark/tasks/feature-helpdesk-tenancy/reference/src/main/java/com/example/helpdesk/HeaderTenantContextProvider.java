package com.example.helpdesk;

import be.appify.prefab.core.tenant.TenantContextProvider;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Takes the tenant from the {@code X-Tenant-Id} header that the API gateway sets. */
@Component
class HeaderTenantContextProvider implements TenantContextProvider {
    @Override
    public Optional<String> currentTenantId() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return Optional.ofNullable(attributes.getRequest().getHeader("X-Tenant-Id"));
        }
        return Optional.empty();
    }
}
