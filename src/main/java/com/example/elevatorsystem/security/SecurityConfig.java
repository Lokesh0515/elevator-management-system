package com.example.elevatorsystem.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Filter chain and authorization rules only.
 *
 * Authentication beans that need a UserDetailsService live in
 * AuthenticationBeansConfig, so that @WebMvcTest can import this class and
 * exercise the real rules without dragging in the persistence layer.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RateLimitFilter rateLimitFilter;
    private final SecurityErrorHandlers.JwtAuthenticationEntryPoint entryPoint;
    private final SecurityErrorHandlers.JwtAccessDeniedHandler accessDeniedHandler;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          RateLimitFilter rateLimitFilter,
                          SecurityErrorHandlers.JwtAuthenticationEntryPoint entryPoint,
                          SecurityErrorHandlers.JwtAccessDeniedHandler accessDeniedHandler) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.rateLimitFilter = rateLimitFilter;
        this.entryPoint = entryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                // Security 7 enables CSRF for API endpoints by default. This API is
                // stateless and token-authenticated, so it must be disabled explicitly.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/login", "/api/auth/register").permitAll()
                        .requestMatchers("/h2-console/**").permitAll()

                        .requestMatchers(HttpMethod.POST, "/api/auth/users").hasRole("ADMIN")

                        .requestMatchers(HttpMethod.PUT, "/api/elevators/*/assign").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/elevators/*/repair").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/elevators/simulate").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/elevators/logs").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/elevators/optimize").hasRole("ADMIN")

                        .requestMatchers(HttpMethod.POST, "/api/elevators/request")
                        .hasAnyRole("PASSENGER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/elevators/status")
                        .hasAnyRole("PASSENGER", "ADMIN")

                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                // H2 console renders in a frame, which the default headers block.
                .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(rateLimitFilter, JwtAuthenticationFilter.class)
                .build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}