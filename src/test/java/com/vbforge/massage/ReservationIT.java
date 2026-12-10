package com.vbforge.massage;

import com.vbforge.massage.auth.AuthDtos.RegisterRequest;
import com.vbforge.massage.auth.AuthService;
import com.vbforge.massage.catalog.SubscriptionService;
import com.vbforge.massage.common.NotFoundException;
import com.vbforge.massage.reservation.*;
import com.vbforge.massage.reservation.SlotService.Slot;
import com.vbforge.massage.salon.*;
import com.vbforge.massage.salon.SalonService.HoursInput;
import com.vbforge.massage.user.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfig.class)
class ReservationIT {

    @Autowired AuthService auth;
    @Autowired SalonService salons;
    @Autowired TreatmentService treatments;
    @Autowired SubscriptionService subscriptions;
    @Autowired ReservationService reservations;
    @Autowired SlotService slotService;
    @Autowired ReservationRepository reservationRepo;

    Salon salon;
    Treatment service;   // 60 minutes
    LocalDate day;

    @BeforeEach
    void setUp() {
        salon = newOwnerSalon();
        service = treatments.create(salon.getId(), new TreatmentForm("Relax", "d", 60, new BigDecimal("900.00")));
        salons.saveHours(salon.getId(), IntStream.rangeClosed(1, 7)
                .mapToObj(d -> new HoursInput(d, LocalTime.of(10, 0), LocalTime.of(18, 0))).toList());
        day = LocalDate.now().plusDays(3);
    }

    @Test
    void requestNeedsSubscription() {
        Long client = newClient();

        assertThatThrownBy(() -> request(client, 10, 0))
                .isInstanceOf(BookingException.class)
                .hasFieldOrPropertyWithValue("error", BookingError.NOT_SUBSCRIBED);
    }

    @Test
    void pendingRequestBlocksOverlappingSlots() {
        Long client = subscribedClient();
        request(client, 10, 0);

        Map<LocalTime, Boolean> free = availability();
        assertThat(free.get(LocalTime.of(10, 0))).isFalse();
        assertThat(free.get(LocalTime.of(10, 30))).isFalse();   // overlaps the 10:00-11:00 session
        assertThat(free.get(LocalTime.of(9, 30))).isNull();      // salon is closed before 10:00
        assertThat(free.get(LocalTime.of(11, 0))).isTrue();
        assertThat(free.get(LocalTime.of(17, 0))).isTrue();      // last start: ends exactly at closing time
        assertThat(free).doesNotContainKey(LocalTime.of(17, 30));
    }

    @Test
    void timesOutsideWorkingHoursOrGridAreRejected() {
        Long client = subscribedClient();

        assertSlotRejected(() -> request(client, 8, 0));     // before opening
        assertSlotRejected(() -> request(client, 17, 30));   // would end after closing
        assertSlotRejected(() -> request(client, 10, 15));   // not on the 30-minute grid
        assertThat(request(client, 17, 0).getStatus()).isEqualTo(ReservationStatus.PENDING);
    }

    @Test
    void denyFreesTheSlot() {
        Long first = subscribedClient();
        Long second = subscribedClient();
        Reservation r = request(first, 12, 0);
        assertSlotRejected(() -> request(second, 12, 0));

        reservations.deny(salon.getId(), r.getId());

        assertThat(request(second, 12, 0).getStatus()).isEqualTo(ReservationStatus.PENDING);
    }

    @Test
    void ownerAndClientIsolation() {
        Long client = subscribedClient();
        Reservation r = request(client, 11, 0);
        Salon otherSalon = newOwnerSalon();
        Long otherClient = newClient();

        assertThatThrownBy(() -> reservations.confirm(otherSalon.getId(), r.getId())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> reservations.deny(otherSalon.getId(), r.getId())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> reservations.cancel(otherClient, r.getId())).isInstanceOf(NotFoundException.class);

        reservations.confirm(salon.getId(), r.getId());
        assertThat(reservationRepo.findById(r.getId()).orElseThrow().getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    void atMostThreePendingRequestsPerSalon() {
        Long client = subscribedClient();
        request(client, 10, 0);
        request(client, 11, 0);
        request(client, 12, 0);

        assertThatThrownBy(() -> request(client, 13, 0))
                .isInstanceOf(BookingException.class)
                .hasFieldOrPropertyWithValue("error", BookingError.TOO_MANY_PENDING);
    }

    @Test
    void confirmedBookingCanBeCancelledOnlyUntil24HoursBefore() {
        Long client = subscribedClient();
        Reservation soon = persistConfirmed(client, LocalDateTime.now().plusHours(5));
        Reservation later = persistConfirmed(client, LocalDateTime.now().plusDays(3));

        assertThatThrownBy(() -> reservations.cancel(client, soon.getId()))
                .isInstanceOf(BookingException.class)
                .hasFieldOrPropertyWithValue("error", BookingError.TOO_LATE);

        reservations.cancel(client, later.getId());
        assertThat(reservationRepo.findById(later.getId()).orElseThrow().getStatus())
                .isEqualTo(ReservationStatus.CANCELLED);
    }

    @Test
    void onlyOneOfManyConcurrentRequestsForTheSameSlotWins() throws Exception {
        int n = 6;
        List<Long> clients = IntStream.range(0, n).mapToObj(i -> subscribedClient()).toList();
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch go = new CountDownLatch(1);

        List<Future<Boolean>> results = new ArrayList<>();
        for (Long c : clients) {
            results.add(pool.submit(() -> {
                go.await();
                try {
                    request(c, 14, 0);
                    return true;
                } catch (BookingException e) {
                    return false;
                }
            }));
        }
        go.countDown();

        long wins = 0;
        for (Future<Boolean> f : results) {
            if (f.get(30, TimeUnit.SECONDS)) {
                wins++;
            }
        }
        pool.shutdown();

        assertThat(wins).isEqualTo(1);
        assertThat(reservationRepo.findActiveBetween(salon.getId(), day.atStartOfDay(), day.plusDays(1).atStartOfDay()))
                .hasSize(1);
    }

    // ---- helpers ----

    private Reservation request(Long clientId, int hour, int minute) {
        return reservations.request(clientId, salon.getId(), service.getId(), day.atTime(hour, minute), null);
    }

    private void assertSlotRejected(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOf(BookingException.class)
                .hasFieldOrPropertyWithValue("error", BookingError.SLOT_UNAVAILABLE);
    }

    private Map<LocalTime, Boolean> availability() {
        return slotService.slots(salon.getId(), 60, day).stream()
                .collect(Collectors.toMap(Slot::time, Slot::available));
    }

    private Reservation persistConfirmed(Long clientId, LocalDateTime start) {
        Reservation r = new Reservation(salon.getId(), clientId, service.getId(), start, start.plusMinutes(60), null);
        r.confirm();
        return reservationRepo.save(r);
    }

    private Salon newOwnerSalon() {
        var owner = auth.register(new RegisterRequest("Owner", email(), null, "password123",
                Role.OWNER, "Salon " + UUID.randomUUID(), "Kyiv"));
        return salons.requireSalon(owner.getId());
    }

    private Long newClient() {
        return auth.register(new RegisterRequest("Client", email(), "+380000000", "password123",
                Role.CLIENT, null, null)).getId();
    }

    private Long subscribedClient() {
        Long id = newClient();
        subscriptions.subscribe(id, salon.getId());
        return id;
    }

    private static String email() {
        return "u-" + UUID.randomUUID() + "@test.com";
    }
}