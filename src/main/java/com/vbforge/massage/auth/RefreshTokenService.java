package com.vbforge.massage.auth;

import com.vbforge.massage.auth.AuthExceptions.InvalidRefreshTokenException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class RefreshTokenService {

    public record Rotated(Long userId, String newToken) {}

    private final RefreshTokenRepository repo;
    private final AuthProperties props;
    private final SecureRandom random = new SecureRandom();

    public RefreshTokenService(RefreshTokenRepository repo, AuthProperties props) {
        this.repo = repo;
        this.props = props;
    }

    /** Creates a new refresh token and returns the raw value (only its hash is stored). */
    @Transactional
    public String issue(Long userId) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        repo.save(new RefreshToken(userId, hash(raw), LocalDateTime.now().plus(props.refreshTtl())));
        return raw;
    }

    /** One-time use: the old token is revoked and a new one is issued. Reuse revokes everything. */
    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public Rotated rotate(String raw) {
        RefreshToken token = repo.findByTokenHash(hash(raw)).orElseThrow(InvalidRefreshTokenException::new);
        if (token.isRevoked()) {
            repo.revokeAllForUser(token.getUserId());   // stolen or replayed token
            throw new InvalidRefreshTokenException();
        }
        if (token.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new InvalidRefreshTokenException();
        }
        token.revoke();
        return new Rotated(token.getUserId(), issue(token.getUserId()));
    }

    @Transactional
    public void revoke(String raw) {
        repo.findByTokenHash(hash(raw)).ifPresent(RefreshToken::revoke);
    }

    @Transactional
    public int purgeExpired() {
        return repo.deleteExpired(LocalDateTime.now());
    }

    private static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}