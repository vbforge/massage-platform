package com.vbforge.massage.salon;

import com.vbforge.massage.common.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Every method takes the salon id of the logged-in owner and filters by it. */
@Service
public class TreatmentService {

    private final TreatmentRepository repo;

    public TreatmentService(TreatmentRepository repo) {
        this.repo = repo;
    }

    @Transactional(readOnly = true)
    public List<Treatment> list(Long salonId) {
        return repo.findBySalonIdAndActiveTrueOrderByNameAsc(salonId);
    }

    @Transactional(readOnly = true)
    public Treatment get(Long salonId, Long id) {
        return repo.findByIdAndSalonIdAndActiveTrue(id, salonId).orElseThrow(NotFoundException::new);
    }

    @Transactional
    public Treatment create(Long salonId, TreatmentForm f) {
        return repo.save(new Treatment(salonId, f.name().trim(), blankToNull(f.description()),
                f.durationMinutes(), f.price()));
    }

    @Transactional
    public Treatment update(Long salonId, Long id, TreatmentForm f) {
        Treatment t = get(salonId, id);
        t.update(f.name().trim(), blankToNull(f.description()), f.durationMinutes(), f.price());
        return t;
    }

    /** @return true if the service was archived (it has bookings), false if it was deleted. */
    @Transactional
    public boolean remove(Long salonId, Long id) {
        Treatment t = get(salonId, id);
        if (repo.countReservations(id) > 0) {
            t.deactivate();
            return true;
        }
        repo.delete(t);
        return false;
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}