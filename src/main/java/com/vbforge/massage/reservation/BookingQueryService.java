package com.vbforge.massage.reservation;

import com.vbforge.massage.salon.Salon;
import com.vbforge.massage.salon.SalonRepository;
import com.vbforge.massage.salon.Treatment;
import com.vbforge.massage.salon.TreatmentRepository;
import com.vbforge.massage.user.User;
import com.vbforge.massage.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class BookingQueryService {

    public record OwnerRow(Long id, String clientName, String clientPhone, String serviceName,
                           String when, String note, ReservationStatus status) {}

    public record OwnerBookings(List<OwnerRow> pending, List<OwnerRow> upcoming, List<OwnerRow> history) {}

    public record ClientRow(Long id, Long salonId, String salonName, String salonPhone, String serviceName,
                            String when, String note, ReservationStatus status,
                            boolean cancellable, boolean lateCancel) {}

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH);

    private final ReservationRepository reservations;
    private final UserRepository users;
    private final SalonRepository salons;
    private final TreatmentRepository treatments;

    public BookingQueryService(ReservationRepository reservations, UserRepository users,
                               SalonRepository salons, TreatmentRepository treatments) {
        this.reservations = reservations;
        this.users = users;
        this.salons = salons;
        this.treatments = treatments;
    }

    @Transactional(readOnly = true)
    public OwnerBookings forOwner(Long salonId) {
        LocalDateTime now = LocalDateTime.now();
        List<Reservation> all = reservations.findTop200BySalonIdOrderByStartAtDesc(salonId);

        Map<Long, User> clients = users.findAllById(all.stream().map(Reservation::getClientId).distinct().toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, Treatment> services = treatments.findAllById(all.stream().map(Reservation::getServiceId).distinct().toList())
                .stream().collect(Collectors.toMap(Treatment::getId, Function.identity()));

        List<OwnerRow> pending = new ArrayList<>();
        List<OwnerRow> upcoming = new ArrayList<>();
        List<OwnerRow> history = new ArrayList<>();
        for (Reservation r : all) {
            OwnerRow row = ownerRow(r, clients, services);
            if (r.getStatus() == ReservationStatus.PENDING && r.getStartAt().isAfter(now)) {
                pending.add(row);
            } else if (r.getStatus() == ReservationStatus.CONFIRMED && r.getEndAt().isAfter(now)) {
                upcoming.add(row);
            } else {
                history.add(row);
            }
        }
        Collections.reverse(pending);    // soonest first
        Collections.reverse(upcoming);
        return new OwnerBookings(pending, upcoming, history);
    }

    @Transactional(readOnly = true)
    public List<ClientRow> forClient(Long clientId) {
        LocalDateTime now = LocalDateTime.now();
        List<Reservation> all = reservations.findByClientIdOrderByStartAtDesc(clientId);

        Map<Long, Salon> salonMap = salons.findAllById(all.stream().map(Reservation::getSalonId).distinct().toList())
                .stream().collect(Collectors.toMap(Salon::getId, Function.identity()));
        Map<Long, Treatment> services = treatments.findAllById(all.stream().map(Reservation::getServiceId).distinct().toList())
                .stream().collect(Collectors.toMap(Treatment::getId, Function.identity()));

        return all.stream().map(r -> {
            Salon s = salonMap.get(r.getSalonId());
            Treatment t = services.get(r.getServiceId());
            boolean future = r.getStartAt().isAfter(now);
            boolean pending = r.getStatus() == ReservationStatus.PENDING && future;
            boolean confirmedFar = r.getStatus() == ReservationStatus.CONFIRMED
                    && !r.getStartAt().isBefore(now.plusHours(24));
            boolean late = r.getStatus() == ReservationStatus.CONFIRMED && future && !confirmedFar;
            return new ClientRow(r.getId(), r.getSalonId(),
                    s == null ? "(salon)" : s.getName(), s == null ? null : s.getPhone(),
                    t == null ? "(removed service)" : t.getName(),
                    when(r), r.getNote(), r.getStatus(), pending || confirmedFar, late);
        }).toList();
    }

    private OwnerRow ownerRow(Reservation r, Map<Long, User> clients, Map<Long, Treatment> services) {
        User c = clients.get(r.getClientId());
        Treatment t = services.get(r.getServiceId());
        return new OwnerRow(r.getId(),
                c == null ? "(deleted client)" : c.getFullName(), c == null ? null : c.getPhone(),
                t == null ? "(removed service)" : t.getName(),
                when(r), r.getNote(), r.getStatus());
    }

    private static String when(Reservation r) {
        return DAY.format(r.getStartAt()) + " · " + r.getStartAt().toLocalTime() + "–" + r.getEndAt().toLocalTime();
    }
}