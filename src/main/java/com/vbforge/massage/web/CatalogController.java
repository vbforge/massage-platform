package com.vbforge.massage.web;

import com.vbforge.massage.catalog.CatalogService;
import com.vbforge.massage.catalog.CatalogService.SalonDetails;
import com.vbforge.massage.catalog.SubscriptionService;
import com.vbforge.massage.reservation.BookingError;
import com.vbforge.massage.reservation.BookingException;
import com.vbforge.massage.reservation.ReservationService;
import com.vbforge.massage.reservation.SlotService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalTime;

@Controller
public class CatalogController {

    private final CatalogService catalog;
    private final SubscriptionService subscriptions;
    private final SlotService slotService;
    private final ReservationService reservations;

    public CatalogController(CatalogService catalog, SubscriptionService subscriptions,
                             SlotService slotService, ReservationService reservations) {
        this.catalog = catalog;
        this.subscriptions = subscriptions;
        this.slotService = slotService;
        this.reservations = reservations;
    }

    @GetMapping("/")
    public String index(@RequestParam(required = false) String q, Model model) {
        model.addAttribute("q", q == null ? "" : q);
        model.addAttribute("cards", catalog.search(q));
        return "index";
    }

    @GetMapping("/salons/{id}")
    public String salon(@PathVariable Long id,
                        @RequestParam(required = false) Long serviceId,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                        @RequestParam(required = false) String error,
                        @AuthenticationPrincipal Jwt jwt, Model model) {
        SalonDetails d = catalog.details(id);
        boolean client = jwt != null && "CLIENT".equals(jwt.getClaimAsString("role"));
        boolean subscribed = client && subscriptions.isSubscribed(clientId(jwt), id);

        model.addAttribute("salon", d.salon());
        model.addAttribute("services", d.services());
        model.addAttribute("hours", d.hours());
        model.addAttribute("subscribers", d.subscribers());
        model.addAttribute("canSubscribe", client);
        model.addAttribute("subscribed", subscribed);
        model.addAttribute("today", LocalDate.now());
        model.addAttribute("maxDate", LocalDate.now().plusDays(SlotService.MAX_DAYS_AHEAD));
        model.addAttribute("error", BookingError.messageFor(error));

        if (subscribed && serviceId != null && date != null) {
            d.services().stream().filter(s -> s.getId().equals(serviceId)).findFirst().ifPresent(t -> {
                model.addAttribute("selectedService", t);
                model.addAttribute("selectedDate", date);
                model.addAttribute("slots", slotService.slots(id, t.getDurationMinutes(), date));
            });
        }
        return "salon-page";
    }

    @PostMapping("/salons/{id}/subscribe")
    public String subscribe(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        try {
            subscriptions.subscribe(clientId(jwt), id);
        } catch (DataIntegrityViolationException e) {
            // double click: the subscription already exists
        }
        return "redirect:/salons/" + id + "?subscribed";
    }

    @PostMapping("/salons/{id}/unsubscribe")
    public String unsubscribe(@PathVariable Long id, @RequestParam(required = false) String from,
                              @AuthenticationPrincipal Jwt jwt) {
        subscriptions.unsubscribe(clientId(jwt), id);
        return "home".equals(from) ? "redirect:/client/home?unsubscribed"
                                   : "redirect:/salons/" + id + "?unsubscribed";
    }

    @PostMapping("/salons/{id}/book")
    public String book(@PathVariable Long id,
                       @RequestParam Long serviceId,
                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime time,
                       @RequestParam(required = false) String note,
                       @AuthenticationPrincipal Jwt jwt) {
        try {
            reservations.request(clientId(jwt), id, serviceId, date.atTime(time), note);
            return "redirect:/client/bookings?requested";
        } catch (BookingException e) {
            return "redirect:/salons/" + id + "?serviceId=" + serviceId + "&date=" + date
                    + "&error=" + e.getError().name();
        }
    }

    private static Long clientId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}