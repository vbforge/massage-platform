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
class OwnerPagesIT {

    @Value("${local.server.port}")
    int port;

    RestClient http;

    @BeforeEach
    void setUp() {
        http = RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultStatusHandler(status -> true, (req, res) -> { })
                .build();
    }

    @Test
    void ownerCanOpenServicesPage() {
        String token = registerAndLogin("OWNER");

        ResponseEntity<String> res = page("/owner/services", token);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody()).contains("Services");
    }

    @Test
    void clientIsForbiddenOnOwnerPages() {
        String token = registerAndLogin("CLIENT");

        assertThat(page("/owner/services", token).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(page("/owner/hours", token).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(page("/owner/dashboard", token).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void bookingPagesAreRoleProtected() {
        String owner = registerAndLogin("OWNER");
        String client = registerAndLogin("CLIENT");

        assertThat(page("/owner/bookings", owner).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(page("/client/bookings", client).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(page("/owner/bookings", client).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(page("/client/bookings", owner).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    private ResponseEntity<String> page(String path, String accessToken) {
        return http.get().uri(path).header("Cookie", "access_token=" + accessToken)
                .retrieve().toEntity(String.class);
    }

    private String registerAndLogin(String role) {
        String email = "u-" + UUID.randomUUID() + "@test.com";
        http.post().uri("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("fullName", "Test", "email", email, "password", "password123",
                        "role", role, "salonName", "Test Salon", "city", "Kyiv"))
                .retrieve().toBodilessEntity();
        Map<?, ?> tokens = http.post().uri("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", email, "password", "password123"))
                .retrieve().body(Map.class);
        return (String) tokens.get("accessToken");
    }
}