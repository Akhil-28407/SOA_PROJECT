package com.civicvote.auth.config;

import com.civicvote.auth.security.JwtAuthenticationFilter;
import com.civicvote.auth.security.RestSecurityHandlers;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Stateless JWT security for the Auth Service.
 *  - PUBLIC : POST /auth/register, POST /auth/login, POST /auth/refresh, GET /auth/validate, /actuator/health
 *  - AUTH   : GET /auth/me, /users/me/**
 *  - ADMIN  : everything else under /users/** (also enforced with @PreAuthorize)
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RestSecurityHandlers restSecurityHandlers;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          RestSecurityHandlers restSecurityHandlers) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.restSecurityHandlers = restSecurityHandlers;
    }

    /** BCrypt (adaptive, salted) password hashing, strength 12. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())                      // stateless REST API, no cookies
            .cors(cors -> cors.disable())                      // CORS is handled centrally at the API Gateway
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(restSecurityHandlers)
                .accessDeniedHandler(restSecurityHandlers))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.POST, "/auth/register", "/auth/login", "/auth/refresh",
                        "/auth/otp/request", "/auth/otp/verify").permitAll()
                .requestMatchers(HttpMethod.GET, "/auth/validate").permitAll()
                .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                .requestMatchers("/auth/me", "/users/me", "/users/me/**").authenticated()
                // owner-or-admin check is done by @PreAuthorize on the method
                .requestMatchers(HttpMethod.GET, "/users/*").authenticated()
                .requestMatchers("/users", "/users/**").hasRole("ADMIN")
                .anyRequest().authenticated())
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /** The JWT filter must run only inside the security chain, not again as a plain servlet filter. */
    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterRegistration(JwtAuthenticationFilter filter) {
        FilterRegistrationBean<JwtAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}
