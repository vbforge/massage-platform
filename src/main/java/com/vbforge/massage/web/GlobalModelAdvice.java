package com.vbforge.massage.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice(basePackages = "com.vbforge.massage.web")
public class GlobalModelAdvice {

    public record CurrentUser(String name, String role) {
        public boolean owner() { return "OWNER".equals(role); }
    }

    @ModelAttribute("me")
    public CurrentUser me(@AuthenticationPrincipal Jwt jwt) {
        return jwt == null ? null : new CurrentUser(jwt.getClaimAsString("name"), jwt.getClaimAsString("role"));
    }
}