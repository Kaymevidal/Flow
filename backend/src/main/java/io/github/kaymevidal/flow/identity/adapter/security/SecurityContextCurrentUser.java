package io.github.kaymevidal.flow.identity.adapter.security;

import java.util.UUID;

import io.github.kaymevidal.flow.identity.CurrentUser;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
class SecurityContextCurrentUser implements CurrentUser {

    @Override
    public UUID id() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof SessionPrincipal principal) {
            return principal.userId();
        }
        throw new IllegalStateException("The request is not authenticated");
    }
}
