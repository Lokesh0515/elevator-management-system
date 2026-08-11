package com.example.elevatorsystem.service;

import com.example.elevatorsystem.dto.AuthResponse;
import com.example.elevatorsystem.dto.LoginRequest;
import com.example.elevatorsystem.dto.RegisterRequest;
import com.example.elevatorsystem.exception.InvalidRequestException;
import com.example.elevatorsystem.model.Role;
import com.example.elevatorsystem.model.User;
import com.example.elevatorsystem.repository.UserRepository;
import com.example.elevatorsystem.security.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager,
                       JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest dto, boolean allowRoleChoice) {
        if (userRepository.existsByUsername(dto.getUsername())) {
            throw new InvalidRequestException("Username " + dto.getUsername() + " is already taken");
        }

        // Self-service signup can only ever create a PASSENGER. Letting the
        // request body pick ADMIN would make the whole role system decorative.
        Role role = (allowRoleChoice && dto.getRole() != null) ? dto.getRole() : Role.PASSENGER;

        User user = new User(dto.getUsername(), passwordEncoder.encode(dto.getPassword()), role);
        User saved = userRepository.save(user);

        log.info("Registered user {} with role {}", saved.getUsername(), saved.getRole());
        return new AuthResponse(jwtService.generateToken(saved), saved.getUsername(),
                saved.getRole(), jwtService.getExpirationMinutes());
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest dto) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(dto.getUsername(), dto.getPassword()));
        } catch (AuthenticationException ex) {
            // Deliberately vague: distinguishing "no such user" from "wrong
            // password" hands an attacker a username oracle.
            throw new BadCredentialsException("Invalid username or password");
        }

        User user = userRepository.findByUsername(dto.getUsername())
                .orElseThrow(() -> new BadCredentialsException("Invalid username or password"));

        return new AuthResponse(jwtService.generateToken(user), user.getUsername(),
                user.getRole(), jwtService.getExpirationMinutes());
    }
}
