package com.vbforge.massage.salon;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

@Service
public class SalonService {

    public record HoursInput(int day, LocalTime open, LocalTime close) {}

    private final SalonRepository salons;
    private final WorkingHourRepository hours;

    public SalonService(SalonRepository salons, WorkingHourRepository hours) {
        this.salons = salons;
        this.hours = hours;
    }

    @Transactional(readOnly = true)
    public Optional<Salon> find(Long ownerId) {
        return salons.findByOwnerId(ownerId);
    }

    /** The owner's own salon. The salon is always derived from the owner, never from request input. */
    @Transactional(readOnly = true)
    public Salon requireSalon(Long ownerId) {
        return salons.findByOwnerId(ownerId).orElseThrow(SalonRequiredException::new);
    }

    @Transactional
    public Salon createOrUpdate(Long ownerId, SalonForm f) {
        Salon salon = salons.findByOwnerId(ownerId)
                .orElseGet(() -> new Salon(ownerId, f.name().trim(), f.city().trim(), null));
        salon.update(f.name().trim(), f.city().trim(), blankToNull(f.phone()), blankToNull(f.description()));
        return salons.save(salon);
    }

    @Transactional(readOnly = true)
    public List<WorkingHour> hours(Long salonId) {
        return hours.findBySalonIdOrderByDayOfWeek(salonId);
    }

    /** Replaces the whole weekly schedule. Days that are not in the list are closed. */
    @Transactional
    public void saveHours(Long salonId, List<HoursInput> inputs) {
        hours.clearForSalon(salonId);
        hours.saveAll(inputs.stream()
                .map(i -> new WorkingHour(salonId, i.day(), i.open(), i.close()))
                .toList());
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}