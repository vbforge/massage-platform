package com.vbforge.massage.web;

import com.vbforge.massage.auth.AuthCookies;
import com.vbforge.massage.auth.AuthDtos.AuthTokens;
import com.vbforge.massage.auth.AuthDtos.RegisterRequest;
import com.vbforge.massage.auth.AuthExceptions.EmailAlreadyUsedException;
import com.vbforge.massage.auth.AuthExceptions.InvalidRefreshTokenException;
import com.vbforge.massage.auth.AuthExceptions.TooManyAttemptsException;
import com.vbforge.massage.auth.AuthService;
import com.vbforge.massage.user.Role;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Controller
public class AuthPageController {

    private final AuthService auth;
    private final AuthCookies cookies;

    public AuthPageController(AuthService auth, AuthCookies cookies) {
        this.auth = auth;
        this.cookies = cookies;
    }

    @GetMapping("/login")
    public String loginForm() {
        return "login";
    }

    @PostMapping("/login")
    public String login(@RequestParam String email, @RequestParam String password,
                        HttpServletRequest request, HttpServletResponse response, Model model) {
        try {
            AuthTokens tokens = auth.login(email, password, request.getRemoteAddr());
            cookies.add(response, tokens);
            return "redirect:" + homeFor(tokens.role());
        } catch (BadCredentialsException e) {
            model.addAttribute("error", "Invalid email or password");
        } catch (TooManyAttemptsException e) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            model.addAttribute("error", e.getMessage());
        }
        model.addAttribute("email", email);
        return "login";
    }

    @GetMapping("/register")
    public String registerForm(Model model) {
        model.addAttribute("form", new RegisterRequest(null, null, null, null, Role.CLIENT, null, null));
        return "register";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("form") RegisterRequest form, BindingResult br,
                           HttpServletRequest request, HttpServletResponse response, Model model) {
        Map<String, String> errors = FormErrors.of(br);
        if (form.role() == Role.OWNER) {
            if (form.salonName() == null || form.salonName().isBlank()) errors.put("salonName", "Salon name is required");
            if (form.city() == null || form.city().isBlank()) errors.put("city", "City is required");
        }
        if (errors.isEmpty()) {
            try {
                auth.register(form);
                AuthTokens tokens = auth.login(form.email(), form.password(), request.getRemoteAddr());
                cookies.add(response, tokens);
                return "redirect:" + homeFor(tokens.role());
            } catch (EmailAlreadyUsedException e) {
                errors.put("email", "This email is already registered");
            }
        }
        model.addAttribute("errors", errors);
        return "register";
    }

    @PostMapping("/logout")
    public String logout(@CookieValue(name = AuthCookies.REFRESH, required = false) String refresh,
                         HttpServletResponse response) {
        auth.logout(refresh);
        cookies.clear(response);
        return "redirect:/";
    }

    /** Silent refresh: the security entry point sends the browser here when the access token is gone. */
    @GetMapping("/session/refresh")
    public String refresh(@RequestParam(defaultValue = "/") String next,
                          @CookieValue(name = AuthCookies.REFRESH, required = false) String refresh,
                          HttpServletResponse response) {
        try {
            cookies.add(response, auth.refresh(refresh));
            return "redirect:" + safe(next);
        } catch (InvalidRefreshTokenException e) {
            cookies.clear(response);
            return "redirect:/login";
        }
    }

    private static String homeFor(Role role) {
        return role == Role.OWNER ? "/owner/dashboard" : "/client/home";
    }

    /** Only local paths, never an external redirect. */
    private static String safe(String next) {
        boolean local = next.startsWith("/") && !next.startsWith("//") && !next.contains("\\");
        return local ? next : "/";
    }
}