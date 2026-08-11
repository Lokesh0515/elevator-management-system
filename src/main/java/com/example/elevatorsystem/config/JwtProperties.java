package com.example.elevatorsystem.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "elevator.security.jwt")
public class JwtProperties {

    /**
     * HMAC signing key. Must be at least 32 bytes for HS256.
     * Override this in every real environment, never ship the default.
     */
    private String secret = "change-me-this-dev-secret-must-be-at-least-32-bytes-long";

    /** Token lifetime in minutes. */
    private long expirationMinutes = 60;

    private String issuer = "elevator-management-system";

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public long getExpirationMinutes() {
        return expirationMinutes;
    }

    public void setExpirationMinutes(long expirationMinutes) {
        this.expirationMinutes = expirationMinutes;
    }

    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }
}
