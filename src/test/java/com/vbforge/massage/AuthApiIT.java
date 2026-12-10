package com.vbforge.massage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfig.class)
class AuthApiIT {

    @Value("${local.server.port}")
    int port;

    RestClient http;

    @BeforeEach
    void setUp() {
        http = RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultStatusHandler(status -> true, (req, res) -> { })   // we assert status codes ourselves
                .build();
    }

    @Test
    void registerLoginAndCallProtectedEndpoint() {
        String email = newEmail();
        assertThat(register(email, "OWNER").getStatusCode()).isEqualTo(HttpStatus.CREATED);

        Map<String, String> tokens = login(email, "password123").getBody();

        assertThat(tokens).containsKeys("accessToken", "refreshToken");

        ResponseEntity<Map> me = http.get().uri("/api/me")
                .header("Authorization", "Bearer " + tokens.get("accessToken"))
                .retrieve().toEntity(Map.class);

        assertThat(me.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(me.getBody()).containsEntry("email", email).containsEntry("role", "OWNER");
    }

    @Test
    void protectedEndpointWithoutTokenIs401() {
        ResponseEntity<Void> res = http.get().uri("/api/me").retrieve().toBodilessEntity();
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void duplicateEmailIs409() {
        String email = newEmail();
        register(email, "CLIENT");
        assertThat(register(email, "CLIENT").getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void wrongPasswordIs401() {
        String email = newEmail();
        register(email, "CLIENT");
        assertThat(login(email, "wrong-password").getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void refreshRotatesAndReuseIsRejected() {
        String email = newEmail();
        register(email, "CLIENT");
        String first = (String) login(email, "password123").getBody().get("refreshToken");

        ResponseEntity<Map> rotated = refresh(first);
        assertThat(rotated.getStatusCode()).isEqualTo(HttpStatus.OK);
        String second = (String) rotated.getBody().get("refreshToken");
        assertThat(second).isNotEqualTo(first);

        // replaying the old token fails and revokes the whole family
        assertThat(refresh(first).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(refresh(second).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    // ---- helpers ----

    private static String newEmail() {
        return "user-" + UUID.randomUUID() + "@test.com";
    }

    private ResponseEntity<Map> register(String email, String role) {
        return http.post().uri("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("fullName", "Test User", "email", email, "password", "password123",
                        "role", role, "salonName", "Test Salon", "city", "Kyiv"))
                .retrieve().toEntity(Map.class);
    }

    private ResponseEntity<Map> login(String email, String password) {
        return http.post().uri("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", email, "password", password))
                .retrieve().toEntity(Map.class);
    }

    private ResponseEntity<Map> refresh(String token) {
        return http.post().uri("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("refreshToken", token))
                .retrieve().toEntity(Map.class);
    }
}