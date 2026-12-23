package com.mori.auth;

import com.mori.config.AppProperties;
import com.mori.user.User;
import com.mori.user.UserRepository;
import com.mori.user.UserRole;
import com.mori.user.UserStatus;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Creates the first SUPER_ADMIN from environment configuration if that email does not exist yet. */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final AppProperties.BootstrapAdmin cfg;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    public AdminBootstrap(AppProperties props, UserRepository users, PasswordEncoder passwordEncoder) {
        this.cfg = props.bootstrapAdmin();
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (cfg == null || cfg.email() == null || cfg.email().isBlank()
                || cfg.password() == null || cfg.password().isBlank()) {
            return;
        }
        String email = cfg.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            return;
        }
        User admin = new User();
        admin.setEmail(email);
        admin.setPasswordHash(passwordEncoder.encode(cfg.password()));
        admin.setFullName(cfg.fullName());
        admin.setRole(UserRole.SUPER_ADMIN);
        admin.setStatus(UserStatus.ACTIVE);
        admin.setTermsAcceptedAt(Instant.now());
        users.save(admin);
        log.info("Bootstrap SUPER_ADMIN created for {}", email);
    }
}
