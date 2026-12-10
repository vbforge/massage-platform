package com.vbforge.massage.auth;

import com.vbforge.massage.auth.AuthDtos.AuthTokens;
import com.vbforge.massage.auth.AuthDtos.RegisterRequest;
import com.vbforge.massage.auth.AuthExceptions.EmailAlreadyUsedException;
import com.vbforge.massage.auth.AuthExceptions.InvalidRefreshTokenException;
import com.vbforge.massage.auth.AuthExceptions.TooManyAttemptsException;
import com.vbforge.massage.salon.Salon;
import com.vbforge.massage.salon.SalonRepository;
import com.vbforge.massage.user.Role;
import com.vbforge.massage.user.User;
import com.vbforge.massage.user.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final RefreshTokenService refreshTokens;
    private final AuthProperties props;
    private final SalonRepository salons;
    private final LoginThrottle throttle;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt,
                       RefreshTokenService refreshTokens, AuthProperties props,
                       SalonRepository salons, LoginThrottle throttle) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.refreshTokens = refreshTokens;
        this.props = props;
        this.salons = salons;
        this.throttle = throttle;
    }

    @Transactional
    public User register(RegisterRequest r) {
        boolean owner = r.role() == Role.OWNER;
        if (owner && (isBlank(r.salonName()) || isBlank(r.city()))) {
            throw new IllegalArgumentException("Salon name and city are required for salon owners");
        }
        String email = normalize(r.email());
        if (users.existsByEmail(email)) {
            throw new EmailAlreadyUsedException();
        }
        String phone = isBlank(r.phone()) ? null : r.phone().trim();
        User user;
        try {
            user = users.saveAndFlush(new User(email, encoder.encode(r.password()),
                    r.fullName().trim(), phone, r.role()));
        } catch (DataIntegrityViolationException e) {   // two registrations at the same moment
            throw new EmailAlreadyUsedException();
        }
        if (owner) {
            salons.save(new Salon(user.getId(), r.salonName().trim(), r.city().trim(), phone));
        }
        return user;
    }

    @Transactional
    public AuthTokens login(String email, String password, String clientIp) {
        String key = clientIp + "|" + normalize(email);
        if (throttle.isBlocked(key)) {
            throw new TooManyAttemptsException();
        }
        Optional<User> user = users.findByEmail(normalize(email))
                .filter(u -> encoder.matches(password, u.getPasswordHash()));
        if (user.isEmpty()) {
            throttle.failure(key);   // unknown emails count too, so nothing is revealed
            throw new BadCredentialsException("Invalid email or password");
        }
        throttle.success(key);
        return tokensFor(user.get(), refreshTokens.issue(user.get().getId()));
    }

    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public AuthTokens refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new InvalidRefreshTokenException();
        }
        var rotated = refreshTokens.rotate(rawRefreshToken);
        User user = users.findById(rotated.userId()).orElseThrow(InvalidRefreshTokenException::new);
        return tokensFor(user, rotated.newToken());
    }

    public void logout(String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            refreshTokens.revoke(rawRefreshToken);
        }
    }

    private AuthTokens tokensFor(User user, String refreshToken) {
        return new AuthTokens(jwt.createAccessToken(user), refreshToken,
                props.accessTtl().toSeconds(), user.getRole());
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}