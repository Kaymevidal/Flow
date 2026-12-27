package io.github.kaymevidal.flow.identity.adapter.security;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;

import io.github.kaymevidal.flow.identity.application.EndSession;
import io.github.kaymevidal.flow.identity.domain.SessionLifetime;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

/** Ends a session that reached its absolute limit, before anything reads who it belongs to. */
class AbsoluteSessionLimitFilter extends OncePerRequestFilter {

    private final EndSession endSession;
    private final Clock clock;

    AbsoluteSessionLimitFilter(EndSession endSession, Clock clock) {
        this.endSession = endSession;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        if (session != null
                && SessionLifetime.isOver(Instant.ofEpochMilli(session.getCreationTime()), clock.instant())) {
            Object context = session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
            session.invalidate();
            if (context instanceof SecurityContext security && security.getAuthentication() != null
                    && security.getAuthentication().getPrincipal() instanceof SessionPrincipal principal) {
                endSession.expired(principal.userId());
            }
        }
        chain.doFilter(request, response);
    }
}
