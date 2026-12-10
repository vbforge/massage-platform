package com.vbforge.massage.auth;

import com.vbforge.massage.common.NotFoundException;
import com.vbforge.massage.user.Role;
import com.vbforge.massage.user.User;
import com.vbforge.massage.user.UserRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final UserRepository users;
    private final PasswordEncoder encoder;

    public AccountService(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    /**
     * A client deletes THEIR OWN account. The database cascades to subscriptions,
     * reservations and refresh tokens. Owners cannot use this, and nobody can delete somebody else.
     */
    @Transactional
    public void deleteClient(Long clientId, String password) {
        User user = users.findById(clientId).orElseThrow(NotFoundException::new);
        if (user.getRole() != Role.CLIENT) {
            throw new NotFoundException();
        }
        if (password == null || !encoder.matches(password, user.getPasswordHash())) {
            throw new BadCredentialsException("Wrong password");
        }
        users.delete(user);
    }
}