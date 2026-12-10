package com.vbforge.massage.reservation;

import com.vbforge.massage.salon.WorkingHour;
import com.vbforge.massage.salon.WorkingHourRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Generates bookable start times from working hours, the service duration and existing reservations. */
@Service
public class SlotService {

    public record Slot(LocalTime time, boolean available) {}

    public static final int STEP_MINUTES = 30;
    public static final int MAX_DAYS_AHEAD = 30;

    private final WorkingHourRepository hours;
    private final ReservationRepository reservations;

    public SlotService(WorkingHourRepository hours, ReservationRepository reservations) {
        this.hours = hours;
        this.reservations = reservations;
    }

    @Transactional(readOnly = true)
    public List<Slot> slots(Long salonId, int durationMinutes, LocalDate date) {
        LocalDate today = LocalDate.now();
        if (date.isBefore(today) || date.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            return List.of();
        }
        Optional<WorkingHour> day = hours.findBySalonIdAndDayOfWeek(salonId, date.getDayOfWeek().getValue());
        if (day.isEmpty()) {
            return List.of();
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime closeAt = date.atTime(day.get().getCloseTime());
        List<Reservation> busy = reservations.findActiveBetween(salonId, date.atStartOfDay(), date.plusDays(1).atStartOfDay());

        List<Slot> result = new ArrayList<>();
        for (LocalDateTime start = date.atTime(day.get().getOpenTime());
             !start.plusMinutes(durationMinutes).isAfter(closeAt);
             start = start.plusMinutes(STEP_MINUTES)) {
            LocalDateTime from = start;
            LocalDateTime to = start.plusMinutes(durationMinutes);
            boolean free = from.isAfter(now)
                    && busy.stream().noneMatch(r -> r.getStartAt().isBefore(to) && r.getEndAt().isAfter(from));
            result.add(new Slot(from.toLocalTime(), free));
        }
        return result;
    }
}