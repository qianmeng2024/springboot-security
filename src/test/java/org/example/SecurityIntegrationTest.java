package org.example;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SecurityIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void rejectsHelloWithoutAuthentication() throws Exception {
        assertEquals(401, send(newClient(), request("/api/hello").GET()).statusCode());
    }

    @Test
    void rejectsLoginWithoutCsrfToken() throws Exception {
        HttpClient client = newClient();
        csrfToken(client);

        assertEquals(403, send(client, loginRequest("123456")).statusCode());
    }

    @Test
    void rejectsIncorrectPassword() throws Exception {
        HttpClient client = newClient();
        CsrfToken csrf = csrfToken(client);

        HttpResponse<String> response =
                send(client, loginRequest("incorrect").header(csrf.headerName(), csrf.token()));

        assertEquals(401, response.statusCode());
        assertEquals(401, send(client, request("/api/hello").GET()).statusCode());
    }

    @Test
    void authenticatedSessionReceivesPlainTextHelloWorld() throws Exception {
        HttpClient client = loggedInClient();

        HttpResponse<String> response = send(client, request("/api/hello").GET());

        assertEquals(200, response.statusCode());
        assertEquals("Hello World", response.body());
        assertEquals("text/plain", response.headers().firstValue("Content-Type")
                .orElseThrow().split(";", 2)[0]);
        assertEquals(401, send(newClient(), request("/api/hello").GET()).statusCode());
    }

    @Test
    void getDoesNotLogOut() throws Exception {
        HttpClient client = loggedInClient();

        send(client, request("/api/logout").GET());

        assertEquals(200, send(client, request("/api/hello").GET()).statusCode());
    }

    @Test
    void rejectsLogoutWithoutCsrfToken() throws Exception {
        HttpClient client = loggedInClient();
        csrfToken(client);

        assertEquals(403, send(client, request("/api/logout")
                .POST(HttpRequest.BodyPublishers.noBody())).statusCode());
        assertEquals(200, send(client, request("/api/hello").GET()).statusCode());
    }

    @Test
    void logoutInvalidatesAuthenticatedSession() throws Exception {
        HttpClient client = loggedInClient();
        CsrfToken csrf = csrfToken(client);

        HttpResponse<String> response = send(client, request("/api/logout")
                .header(csrf.headerName(), csrf.token())
                .POST(HttpRequest.BodyPublishers.noBody()));

        assertEquals(200, response.statusCode());
        assertEquals(401, send(client, request("/api/hello").GET()).statusCode());
    }

    private HttpClient loggedInClient() throws IOException, InterruptedException {
        HttpClient client = newClient();
        CsrfToken csrf = csrfToken(client);
        HttpResponse<String> response =
                send(client, loginRequest("123456").header(csrf.headerName(), csrf.token()));
        assertEquals(200, response.statusCode());
        return client;
    }

    private HttpClient newClient() {
        return HttpClient.newBuilder()
                .cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    private CsrfToken csrfToken(HttpClient client) throws IOException, InterruptedException {
        HttpResponse<String> response = send(client, request("/api/csrf").GET());
        assertEquals(200, response.statusCode());
        JsonNode json = objectMapper.readTree(response.body());
        String headerName = json.path("headerName").asText();
        String token = json.path("token").asText();
        assertFalse(headerName.isBlank(), "CSRF header name must be present");
        assertFalse(token.isBlank(), "CSRF token must be present");
        return new CsrfToken(headerName, token);
    }

    private HttpRequest.Builder loginRequest(String password) {
        String body = "username=test&password=" + URLEncoder.encode(password, StandardCharsets.UTF_8);
        return request("/api/login")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body));
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(10));
    }

    private HttpResponse<String> send(HttpClient client, HttpRequest.Builder request)
            throws IOException, InterruptedException {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private record CsrfToken(String headerName, String token) {}
}
