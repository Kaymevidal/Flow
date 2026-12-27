package io.github.kaymevidal.flow;

import java.util.UUID;

import io.github.kaymevidal.flow.identity.application.CreateAccount;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * A person with a new account, logged in through real HTTP. Each call to {@link #logInNewUser} gives an independent
 * user, so a test of isolation calls it twice.
 */
public final class AuthenticatedClient {

    public static final String PASSWORD = "correct horse battery staple";

    private final UUID userId;
    private final String email;
    private final RestTestClient http;

    private AuthenticatedClient(UUID userId, String email, RestTestClient http) {
        this.userId = userId;
        this.email = email;
        this.http = http;
    }

    /** @param port the port of the running application, from {@code @LocalServerPort} */
    public static AuthenticatedClient logInNewUser(CreateAccount accounts, int port) {
        String email = UUID.randomUUID() + "@example.test";
        UUID userId = accounts.create(email, "Test Person", PASSWORD);
        Browser browser = new Browser(port);
        var login = browser.logIn(email, PASSWORD);
        if (login.getStatus().value() != HttpStatus.NO_CONTENT.value()) {
            throw new AssertionError("Login failed with " + login.getStatus());
        }
        RestTestClient http = RestTestClient.bindToServer()
                .baseUrl(browser.baseUrl)
                .defaultHeader(HttpHeaders.COOKIE, browser.cookieHeader())
                .defaultHeader(Browser.CSRF_HEADER, browser.cookies.get(Browser.CSRF))
                .build();
        return new AuthenticatedClient(userId, email, http);
    }

    public UUID userId() {
        return userId;
    }

    public String email() {
        return email;
    }

    /** Sends the session cookie and the CSRF token on every request. */
    public RestTestClient http() {
        return http;
    }
}
