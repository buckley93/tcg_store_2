package com.tcgstore.config;

import com.tcgstore.model.Role;
import com.tcgstore.model.User;
import com.tcgstore.repository.UserRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the first admin account from ADMIN_EMAIL / ADMIN_PASSWORD if it doesn't exist yet. */
@Component
public class AdminBootstrap implements ApplicationRunner {
    private final AppProperties props;
    private final UserRepository users;
    private final PasswordEncoder encoder;

    public AdminBootstrap(AppProperties props, UserRepository users, PasswordEncoder encoder) {
        this.props = props; this.users = users; this.encoder = encoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        String email = props.adminEmail();
        if (email == null || email.isBlank() || props.adminPassword() == null || props.adminPassword().isBlank()) return;
        if (users.existsByEmailIgnoreCase(email)) return;
        User u = new User();
        u.setEmail(email.toLowerCase());
        u.setPasswordHash(encoder.encode(props.adminPassword()));
        u.setFirstName("Store");
        u.setLastName("Admin");
        u.setRole(Role.ADMIN);
        u.setEmailVerified(true);
        users.save(u);
    }
}
