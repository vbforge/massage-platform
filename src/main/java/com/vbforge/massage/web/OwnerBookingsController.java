package com.vbforge.massage.web;

import com.vbforge.massage.reservation.BookingError;
import com.vbforge.massage.reservation.BookingException;
import com.vbforge.massage.reservation.BookingQueryService;
import com.vbforge.massage.reservation.ReservationService;
import com.vbforge.massage.salon.SalonRequiredException;
import com.vbforge.massage.salon.SalonService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/owner/bookings")
public class OwnerBookingsController {

    private final SalonService salons;
    private final ReservationService reservations;
    private final BookingQueryService queries;

    public OwnerBookingsController(SalonService salons, ReservationService reservations, BookingQueryService queries) {
        this.salons = salons;
        this.reservations = reservations;
        this.queries = queries;
    }

    @ExceptionHandler(SalonRequiredException.class)
    String noSalon() {
        return "redirect:/owner/salon";
    }

    @GetMapping
    public String list(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String error, Model model) {
        Long salonId = salons.requireSalon(ownerId(jwt)).getId();
        model.addAttribute("b", queries.forOwner(salonId));
        model.addAttribute("error", BookingError.messageFor(error));
        return "owner/bookings";
    }

    @PostMapping("/{id}/confirm")
    public String confirm(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        Long salonId = salons.requireSalon(ownerId(jwt)).getId();
        return run(() -> reservations.confirm(salonId, id));
    }

    @PostMapping("/{id}/deny")
    public String deny(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        Long salonId = salons.requireSalon(ownerId(jwt)).getId();
        return run(() -> reservations.deny(salonId, id));
    }

    @PostMapping("/{id}/cancel")
    public String cancel(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        Long salonId = salons.requireSalon(ownerId(jwt)).getId();
        return run(() -> reservations.ownerCancel(salonId, id));
    }

    private static String run(Runnable action) {
        try {
            action.run();
            return "redirect:/owner/bookings?done";
        } catch (BookingException e) {
            return "redirect:/owner/bookings?error=" + e.getError().name();
        }
    }

    private static Long ownerId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}