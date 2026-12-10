package com.vbforge.massage;

import com.vbforge.massage.auth.AuthDtos.RegisterRequest;
import com.vbforge.massage.auth.AuthService;
import com.vbforge.massage.common.NotFoundException;
import com.vbforge.massage.salon.*;
import com.vbforge.massage.salon.SalonService.HoursInput;
import com.vbforge.massage.user.Role;
import com.vbforge.massage.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfig.class)
class TreatmentIsolationIT {

    @Autowired AuthService auth;
    @Autowired SalonService salons;
    @Autowired TreatmentService treatments;
    @Autowired JdbcTemplate jdbc;

    Salon salonA;
    Salon salonB;

    @BeforeEach
    void setUp() {
        salonA = newOwnerSalon("Salon A");
        salonB = newOwnerSalon("Salon B");
    }

    @Test
    void ownerSeesOnlyOwnServices() {
        treatments.create(salonA.getId(), form("Relax A"));
        treatments.create(salonB.getId(), form("Relax B"));

        assertThat(treatments.list(salonA.getId())).extracting(Treatment::getName).containsExactly("Relax A");
        assertThat(treatments.list(salonB.getId())).extracting(Treatment::getName).containsExactly("Relax B");
    }

    @Test
    void otherOwnerCannotReadUpdateOrRemove() {
        Treatment t = treatments.create(salonA.getId(), form("Private"));

        assertThatThrownBy(() -> treatments.get(salonB.getId(), t.getId())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> treatments.update(salonB.getId(), t.getId(), form("Hacked")))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> treatments.remove(salonB.getId(), t.getId())).isInstanceOf(NotFoundException.class);

        assertThat(treatments.get(salonA.getId(), t.getId()).getName()).isEqualTo("Private");
    }

    @Test
    void removeWithoutBookingsDeletesRow() {
        Treatment t = treatments.create(salonA.getId(), form("Temp"));

        assertThat(treatments.remove(salonA.getId(), t.getId())).isFalse();
        assertThat(count("SELECT COUNT(*) FROM services WHERE id = ?", t.getId())).isZero();
    }

    @Test
    void removeWithBookingsArchivesInstead() {
        Treatment t = treatments.create(salonA.getId(), form("Booked"));
        User client = auth.register(new RegisterRequest("Client", email(), null, "password123",
                Role.CLIENT, null, null));
        jdbc.update("INSERT INTO reservations (salon_id, client_id, service_id, start_at, end_at) VALUES (?,?,?,?,?)",
                salonA.getId(), client.getId(), t.getId(),
                LocalDateTime.of(2030, 1, 1, 10, 0), LocalDateTime.of(2030, 1, 1, 11, 0));

        assertThat(treatments.remove(salonA.getId(), t.getId())).isTrue();

        assertThat(treatments.list(salonA.getId())).isEmpty();
        assertThat(count("SELECT COUNT(*) FROM services WHERE id = ? AND active = false", t.getId())).isEqualTo(1);
    }

    @Test
    void savingHoursReplacesTheWholeSchedule() {
        salons.saveHours(salonA.getId(), List.of(
                new HoursInput(1, LocalTime.of(10, 0), LocalTime.of(18, 0)),
                new HoursInput(2, LocalTime.of(11, 0), LocalTime.of(15, 0))));
        salons.saveHours(salonA.getId(), List.of(new HoursInput(1, LocalTime.of(9, 0), LocalTime.of(17, 0))));

        List<WorkingHour> hours = salons.hours(salonA.getId());
        assertThat(hours).hasSize(1);
        assertThat(hours.get(0).getOpenTime()).isEqualTo(LocalTime.of(9, 0));
        assertThat(salons.hours(salonB.getId())).isEmpty();
    }

    // ---- helpers ----

    private Salon newOwnerSalon(String name) {
        User owner = auth.register(new RegisterRequest("Owner", email(), null, "password123",
                Role.OWNER, name, "Kyiv"));
        return salons.requireSalon(owner.getId());
    }

    private static String email() {
        return "u-" + UUID.randomUUID() + "@test.com";
    }

    private static TreatmentForm form(String name) {
        return new TreatmentForm(name, "desc", 60, new BigDecimal("900.00"));
    }

    private Integer count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }
}