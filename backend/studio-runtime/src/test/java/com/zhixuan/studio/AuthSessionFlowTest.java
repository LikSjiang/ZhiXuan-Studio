package com.zhixuan.studio;

import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class AuthSessionFlowTest {

    @LocalServerPort
    int port;

    @org.junit.jupiter.api.BeforeEach
    void setUpClient() {
        client = RestTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
    }

    RestTestClient client;

    private record LoginResult(String session, String csrf, HttpHeaders headers) {
    }

    private LoginResult login(String deviceName) {
        var result = client.post().uri("/api/v2/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"username\":\"author\",\"password\":\"e2e-passphrase\",\"deviceName\":\"" + deviceName + "\"}")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.CACHE_CONTROL, "no-store")
                .expectBody(String.class)
                .returnResult();

        HttpHeaders headers = result.getResponseHeaders();
        String session = cookieFrom(headers, "zx_session");
        String csrf = cookieFrom(headers, "csrf_token");
        assertThat(session).isNotBlank();
        assertThat(csrf).isNotBlank();
        assertThat(headers.getOrEmpty(HttpHeaders.SET_COOKIE).getFirst())
                .contains("HttpOnly").contains("SameSite=Strict");
        return new LoginResult(session, csrf, headers);
    }

    @Test
    void v1ApiIsRetired() {
        client.post().uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"username\":\"author\",\"password\":\"e2e-passphrase\",\"deviceName\":\"x\"}")
                .exchange()
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.error.code").isEqualTo("NOT_FOUND");
    }

    @Test
    void rejectsRequestsWithoutSession() {
        client.get().uri("/api/v2/projects")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.error.code").isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void loginIssuesCookiesAndSessionEndpointReturnsUser() {
        LoginResult login = login("Chrome on Windows");
        client.get().uri("/api/v2/auth/session")
                .header(HttpHeaders.COOKIE, "zx_session=" + login.session() + "; csrf_token=" + login.csrf())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.csrfTokenHint").isEqualTo(login.csrf().substring(0, 8))
                .jsonPath("$.userId").isNotEmpty()
                .jsonPath("$.expiresAt").isNotEmpty()
                .jsonPath("$.displayName").isNotEmpty();
    }

    @Test
    void rejectsBadCredentialsWithoutRevealingCause() {
        client.post().uri("/api/v2/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"username\":\"nobody\",\"password\":\"wrong-passphrase\",\"deviceName\":\"x\"}")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.error.code").isEqualTo("UNAUTHENTICATED")
                .jsonPath("$.error.message").isEqualTo("Invalid username or password");
    }

    @Test
    void rejectsWritesWithoutCsrfToken() {
        LoginResult login = login("Chrome on Windows");
        client.post().uri("/api/v2/projects")
                .header(HttpHeaders.COOKIE, "zx_session=" + login.session())
                .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"title\":\"新书\"}")
                .exchange()
                .expectStatus().isForbidden()
                .expectBody().jsonPath("$.error.code").isEqualTo("CSRF_TOKEN_MISMATCH");
    }

    @Test
    void writesWorkWithDoubleSubmitCsrf() {
        LoginResult login = login("Chrome on Windows");
        client.post().uri("/api/v2/projects")
                .header(HttpHeaders.COOKIE, "zx_session=" + login.session() + "; csrf_token=" + login.csrf())
                .header("X-CSRF-Token", login.csrf())
                .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"title\":\"新书\"}")
                .exchange()
                .expectStatus().isCreated()
                .expectBody().jsonPath("$.title").isEqualTo("新书");
    }

    @Test
    void crossProjectAccessReturnsNotFound() {
        LoginResult login = login("Chrome on Windows");
        client.get().uri("/api/v2/projects/{bookId}", "99999999-9999-9999-9999-999999999999")
                .header(HttpHeaders.COOKIE, "zx_session=" + login.session())
                .exchange()
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.error.code").isEqualTo("NOT_FOUND");
    }

    @Test
    void rejectedProjectOfAnotherWorkspaceIsIndistinguishableFromMissing() {
        LoginResult login = login("Chrome on Windows");
        client.get().uri("/api/v2/projects/{bookId}", "22222222-2222-2222-2222-222222222222")
                .header(HttpHeaders.COOKIE, "zx_session=" + login.session())
                .exchange()
                .expectStatus().isNotFound();
    }

    @Test
    void revokedDeviceInvalidatesSession() {
        LoginResult login = login("Chrome on Windows");
        String devices = client.get().uri("/api/v2/auth/devices")
                .header(HttpHeaders.COOKIE, "zx_session=" + login.session())
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody();
        assertThat(devices).contains("\"current\":true");
        String deviceId = devices.split("\"deviceId\":\"")[1].split("\"")[0];

        client.delete().uri("/api/v2/auth/devices/{id}", deviceId)
                .header(HttpHeaders.COOKIE, "zx_session=" + login.session() + "; csrf_token=" + login.csrf())
                .header("X-CSRF-Token", login.csrf())
                .exchange()
                .expectStatus().isNoContent();

        client.get().uri("/api/v2/auth/session")
                .header(HttpHeaders.COOKIE, "zx_session=" + login.session() + "; csrf_token=" + login.csrf())
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void logoutClearsSession() {
        LoginResult login = login("Chrome on Windows");
        var result = client.post().uri("/api/v2/auth/logout")
                .header(HttpHeaders.COOKIE, "zx_session=" + login.session())
                .exchange()
                .expectStatus().isNoContent()
                .expectHeader().valueMatches(HttpHeaders.SET_COOKIE, ".*zx_session=;.*Max-Age=0.*")
                .returnResult();

        assertThat(result.getStatus()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(login.headers().getOrEmpty(HttpHeaders.SET_COOKIE)).isNotEmpty();

        client.get().uri("/api/v2/auth/session")
                .header(HttpHeaders.COOKIE, "zx_session=" + login.session() + "; csrf_token=" + login.csrf())
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void loginRateLimitAppliesAfterRepeatedFailures() {
        for (int i = 0; i < 5; i++) {
            client.post().uri("/api/v2/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"username\":\"author\",\"password\":\"bad-passphrase\",\"deviceName\":\"x\"}")
                    .exchange()
                    .expectStatus().isUnauthorized();
        }
        client.post().uri("/api/v2/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"username\":\"author\",\"password\":\"bad-passphrase\",\"deviceName\":\"x\"}")
                .exchange()
                .expectStatus().isEqualTo(429)
                .expectBody().jsonPath("$.error.code").isEqualTo("RATE_LIMITED")
                .jsonPath("$.error.retryable").isEqualTo(true);
    }

    @Test
    void loginRequiresValidBody() {
        client.post().uri("/api/v2/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"username\":\"author\",\"password\":\"short\",\"deviceName\":\"x\"}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.error.code").isEqualTo("VALIDATION_ERROR");
    }

    private static String cookieFrom(HttpHeaders headers, String name) {
        List<String> cookies = headers.getOrEmpty(HttpHeaders.SET_COOKIE);
        return cookies.stream()
                .filter(header -> header.startsWith(name + "="))
                .map(header -> header.substring(name.length() + 1).split(";")[0])
                .findFirst()
                .orElse("");
    }
}
