package io.github.kaymevidal.flow.identity.adapter.rest;

import java.util.UUID;

import io.github.kaymevidal.flow.identity.CurrentUser;
import io.github.kaymevidal.flow.identity.adapter.security.WebSessions;
import io.github.kaymevidal.flow.identity.application.Authenticate;
import io.github.kaymevidal.flow.identity.application.EndSession;
import io.github.kaymevidal.flow.identity.application.GetAccount;
import io.github.kaymevidal.flow.identity.application.InvalidCredentialsException;
import io.github.kaymevidal.flow.identity.application.TooManyAttemptsException;
import io.github.kaymevidal.flow.identity.domain.Account;
import io.github.kaymevidal.flow.identity.domain.InvalidEmailAddressException;
import io.github.kaymevidal.flow.identity.domain.PasswordPolicy;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@ConditionalOnWebApplication(type = Type.SERVLET)
@RestController
@RequestMapping("/session")
class SessionController {

    private final Authenticate authenticate;
    private final GetAccount getAccount;
    private final EndSession endSession;
    private final CurrentUser currentUser;
    private final WebSessions sessions;

    SessionController(Authenticate authenticate, GetAccount getAccount, EndSession endSession,
            CurrentUser currentUser, WebSessions sessions) {
        this.authenticate = authenticate;
        this.getAccount = getAccount;
        this.endSession = endSession;
        this.currentUser = currentUser;
        this.sessions = sessions;
    }

    /** The success is recorded before the session exists, so no session is left if recording fails. */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logIn(@RequestBody LoginRequest login, HttpServletRequest request, HttpServletResponse response) {
        if (login.email() == null || login.password() == null || login.password().isEmpty()
                || PasswordPolicy.isTooLong(login.password())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        UUID userId = authenticate.authenticate(login.email(), login.password());
        sessions.start(userId, request, response);
    }

    @GetMapping
    SessionResponse current() {
        Account account = getAccount.byId(currentUser.id());
        return new SessionResponse(account.id(), account.displayName().value(), account.email().value());
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logOut(HttpServletRequest request, HttpServletResponse response) {
        UUID userId = currentUser.id();
        sessions.end(request, response);
        endSession.loggedOut(userId);
    }

    @ExceptionHandler
    ProblemDetail invalidEmail(InvalidEmailAddressException exception) {
        return ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler
    ProblemDetail invalidCredentials(InvalidCredentialsException exception) {
        return ProblemDetail.forStatus(HttpStatus.UNAUTHORIZED);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> tooManyAttempts(TooManyAttemptsException exception) {
        // Rounded up: retrying earlier than announced would be refused again.
        long seconds = Math.max(1, exception.retryAfter().plusNanos(999_999_999).toSeconds());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(seconds))
                .body(ProblemDetail.forStatus(HttpStatus.TOO_MANY_REQUESTS));
    }

    record LoginRequest(String email, String password) {

        @Override
        public String toString() {
            return "LoginRequest[hidden]";
        }
    }

    record SessionResponse(UUID id, String name, String email) {
    }
}
