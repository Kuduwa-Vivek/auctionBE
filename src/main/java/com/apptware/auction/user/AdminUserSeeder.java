package com.apptware.auction.user;

import com.apptware.auction.config.AppProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
public class AdminUserSeeder implements ApplicationRunner {

    private final AppProperties properties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Environment environment;

    public AdminUserSeeder(AppProperties properties,
                           UserRepository userRepository,
                           PasswordEncoder passwordEncoder,
                           Environment environment) {
        this.properties = properties;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.environment = environment;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (environment.matchesProfiles("prod")) {
            boolean defaultPassword = "Admin@12345".equals(properties.getAdmin().getPassword());
            boolean defaultSecret = properties.getJwt().getSecret() != null && properties.getJwt().getSecret().contains("dev-only");
            if (defaultPassword || defaultSecret) {
                throw new IllegalStateException("Refusing to start in production with development admin password or JWT secret");
            }
        }
        if (!properties.getAdmin().isSeedEnabled() || userRepository.existsByRole(Role.ADMIN)) {
            return;
        }
        AuthService.validatePassword(properties.getAdmin().getPassword());
        User admin = new User();
        admin.setFullName(properties.getAdmin().getFullName());
        admin.setEmail(AuthService.normalize(properties.getAdmin().getEmail()));
        admin.setPasswordHash(passwordEncoder.encode(properties.getAdmin().getPassword()));
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        userRepository.save(admin);
        log.info("Seeded initial admin user id={}", admin.getId());
    }
}
