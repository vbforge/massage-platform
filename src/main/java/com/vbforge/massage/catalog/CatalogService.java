package com.vbforge.massage.catalog;

import com.vbforge.massage.common.NotFoundException;
import com.vbforge.massage.salon.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.format.TextStyle;
import java.util.*;
import java.util.stream.Collectors;

/** Read-only public view of salons. */
@Service
public class CatalogService {

    public record SalonCard(Long id, String name, String city, String description,
                            List<String> serviceNames, int moreCount, BigDecimal minPrice) {}

    public record HoursLine(String day, String text) {}

    public record SalonDetails(Salon salon, List<Treatment> services, List<HoursLine> hours, long subscribers) {}

    private static final int PAGE_SIZE = 60;

    private final SalonRepository salons;
    private final TreatmentRepository treatments;
    private final SalonService salonService;
    private final SubscriptionRepository subscriptions;

    public CatalogService(SalonRepository salons, TreatmentRepository treatments,
                          SalonService salonService, SubscriptionRepository subscriptions) {
        this.salons = salons;
        this.treatments = treatments;
        this.salonService = salonService;
        this.subscriptions = subscriptions;
    }

    @Transactional(readOnly = true)
    public List<SalonCard> search(String q) {
        String term = q == null ? "" : q.trim();
        if (term.length() > 100) {
            term = term.substring(0, 100);
        }
        return cards(salons.search(term, PageRequest.of(0, PAGE_SIZE)));
    }

    @Transactional(readOnly = true)
    public List<SalonCard> cards(List<Salon> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        List<Long> ids = list.stream().map(Salon::getId).toList();
        Map<Long, List<Treatment>> bysalon = treatments.findBySalonIdInAndActiveTrueOrderByNameAsc(ids).stream()
                .collect(Collectors.groupingBy(Treatment::getSalonId));

        return list.stream().map(s -> {
            List<Treatment> ts = bySalon(bysalon, s.getId());
            List<String> names = ts.stream().map(Treatment::getName).limit(4).toList();
            BigDecimal min = ts.stream().map(Treatment::getPrice).min(Comparator.naturalOrder()).orElse(null);
            return new SalonCard(s.getId(), s.getName(), s.getCity(), abbreviate(s.getDescription(), 140),
                    names, Math.max(0, ts.size() - names.size()), min);
        }).toList();
    }

    @Transactional(readOnly = true)
    public SalonDetails details(Long salonId) {
        Salon salon = salons.findById(salonId).orElseThrow(NotFoundException::new);
        return new SalonDetails(salon,
                treatments.findBySalonIdAndActiveTrueOrderByNameAsc(salonId),
                hoursLines(salonService.hours(salonId)),
                subscriptions.countBySalonId(salonId));
    }

    private static List<Treatment> bySalon(Map<Long, List<Treatment>> map, Long id) {
        return map.getOrDefault(id, List.of());
    }

    private static List<HoursLine> hoursLines(List<WorkingHour> hours) {
        Map<Integer, WorkingHour> byDay = new HashMap<>();
        hours.forEach(h -> byDay.put(h.getDayOfWeek(), h));
        List<HoursLine> lines = new ArrayList<>();
        for (int d = 1; d <= 7; d++) {
            WorkingHour h = byDay.get(d);
            lines.add(new HoursLine(
                    DayOfWeek.of(d).getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                    h == null ? "Closed" : h.getOpenTime() + " – " + h.getCloseTime()));
        }
        return lines;
    }

    private static String abbreviate(String text, int max) {
        if (text == null || text.length() <= max) {
            return text;
        }
        return text.substring(0, max - 1).trim() + "…";
    }
}