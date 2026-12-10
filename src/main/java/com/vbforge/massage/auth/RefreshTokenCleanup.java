package com.vbforge.massage.auth;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class RefreshTokenCleanup {

    private final RefreshTokenService tokens;

    public RefreshTokenCleanup(RefreshTokenService tokens) {
        this.tokens = tokens;
    }

    @Scheduled(cron = "0 30 3 * * *")   // every night at 03:30
    public void purge() {
        tokens.purgeExpired();
    }
}