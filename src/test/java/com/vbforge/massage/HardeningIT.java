package com.vbforge.massage;

import com.vbforge.massage.auth.RefreshTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfig.class)
class HardeningIT {

    @Value("${local.server.port}")
    int port;

    @Autowired RefreshTokenService refreshTokens;
    @Autowired JdbcTemplate jdbc;

    RestClient http;
    HttpClient raw;   // never follows redirects, so we can inspect them

    @BeforeEach
    void setUp() {
        http = RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultStatusHandler(status -> true, (req, res) -> { })
                .build();
        raw = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    }

    @Test
    void securityHeadersArePresent() {
        HttpHeaders h = http.get().uri("/").retrieve().toEntity(String.class).getHeaders();

        assertThat(h.getFirst("Content-Security-Policy"))
                .contains("script-src 'self'").contains("frame-ancestors 'none'");
        assertThat(h.getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(h.getFirst("X-Frame-Options")).isEqualTo("DENY");
        assertThat(h.getFirst("Referrer-Policy")).isEqualTo("same-origin");
    }

    @Test
    void formPostsWithoutCsrfTokenAreRejected() {
        assertThat(postForm("/login", "email=a@b.c&password=x")).isEqualTo(403);
        assertThat(postForm("/logout", "")).isEqualTo(403);
    }

    @Test
    void anonymousUserIsRedirectedToLoginFromProtectedPages() throws Exception {
        HttpResponse<String> res = rawGet("/owner/services", null);

        assertThat(res.statusCode()).isIn(302, 303);
        assertThat(res.headers().firstValue("Location").orElse("")).contains("/login");
    }

    @Test
    void refreshRedirectIgnoresExternalTargetsAndCookiesAreHardened() throws Exception {
        String email = newEmail();
        register(email, "CLIENT");
        String refresh = (String) login(email, "password123").getBody().get("refreshToken");

        HttpResponse<String> res = rawGet("/session/refresh?next=//evil.example.com", "refresh_token=" + refresh);

        assertThat(res.statusCode()).isIn(302, 303);
        assertThat(res.headers().firstValue("Location").orElse("")).doesNotContain("evil");
        List<String> authCookies = res.headers().allValues("Set-Cookie").stream()
                .filter(c -> c.startsWith("access_token=") || c.startsWith("refresh_token=")).toList();
        assertThat(authCookies).hasSize(2)
                .allSatisfy(c -> assertThat(c).contains("HttpOnly").contains("SameSite=Lax"));
    }

    @Test
    void errorPagesAreFriendly() {
        ResponseEntity<String> notFound = http.get().uri("/salons/999999999")
                .accept(MediaType.TEXT_HTML).retrieve().toEntity(String.class);
        assertThat(notFound.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(notFound.getBody()).contains("Page not found");

        ResponseEntity<String> badRequest = http.get().uri("/salons/abc")
                .accept(MediaType.TEXT_HTML).retrieve().toEntity(String.class);
        assertThat(badRequest.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(badRequest.getBody()).contains("Something is wrong with this request");
    }

    @Test
    void registrationValidationRejectsBadInput() {
        assertThat(registerRaw(Map.of("fullName", "T", "email", "not-an-email",
                "password", "password123", "role", "CLIENT")).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(registerRaw(Map.of("fullName", "T", "email", newEmail(),
                "password", "short", "role", "CLIENT")).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(registerRaw(Map.of("fullName", "T", "email", newEmail(), "phone", "abc",
                "password", "password123", "role", "CLIENT")).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void loginIsThrottledAfterRepeatedFailures() {
        String email = newEmail();
        register(email, "CLIENT");

        for (int i = 0; i < 5; i++) {
            assertThat(login(email, "wrong-password").getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        }
        // even the right password is refused for a while
        assertThat(login(email, "password123").getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);

        // another account is not affected
        String other = newEmail();
        register(other, "CLIENT");
        assertThat(login(other, "password123").getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void ownerCannotOpenClientAccountPage() throws Exception {
        String email = newEmail();
        register(email, "OWNER");
        String token = (String) login(email, "password123").getBody().get("accessToken");

        assertThat(rawGet("/client/account", "access_token=" + token).statusCode()).isEqualTo(403);
    }

    @Test
    void expiredRefreshTokensArePurged() {
        String email = newEmail();
        Long userId = ((Number) register(email, "CLIENT").getBody().get("id")).longValue();
        String hash = UUID.randomUUID().toString().replace("-", "");
        jdbc.update("INSERT INTO refresh_tokens (user_id, token_hash, expires_at) VALUES (?,?,?)",
                userId, hash, LocalDateTime.now().minusDays(1));

        refreshTokens.purgeExpired();

        Integer left = jdbc.queryForObject("SELECT COUNT(*) FROM refresh_tokens WHERE token_hash = ?", Integer.class, hash);
        assertThat(left).isZero();
    }

    @Test
    void healthEndpointIsPublicButOtherActuatorEndpointsAreNot() throws Exception {
        ResponseEntity<String> health = http.get().uri("/actuator/health").retrieve().toEntity(String.class);

        assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(health.getBody()).contains("UP");
        assertThat(rawGet("/actuator/env", null).statusCode()).isNotEqualTo(200);
    }

    // ---- helpers ----

    private static String newEmail() {
        return "u-" + UUID.randomUUID() + "@test.com";
    }

    private ResponseEntity<Map> register(String email, String role) {
        return registerRaw(Map.of("fullName", "Test", "email", email, "password", "password123",
                "role", role, "salonName", "Test Salon", "city", "Kyiv"));
    }

    private ResponseEntity<Map> registerRaw(Map<String, ?> body) {
        return http.post().uri("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .body(body).retrieve().toEntity(Map.class);
    }

    private ResponseEntity<Map> login(String email, String password) {
        return http.post().uri("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", email, "password", password)).retrieve().toEntity(Map.class);
    }

    private int postForm(String path, String body) {
        return http.post().uri(path).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(body).retrieve().toBodilessEntity().getStatusCode().value();
    }

    private HttpResponse<String> rawGet(String path, String cookie) throws Exception {
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET();
        if (cookie != null) {
            req.header("Cookie", cookie);
        }
        return raw.send(req.build(), HttpResponse.BodyHandlers.ofString());
    }
}