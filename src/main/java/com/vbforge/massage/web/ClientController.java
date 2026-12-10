package com.vbforge.massage.web;

import com.vbforge.massage.auth.AccountService;
import com.vbforge.massage.auth.AuthCookies;
import com.vbforge.massage.catalog.SubscriptionService;
import com.vbforge.massage.reservation.BookingError;
import com.vbforge.massage.reservation.BookingException;
import com.vbforge.massage.reservation.BookingQueryService;
import com.vbforge.massage.reservation.ReservationService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/client")
public class ClientController {

    private final SubscriptionService subscriptions;
    private final BookingQueryService queries;
    private final ReservationService reservations;
    private final AccountService accounts;
    private final AuthCookies cookies;

    public ClientController(SubscriptionService subscriptions, BookingQueryService queries,
                            ReservationService reservations, AccountService accounts, AuthCookies cookies) {
        this.subscriptions = subscriptions;
        this.queries = queries;
        this.reservations = reservations;
        this.accounts = accounts;
        this.cookies = cookies;
    }

    @GetMapping("/home")
    public String home(@AuthenticationPrincipal Jwt jwt, Model model) {
        model.addAttribute("cards", subscriptions.mySalons(clientId(jwt)));
        return "client/home";
    }

    @GetMapping("/bookings")
    public String bookings(@AuthenticationPrincipal Jwt jwt,
                           @RequestParam(required = false) String error, Model model) {
        model.addAttribute("rows", queries.forClient(clientId(jwt)));
        model.addAttribute("error", BookingError.messageFor(error));
        return "client/bookings";
    }

    @PostMapping("/bookings/{id}/cancel")
    public String cancel(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        try {
            reservations.cancel(clientId(jwt), id);
            return "redirect:/client/bookings?cancelled";
        } catch (BookingException e) {
            return "redirect:/client/bookings?error=" + e.getError().name();
        }
    }

    @GetMapping("/account")
    public String account() {
        return "client/account";
    }

    @PostMapping("/account/delete")
    public String deleteAccount(@RequestParam String password, @AuthenticationPrincipal Jwt jwt,
                                HttpServletResponse response) {
        try {
            accounts.deleteClient(clientId(jwt), password);
        } catch (BadCredentialsException e) {
            return "redirect:/client/account?error";
        }
        cookies.clear(response);
        return "redirect:/?accountDeleted";
    }

    private static Long clientId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}