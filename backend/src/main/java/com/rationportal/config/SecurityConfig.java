package com.rationportal.config;

import com.rationportal.security.JwtAuthenticationFilter;
import com.rationportal.security.ApiRateLimitFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.ArrayList;
import java.util.List;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final String allowedOrigins;

    public SecurityConfig(
            @Lazy JwtAuthenticationFilter jwtAuthenticationFilter,
            @Value("${app.cors.allowed-origins:http://localhost:5500,http://127.0.0.1:5500,https://ration-portal-frontend.onrender.com}") String allowedOrigins) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.allowedOrigins = allowedOrigins;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            @Value("${app.rate-limit.api-per-minute:600}") int requestsPerMinute,
            @Value("${app.rate-limit.sensitive-per-minute:30}") int sensitiveRequestsPerMinute) throws Exception {
        http
                // This chain accepts explicitly supplied bearer credentials.
                .csrf(csrf -> csrf.disable())
                .cors(cors -> {})
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'; base-uri 'none'"))
                        .frameOptions(frame -> frame.deny())
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.NO_REFERRER)))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) -> response.setStatus(401))
                        .accessDeniedHandler((request, response, exception) -> response.setStatus(403)))
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(org.springframework.http.HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/", "/api/health", "/error").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/check-email", "/api/auth/register",
                                "/api/auth/login", "/api/auth/forgot-password", "/api/auth/reset-password").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/fair-price-shops/**").permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/fps-dealer-applications/register").permitAll()
                        .requestMatchers("/api/fps-dealer-applications/**").hasRole("ADMIN")
                        .requestMatchers("/api/fps-dealer/**").hasRole("FPS_DEALER")
                        .requestMatchers("/api/fps-distribution/**").hasRole("FPS_DEALER")
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/ration-cards/verify/**").permitAll()
                        .requestMatchers("/api/ration-cards/admin/**").hasRole("ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/ration-cards").hasRole("ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/ration-cards/**").hasAnyRole("CITIZEN", "ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/family-members/**").hasAnyRole("CITIZEN", "ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/family-members/**").hasRole("ADMIN")
                        .requestMatchers("/api/applications/**").hasAnyRole("CITIZEN", "ADMIN")
                        .requestMatchers("/api/import/**").hasRole("ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/distribution-logs/**").hasRole("ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/distribution-logs/**").hasAnyRole("CITIZEN", "ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/grievances").hasAnyRole("CITIZEN", "ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/grievances/{number}").hasAnyRole("CITIZEN", "ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.PUT, "/api/grievances/*/status").hasRole("ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/grievances").hasAnyRole("CITIZEN", "ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/transparency/summary").permitAll()
                        .requestMatchers("/api/dashboard/**").hasAnyRole("CITIZEN", "ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.PUT, "/api/onorc/portability/*/status").hasRole("ADMIN")
                        .requestMatchers("/api/onorc/**").hasAnyRole("CITIZEN", "ADMIN")
                        .requestMatchers("/api/citizen/**").hasRole("CITIZEN")
                        .anyRequest().denyAll())
                .addFilterAfter(new ApiRateLimitFilter(requestsPerMinute, sensitiveRequestsPerMinute), CorsFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins = new ArrayList<>();
        String configuredOrigins = allowedOrigins == null ? "" : allowedOrigins;
        String[] originValues = configuredOrigins.split(",");
        for (String origin : originValues) {
            if (origin == null) {
                continue;
            }
            String trimmedOrigin = origin.trim();
            if (!trimmedOrigin.isBlank() && !trimmedOrigin.contains("*")) {
                origins.add(trimmedOrigin);
            }
        }
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "Origin", "X-Requested-With"));
        configuration.setExposedHeaders(List.of("Location"));
        configuration.setAllowCredentials(false);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
