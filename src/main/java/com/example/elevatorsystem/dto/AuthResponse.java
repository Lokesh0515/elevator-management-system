package com.example.elevatorsystem.dto;

import com.example.elevatorsystem.model.Role;
import lombok.Getter;

@Getter
public class AuthResponse {

    private final String token;
    private final String tokenType = "Bearer";
    private final String username;
    private final Role role;
    private final long expiresInMinutes;

    public AuthResponse(String token, String username, Role role, long expiresInMinutes) {
        this.token = token;
        this.username = username;
        this.role = role;
        this.expiresInMinutes = expiresInMinutes;
    }
}
