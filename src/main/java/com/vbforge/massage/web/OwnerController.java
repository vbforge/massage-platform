package com.vbforge.massage.web;

import com.vbforge.massage.salon.*;
import com.vbforge.massage.salon.SalonService.HoursInput;
import com.vbforge.massage.catalog.SubscriptionService;
import com.vbforge.massage.reservation.ReservationService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.*;

@Controller
@RequestMapping("/owner")
public class OwnerController {

    public record DayRow(int day, String label, String open, String close) {}

    private final SalonService salons;
    private final TreatmentService treatments;
    private final SubscriptionService subscriptions;
    private final ReservationService reservations;

    public OwnerController(SalonService salons, TreatmentService treatments,
                           SubscriptionService subscriptions, ReservationService reservations) {
        this.salons = salons;
        this.treatments = treatments;
        this.subscriptions = subscriptions;
        this.reservations = reservations;
    }

    /** An owner without a salon (e.g. registered in Stage 2) is sent to the "create salon" form. */
    @ExceptionHandler(SalonRequiredException.class)
    String noSalon() {
        return "redirect:/owner/salon";
    }

    // ---------- dashboard ----------

    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal Jwt jwt, Model model) {
        Salon salon = salons.requireSalon(ownerId(jwt));
        model.addAttribute("salon", salon);
        model.addAttribute("serviceCount", treatments.list(salon.getId()).size());
        model.addAttribute("openDays", salons.hours(salon.getId()).size());
        model.addAttribute("subscribers", subscriptions.count(salon.getId()));
        model.addAttribute("pending", reservations.countPending(salon.getId()));
        return "owner/dashboard";
    }

    // ---------- salon ----------

    @GetMapping("/salon")
    public String salonForm(@AuthenticationPrincipal Jwt jwt, Model model) {
        Optional<Salon> salon = salons.find(ownerId(jwt));
        model.addAttribute("form", salon.map(SalonForm::from).orElseGet(SalonForm::empty));
        model.addAttribute("isNew", salon.isEmpty());
        return "owner/salon";
    }

    @PostMapping("/salon")
    public String saveSalon(@AuthenticationPrincipal Jwt jwt,
                            @Valid @ModelAttribute("form") SalonForm form, BindingResult br, Model model) {
        if (br.hasErrors()) {
            model.addAttribute("errors", FormErrors.of(br));
            model.addAttribute("isNew", salons.find(ownerId(jwt)).isEmpty());
            return "owner/salon";
        }
        salons.createOrUpdate(ownerId(jwt), form);
        return "redirect:/owner/dashboard?saved";
    }

    // ---------- services ----------

    @GetMapping("/services")
    public String services(@AuthenticationPrincipal Jwt jwt, Model model) {
        Salon salon = salons.requireSalon(ownerId(jwt));
        return servicesView(model, salon, TreatmentForm.empty(), "/owner/services", false, Map.of());
    }

    @PostMapping("/services")
    public String addService(@AuthenticationPrincipal Jwt jwt,
                             @Valid @ModelAttribute("form") TreatmentForm form, BindingResult br, Model model) {
        Salon salon = salons.requireSalon(ownerId(jwt));
        if (br.hasErrors()) {
            return servicesView(model, salon, form, "/owner/services", false, FormErrors.of(br));
        }
        treatments.create(salon.getId(), form);
        return "redirect:/owner/services?saved";
    }

    @GetMapping("/services/{id}/edit")
    public String editService(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, Model model) {
        Salon salon = salons.requireSalon(ownerId(jwt));
        Treatment t = treatments.get(salon.getId(), id);
        return servicesView(model, salon, TreatmentForm.from(t), "/owner/services/" + id, true, Map.of());
    }

    @PostMapping("/services/{id}")
    public String updateService(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                @Valid @ModelAttribute("form") TreatmentForm form, BindingResult br, Model model) {
        Salon salon = salons.requireSalon(ownerId(jwt));
        if (br.hasErrors()) {
            return servicesView(model, salon, form, "/owner/services/" + id, true, FormErrors.of(br));
        }
        treatments.update(salon.getId(), id, form);
        return "redirect:/owner/services?saved";
    }

    @PostMapping("/services/{id}/remove")
    public String removeService(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        Salon salon = salons.requireSalon(ownerId(jwt));
        boolean archived = treatments.remove(salon.getId(), id);
        return "redirect:/owner/services?" + (archived ? "archived" : "removed");
    }

    // ---------- working hours ----------

    @GetMapping("/hours")
    public String hours(@AuthenticationPrincipal Jwt jwt, Model model) {
        Salon salon = salons.requireSalon(ownerId(jwt));
        Map<Integer, WorkingHour> saved = new HashMap<>();
        salons.hours(salon.getId()).forEach(h -> saved.put(h.getDayOfWeek(), h));
        List<DayRow> rows = new ArrayList<>();
        for (int d = 1; d <= 7; d++) {
            WorkingHour h = saved.get(d);
            rows.add(new DayRow(d, label(d), h == null ? "" : h.getOpenTime().toString(),
                    h == null ? "" : h.getCloseTime().toString()));
        }
        model.addAttribute("days", rows);
        return "owner/hours";
    }

    @PostMapping("/hours")
    public String saveHours(@AuthenticationPrincipal Jwt jwt, @RequestParam Map<String, String> params, Model model) {
        Salon salon = salons.requireSalon(ownerId(jwt));
        List<HoursInput> inputs = new ArrayList<>();
        List<DayRow> rows = new ArrayList<>();
        Map<String, String> errors = new HashMap<>();

        for (int d = 1; d <= 7; d++) {
            String open = params.getOrDefault("open-" + d, "").trim();
            String close = params.getOrDefault("close-" + d, "").trim();
            rows.add(new DayRow(d, label(d), open, close));
            if (open.isEmpty() && close.isEmpty()) {
                continue;   // closed day
            }
            try {
                LocalTime from = LocalTime.parse(open);
                LocalTime to = LocalTime.parse(close);
                if (from.isBefore(to)) {
                    inputs.add(new HoursInput(d, from, to));
                } else {
                    errors.put("day-" + d, "Opening time must be before closing time");
                }
            } catch (DateTimeParseException e) {
                errors.put("day-" + d, "Fill both times, or leave both empty for a closed day");
            }
        }

        if (!errors.isEmpty()) {
            model.addAttribute("days", rows);
            model.addAttribute("errors", errors);
            return "owner/hours";
        }
        salons.saveHours(salon.getId(), inputs);
        return "redirect:/owner/hours?saved";
    }

    // ---------- helpers ----------

    private String servicesView(Model model, Salon salon, TreatmentForm form, String action,
                                boolean editing, Map<String, String> errors) {
        model.addAttribute("treatments", treatments.list(salon.getId()));
        model.addAttribute("form", form);
        model.addAttribute("formAction", action);
        model.addAttribute("editing", editing);
        model.addAttribute("errors", errors);
        return "owner/services";
    }

    private static Long ownerId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }

    private static String label(int day) {
        return DayOfWeek.of(day).getDisplayName(TextStyle.FULL, Locale.ENGLISH);
    }
}