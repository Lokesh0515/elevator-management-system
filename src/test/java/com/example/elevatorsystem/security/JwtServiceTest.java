package com.example.elevatorsystem.security;

import com.example.elevatorsystem.config.JwtProperties;
import com.example.elevatorsystem.model.Role;
import com.example.elevatorsystem.model.User;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("JwtService")
class JwtServiceTest {

    private static final String SECRET = "test-secret-key-that-is-long-enough-for-hs256";

    private JwtService jwtService;
    private User admin;

    @BeforeEach
    void setUp() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(SECRET);
        properties.setExpirationMinutes(60);
        jwtService = new JwtService(properties);

        admin = new User("admin", "irrelevant-hash", Role.ADMIN);
        admin.setId(1L);
    }

    @Test
    @DisplayName("round trips the username and role")
    void generatesAndParsesToken() {
        String token = jwtService.generateToken(admin);

        Optional<Claims> claims = jwtService.parse(token);

        assertThat(claims).isPresent();
        assertThat(claims.get().getSubject()).isEqualTo("admin");
        assertThat(jwtService.extractRole(claims.get())).isEqualTo(Role.ADMIN);
    }

    @Test
    @DisplayName("rejects a token signed with a different key")
    void rejectsForeignSignature() {
        JwtProperties other = new JwtProperties();
        other.setSecret("a-completely-different-secret-key-of-good-length");
        String foreignToken = new JwtService(other).generateToken(admin);

        assertThat(jwtService.parse(foreignToken)).isEmpty();
    }

    @Test
    @DisplayName("rejects a tampered payload")
    void rejectsTamperedToken() {
        String token = jwtService.generateToken(admin);

        assertThat(jwtService.parse(token + "x")).isEmpty();
        assertThat(jwtService.parse("not-a-jwt-at-all")).isEmpty();
        assertThat(jwtService.parse("")).isEmpty();
    }

    @Test
    @DisplayName("rejects an already expired token")
    void rejectsExpiredToken() {
        JwtProperties shortLived = new JwtProperties();
        shortLived.setSecret(SECRET);
        shortLived.setExpirationMinutes(-1);

        String expired = new JwtService(shortLived).generateToken(admin);

        assertThat(jwtService.parse(expired)).isEmpty();
    }

    @Test
    @DisplayName("refuses to start with a key too short for HS256")
    void rejectsWeakSecret() {
        JwtProperties weak = new JwtProperties();
        weak.setSecret("too-short");

        assertThatThrownBy(() -> new JwtService(weak))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32 bytes");
    }
}
