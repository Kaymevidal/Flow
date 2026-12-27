package io.github.kaymevidal.flow;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * Real HTTP with the cookie handling of a browser. Cookies are kept by hand because a cookie store would refuse to
 * send {@code Secure} cookies over the plain HTTP used in tests.
 */
final class Browser {

    static final String SESSION = "SESSION";
    static final String CSRF = "XSRF-TOKEN";
    static final String CSRF_HEADER = "X-XSRF-TOKEN";

    final Map<String, String> cookies = new HashMap<>();
    final String baseUrl;
    private final RestTestClient client;

    Browser(int port) {
        baseUrl = "http://127.0.0.1:" + port;
        client = RestTestClient.bindToServer().baseUrl(baseUrl).build();
    }

    EntityExchangeResult<String> get(String path) {
        return send(HttpMethod.GET, path, null, null);
    }

    /** Fetches the token first when there is none, as the interface does. */
    EntityExchangeResult<String> logIn(String email, String password) {
        if (!cookies.containsKey(CSRF)) {
            get("/session");
        }
        String body = "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password);
        return send(HttpMethod.POST, "/session", body, cookies.get(CSRF));
    }

    EntityExchangeResult<String> logOut() {
        return send(HttpMethod.DELETE, "/session", null, cookies.get(CSRF));
    }

    EntityExchangeResult<String> send(HttpMethod method, String path, String json, String csrfToken) {
        RestTestClient.RequestBodySpec request = client.method(method).uri(path);
        if (!cookies.isEmpty()) {
            request.header(HttpHeaders.COOKIE, cookieHeader());
        }
        if (csrfToken != null) {
            request.header(CSRF_HEADER, csrfToken);
        }
        RestTestClient.RequestHeadersSpec<?> ready = json == null ? request
                : request.contentType(MediaType.APPLICATION_JSON).body(json);
        EntityExchangeResult<String> result = ready.exchange().expectBody(String.class).returnResult();
        remember(result.getResponseHeaders().getOrEmpty(HttpHeaders.SET_COOKIE));
        return result;
    }

    String cookieHeader() {
        return cookies.entrySet().stream().map(cookie -> cookie.getKey() + "=" + cookie.getValue())
                .collect(Collectors.joining("; "));
    }

    private void remember(List<String> setCookies) {
        for (String setCookie : setCookies) {
            String pair = setCookie.split(";", 2)[0];
            String name = pair.substring(0, pair.indexOf('='));
            String value = pair.substring(pair.indexOf('=') + 1);
            if (value.isEmpty() || setCookie.contains("Max-Age=0")) {
                cookies.remove(name);
            } else {
                cookies.put(name, value);
            }
        }
    }
}
