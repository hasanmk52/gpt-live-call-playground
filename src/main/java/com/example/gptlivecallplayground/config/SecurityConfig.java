package com.example.gptlivecallplayground.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

import java.util.UUID;

/**
 * Optional shared HTTP Basic login for the whole app (off by default; enable with {@code APP_AUTH_ENABLED=true}),
 * useful when the PoC is put behind a public tunnel for a short team test.
 *
 * <p>CSRF protection stays on for the Thymeleaf forms (they carry the token automatically). The {@code /api/**} endpoints
 * are called with {@code fetch}/{@code EventSource}/{@code sendBeacon} from the playground and exchange JSON only, so they
 * are exempt.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {
    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            @Value("${app.security.enabled:false}") boolean enabled) throws Exception {
        if (enabled) {
            // /mock/** is the demo billing API the app calls itself without the Basic login; it checks its own Bearer token
            http.authorizeHttpRequests(requests -> requests.requestMatchers("/mock/**").permitAll().anyRequest().authenticated())
                    .httpBasic(Customizer.withDefaults());
        } else {
            http.authorizeHttpRequests(requests -> requests.anyRequest().permitAll());
        }
        http.csrf(csrf -> csrf.ignoringRequestMatchers("/api/**"));
        return http.build();
    }

    @Bean
    UserDetailsService users(@Value("${app.security.enabled:false}") boolean enabled,
                             @Value("${app.security.username:demo}") String username,
                             @Value("${app.security.password:}") String password) {
        String effective = password;
        if (!enabled) {
            log.info("Login is OFF (anyone who can reach this app can use it). Set APP_AUTH_ENABLED=true to require a login.");
            effective = UUID.randomUUID().toString();   // placeholder user so Boot does not generate its own password
        } else if (effective == null || effective.isBlank()) {
            effective = UUID.randomUUID().toString();
            log.warn("APP_PASSWORD is not set. Generated login for this run: username='{}' password='{}'", username, effective);
        } else {
            log.info("Basic auth enabled for user '{}'", username);
        }
        String encoded = PasswordEncoderFactories.createDelegatingPasswordEncoder().encode(effective);
        return new InMemoryUserDetailsManager(User.withUsername(username).password(encoded).roles("USER").build());
    }
}
