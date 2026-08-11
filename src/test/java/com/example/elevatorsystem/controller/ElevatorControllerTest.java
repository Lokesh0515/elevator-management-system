package com.example.elevatorsystem.controller;

import com.example.elevatorsystem.config.JwtProperties;
import com.example.elevatorsystem.config.RateLimitProperties;
import com.example.elevatorsystem.dto.ElevatorCallResponse;
import com.example.elevatorsystem.dto.PageResponse;
import com.example.elevatorsystem.kafka.SimulationProducer;
import com.example.elevatorsystem.model.Direction;
import com.example.elevatorsystem.model.ElevatorRequest;
import com.example.elevatorsystem.model.Role;
import com.example.elevatorsystem.model.User;
import com.example.elevatorsystem.security.*;
import com.example.elevatorsystem.service.ElevatorService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Web layer only: the service is mocked, but the real security filter chain
 * is imported so the role rules are genuinely exercised.
 *
 * Authentication uses real signed tokens rather than @WithMockUser. The chain
 * is STATELESS, which installs a NullSecurityContextRepository, so a context
 * planted by @WithMockUser is discarded before the request is authorized.
 * Sending a bearer token also covers JwtAuthenticationFilter itself.
 */
@WebMvcTest(ElevatorController.class)
@Import({SecurityConfig.class,
        JwtAuthenticationFilter.class, JwtService.class, JwtProperties.class,
        RateLimitFilter.class, RateLimitProperties.class,
        SecurityErrorHandlers.JwtAuthenticationEntryPoint.class,
        SecurityErrorHandlers.JwtAccessDeniedHandler.class})
@TestPropertySource(properties = {
        "elevator.security.rate-limit.enabled=false",
        "elevator.security.jwt.secret=test-secret-key-that-is-long-enough-for-hs256"
})
@DisplayName("ElevatorController web layer")
class ElevatorControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private ElevatorService elevatorService;

    @MockitoBean
    private SimulationProducer simulationProducer;

    private String bearer(Role role) {
        User user = new User(role.name().toLowerCase() + "-tester", "irrelevant-hash", role);
        user.setId(1L);
        return "Bearer " + jwtService.generateToken(user);
    }

    private ElevatorCallResponse sampleResponse() {
        ElevatorRequest request = new ElevatorRequest(3, 8, Direction.UP, LocalDateTime.now());
        request.setId(1L);
        return ElevatorCallResponse.from(request);
    }

    @Test
    void tokenRoundTripsInsideTheSlice() {
        String token = bearer(Role.PASSENGER).substring(7);
        assertThat(jwtService.parse(token)).isPresent();
    }
    // ---------------- authentication ----------------

    @Test
    @DisplayName("no token is 401, not 403")
    void rejectsAnonymousRequests() throws Exception {
        mockMvc.perform(get("/api/elevators/status"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("a garbage token is 401")
    void rejectsMalformedToken() throws Exception {
        mockMvc.perform(get("/api/elevators/status")
                        .header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized());
    }

    // ---------------- passenger role ----------------

    @Test
    @DisplayName("a passenger may call an elevator")
    void passengerCanRequestElevator() throws Exception {
        when(elevatorService.handleCall(any())).thenReturn(sampleResponse());

        mockMvc.perform(post("/api/elevators/request")
                        .header("Authorization", bearer(Role.PASSENGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestFloor\":3,\"destinationFloor\":8}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.requestFloor").value(3))
                .andExpect(jsonPath("$.direction").value("UP"));
    }

    @Test
    @DisplayName("a passenger may see fleet status")
    void passengerCanReadStatus() throws Exception {
        when(elevatorService.getFleetStatus()).thenReturn(List.of());

        mockMvc.perform(get("/api/elevators/status")
                        .header("Authorization", bearer(Role.PASSENGER)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("a passenger may not run the simulation")
    void passengerCannotSimulate() throws Exception {
        mockMvc.perform(post("/api/elevators/simulate")
                        .header("Authorization", bearer(Role.PASSENGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"steps\":5}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("a passenger may not read the logs")
    void passengerCannotReadLogs() throws Exception {
        mockMvc.perform(get("/api/elevators/logs")
                        .header("Authorization", bearer(Role.PASSENGER)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("a passenger may not override assignment")
    void passengerCannotAssignManually() throws Exception {
        mockMvc.perform(put("/api/elevators/1/assign")
                        .header("Authorization", bearer(Role.PASSENGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":1}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("a passenger may not repair an elevator")
    void passengerCannotRepair() throws Exception {
        mockMvc.perform(put("/api/elevators/1/repair")
                        .header("Authorization", bearer(Role.PASSENGER)))
                .andExpect(status().isForbidden());
    }

    // ---------------- admin role ----------------

    @Test
    @DisplayName("an admin may read the logs")
    void adminCanReadLogs() throws Exception {
        when(elevatorService.getLogs(0, 10, null, null, "requestTime", "desc"))
                .thenReturn(new PageResponse<>(List.of(), 0, 10, 0, 0, true, true));

        mockMvc.perform(get("/api/elevators/logs")
                        .header("Authorization", bearer(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @DisplayName("an admin may repair an elevator")
    void adminCanRepair() throws Exception {
        when(elevatorService.repair(1L)).thenReturn(
                new com.example.elevatorsystem.dto.RepairResponse(
                        1L,
                        com.example.elevatorsystem.model.ElevatorState.MAINTENANCE,
                        com.example.elevatorsystem.model.ElevatorState.IDLE,
                        2, LocalDateTime.now(), "Elevator returned to service"));

        mockMvc.perform(put("/api/elevators/1/repair")
                        .header("Authorization", bearer(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requeuedRequests").value(2))
                .andExpect(jsonPath("$.currentState").value("IDLE"));
    }

    // ---------------- validation ----------------

    @Test
    @DisplayName("a missing destination floor is a 400 with a field message")
    void rejectsMissingDestinationFloor() throws Exception {
        mockMvc.perform(post("/api/elevators/request")
                        .header("Authorization", bearer(Role.PASSENGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestFloor\":3}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messages").isArray());
    }

    @Test
    @DisplayName("an empty body reports both missing fields")
    void rejectsEmptyBody() throws Exception {
        mockMvc.perform(post("/api/elevators/request")
                        .header("Authorization", bearer(Role.PASSENGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messages.length()").value(2));
    }
}