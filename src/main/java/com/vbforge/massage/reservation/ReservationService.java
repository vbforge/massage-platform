package com.vbforge.massage.reservation;

import com.vbforge.massage.catalog.SubscriptionRepository;
import com.vbforge.massage.common.NotFoundException;
import com.vbforge.massage.salon.SalonRepository;
import com.vbforge.massage.salon.Treatment;
import com.vbforge.massage.salon.TreatmentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class ReservationService {

    private static final int MAX_PENDING_PER_SALON = 3;
    private static final int CANCEL_HOURS = 24;
    private static final int NOTE_MAX = 500;

    private final SalonRepository salons;
    private final SubscriptionRepository subscriptions;
    private final TreatmentRepository treatments;
    private final ReservationRepository reservations;
    private final SlotService slotService;

    public ReservationService(SalonRepository salons, SubscriptionRepository subscriptions,
                              TreatmentRepository treatments, ReservationRepository reservations,
                              SlotService slotService) {
        this.salons = salons;
        this.subscriptions = subscriptions;
        this.treatments = treatments;
        this.reservations = reservations;
        this.slotService = slotService;
    }

    // ---------- client ----------

    @Transactional
    public Reservation request(Long clientId, Long salonId, Long serviceId, LocalDateTime start, String note) {
        // IMPORTANT: the salon lock must be the very first statement of this transaction.
        // Concurrent requests for the same salon queue here, and the overlap check below
        // then sees everything that was committed before us.
        salons.lockById(salonId).orElseThrow(NotFoundException::new);

        if (!subscriptions.existsByClientIdAndSalonId(clientId, salonId)) {
            throw new BookingException(BookingError.NOT_SUBSCRIBED);
        }
        Treatment service = treatments.findByIdAndSalonIdAndActiveTrue(serviceId, salonId)
                .orElseThrow(NotFoundException::new);
        if (reservations.countByClientIdAndSalonIdAndStatus(clientId, salonId, ReservationStatus.PENDING)
                >= MAX_PENDING_PER_SALON) {
            throw new BookingException(BookingError.TOO_MANY_PENDING);
        }

        // working hours, 30-minute grid, future time and overlaps are all checked by the slot generator
        boolean free = slotService.slots(salonId, service.getDurationMinutes(), start.toLocalDate()).stream()
                .anyMatch(s -> s.available() && s.time().equals(start.toLocalTime()));
        if (!free) {
            throw new BookingException(BookingError.SLOT_UNAVAILABLE);
        }
        return reservations.save(new Reservation(salonId, clientId, serviceId,
                start, start.plusMinutes(service.getDurationMinutes()), clean(note)));
    }

    @Transactional
    public void cancel(Long clientId, Long reservationId) {
        Reservation r = reservations.lockByIdAndClientId(reservationId, clientId).orElseThrow(NotFoundException::new);
        if (r.getStatus() != ReservationStatus.PENDING && r.getStatus() != ReservationStatus.CONFIRMED) {
            throw new BookingException(BookingError.INVALID_STATE);
        }
        LocalDateTime now = LocalDateTime.now();
        if (r.getStartAt().isBefore(now)) {
            throw new BookingException(BookingError.PAST);
        }
        if (r.getStatus() == ReservationStatus.CONFIRMED && r.getStartAt().isBefore(now.plusHours(CANCEL_HOURS))) {
            throw new BookingException(BookingError.TOO_LATE);
        }
        r.cancel();
    }

    // ---------- owner (always scoped by the owner's salon id) ----------

    @Transactional
    public void confirm(Long salonId, Long reservationId) {
        Reservation r = lockForSalon(salonId, reservationId);
        requirePending(r);
        if (r.getStartAt().isBefore(LocalDateTime.now())) {
            throw new BookingException(BookingError.PAST);
        }
        r.confirm();
    }

    @Transactional
    public void deny(Long salonId, Long reservationId) {
        Reservation r = lockForSalon(salonId, reservationId);
        requirePending(r);
        r.deny();
    }

    /** The owner cancels an already confirmed booking (no 24h limit for the owner). */
    @Transactional
    public void ownerCancel(Long salonId, Long reservationId) {
        Reservation r = lockForSalon(salonId, reservationId);
        if (r.getStatus() != ReservationStatus.CONFIRMED) {
            throw new BookingException(BookingError.INVALID_STATE);
        }
        r.cancel();
    }

    @Transactional(readOnly = true)
    public long countPending(Long salonId) {
        return reservations.countBySalonIdAndStatusAndStartAtAfter(salonId, ReservationStatus.PENDING, LocalDateTime.now());
    }

    // ---------- helpers ----------

    private Reservation lockForSalon(Long salonId, Long reservationId) {
        return reservations.lockByIdAndSalonId(reservationId, salonId).orElseThrow(NotFoundException::new);
    }

    private static void requirePending(Reservation r) {
        if (r.getStatus() != ReservationStatus.PENDING) {
            throw new BookingException(BookingError.INVALID_STATE);
        }
    }

    private static String clean(String note) {
        if (note == null || note.isBlank()) {
            return null;
        }
        String n = note.trim();
        return n.length() > NOTE_MAX ? n.substring(0, NOTE_MAX) : n;
    }
}