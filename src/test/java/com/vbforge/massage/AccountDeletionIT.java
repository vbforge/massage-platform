package com.vbforge.massage;

import com.vbforge.massage.auth.AccountService;
import com.vbforge.massage.auth.AuthDtos.RegisterRequest;
import com.vbforge.massage.auth.AuthService;
import com.vbforge.massage.catalog.SubscriptionService;
import com.vbforge.massage.common.NotFoundException;
import com.vbforge.massage.salon.Salon;
import com.vbforge.massage.salon.SalonService;
import com.vbforge.massage.salon.Treatment;
import com.vbforge.massage.salon.TreatmentForm;
import com.vbforge.massage.salon.TreatmentService;
import com.vbforge.massage.user.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfig.class)
class AccountDeletionIT {

    @Autowired AuthService auth;
    @Autowired AccountService accounts;
    @Autowired SalonService salons;
    @Autowired TreatmentService treatments;
    @Autowired SubscriptionService subscriptions;
    @Autowired JdbcTemplate jdbc;

    Long ownerId;
    Salon salon;
    Treatment service;

    @BeforeEach
    void setUp() {
        ownerId = auth.register(new RegisterRequest("Owner", email(), null, "password123",
                Role.OWNER, "Salon " + UUID.randomUUID(), "Kyiv")).getId();
        salon = salons.requireSalon(ownerId);
        service = treatments.create(salon.getId(), new TreatmentForm("Relax", "d", 60, new BigDecimal("900.00")));
    }

    @Test
    void deletingAClientRemovesTheirDataButNotTheSalon() {
        String email = email();
        Long clientId = auth.register(new RegisterRequest("Client", email, null, "password123",
                Role.CLIENT, null, null)).getId();
        subscriptions.subscribe(clientId, salon.getId());
        auth.login(email, "password123", "127.0.0.1");   // creates a refresh token
        jdbc.update("INSERT INTO reservations (salon_id, client_id, service_id, start_at, end_at) VALUES (?,?,?,?,?)",
                salon.getId(), clientId, service.getId(),
                LocalDateTime.of(2030, 1, 1, 10, 0), LocalDateTime.of(2030, 1, 1, 11, 0));

        accounts.deleteClient(clientId, "password123");

        assertThat(count("SELECT COUNT(*) FROM users WHERE id = ?", clientId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM subscriptions WHERE client_id = ?", clientId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM reservations WHERE client_id = ?", clientId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM refresh_tokens WHERE user_id = ?", clientId)).isZero();
        // the salon and its services are untouched
        assertThat(salons.find(ownerId)).isPresent();
        assertThat(treatments.list(salon.getId())).hasSize(1);
    }

    @Test
    void wrongPasswordKeepsTheAccount() {
        Long clientId = auth.register(new RegisterRequest("Client", email(), null, "password123",
                Role.CLIENT, null, null)).getId();

        assertThatThrownBy(() -> accounts.deleteClient(clientId, "nope")).isInstanceOf(BadCredentialsException.class);

        assertThat(count("SELECT COUNT(*) FROM users WHERE id = ?", clientId)).isEqualTo(1);
    }

    @Test
    void ownersCannotUseClientAccountDeletion() {
        assertThatThrownBy(() -> accounts.deleteClient(ownerId, "password123")).isInstanceOf(NotFoundException.class);

        assertThat(count("SELECT COUNT(*) FROM users WHERE id = ?", ownerId)).isEqualTo(1);
    }

    private Integer count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private static String email() {
        return "u-" + UUID.randomUUID() + "@test.com";
    }
}