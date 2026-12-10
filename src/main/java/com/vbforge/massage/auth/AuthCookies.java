package com.vbforge.massage.auth;

import com.vbforge.massage.auth.AuthDtos.AuthTokens;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class AuthCookies {

    public static final String ACCESS = "access_token";
    public static final String REFRESH = "refresh_token";

    private final AuthProperties props;

    public AuthCookies(AuthProperties props) {
        this.props = props;
    }

    public void add(HttpServletResponse res, AuthTokens t) {
        res.addHeader(HttpHeaders.SET_COOKIE, build(ACCESS, t.accessToken(), props.accessTtl()).toString());
        res.addHeader(HttpHeaders.SET_COOKIE, build(REFRESH, t.refreshToken(), props.refreshTtl()).toString());
    }

    public void clear(HttpServletResponse res) {
        res.addHeader(HttpHeaders.SET_COOKIE, build(ACCESS, "", Duration.ZERO).toString());
        res.addHeader(HttpHeaders.SET_COOKIE, build(REFRESH, "", Duration.ZERO).toString());
    }

    private ResponseCookie build(String name, String value, Duration maxAge) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(props.cookieSecure())
                .sameSite("Lax")
                .path("/")
                .maxAge(maxAge)
                .build();
    }
}