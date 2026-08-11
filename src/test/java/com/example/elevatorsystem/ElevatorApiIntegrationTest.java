package com.example.elevatorsystem;

import com.example.elevatorsystem.model.*;
import com.example.elevatorsystem.repository.ElevatorRepository;
import com.example.elevatorsystem.repository.ElevatorRequestRepository;
import com.example.elevatorsystem.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full stack: real security chain, real service, real database.
 * Seeding is off so the test owns its own fixtures.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "elevator.seed.enabled=false",
        "elevator.security.rate-limit.enabled=false",
        "spring.cache.type=none",
        "elevator.simulation.async=false"
})
@DisplayName("Elevator API end to end")
class ElevatorApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ElevatorRepository elevatorRepository;

    @Autowired
    private ElevatorRequestRepository requestRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        requestRepository.deleteAll();
        elevatorRepository.deleteAll();
        userRepository.deleteAll();

        userRepository.save(new User("test-admin", passwordEncoder.encode("admin12345"), Role.ADMIN));
        userRepository.save(new User("test-rider", passwordEncoder.encode("rider12345"), Role.PASSENGER));

        elevatorRepository.save(new Elevator(1, ElevatorState.IDLE, Direction.NONE, 2));
        elevatorRepository.save(new Elevator(10, ElevatorState.IDLE, Direction.NONE, 2));
    }

    private String tokenFor(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"username\":\"%s\",\"password\":\"%s\"}", username, password)))
                .andExpect(status().isOk())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        int start = body.indexOf("\"token\":\"") + 9;
        int end = body.indexOf('"', start);
        return body.substring(start, end);
    }

    @Test
    @DisplayName("login returns a usable token")
    void loginIssuesWorkingToken() throws Exception {
        String token = tokenFor("test-rider", "rider12345");
        assertThat(token).isNotBlank();

        mockMvc.perform(get("/api/elevators/status").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @DisplayName("bad credentials do not reveal whether the user exists")
    void rejectsBadCredentials() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"test-rider\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"ghost\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("a tampered token is rejected")
    void rejectsTamperedToken() throws Exception {
        String token = tokenFor("test-rider", "rider12345");

        mockMvc.perform(get("/api/elevators/status")
                        .header("Authorization", "Bearer " + token + "tampered"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("self-service signup cannot mint an admin")
    void registrationCannotEscalateToAdmin() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"sneaky\",\"password\":\"password123\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("PASSENGER"));
    }

    @Test
    @DisplayName("a passenger call is dispatched to the nearest car")
    void passengerCallGetsAssigned() throws Exception {
        String token = tokenFor("test-rider", "rider12345");

        mockMvc.perform(post("/api/elevators/request")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestFloor\":3,\"destinationFloor\":8}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.direction").value("UP"));

        assertThat(requestRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("a passenger token is refused on admin endpoints")
    void passengerBlockedFromAdminEndpoints() throws Exception {
        String token = tokenFor("test-rider", "rider12345");

        mockMvc.perform(get("/api/elevators/optimize").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("an admin can drive a call all the way to completion")
    void adminCanSimulateToCompletion() throws Exception {
        String riderToken = tokenFor("test-rider", "rider12345");
        String adminToken = tokenFor("test-admin", "admin12345");

        mockMvc.perform(post("/api/elevators/request")
                        .header("Authorization", "Bearer " + riderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestFloor\":2,\"destinationFloor\":4}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/elevators/simulate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"steps\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completedRequests").value(1));

        mockMvc.perform(get("/api/elevators/logs?status=COMPLETED")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].durationSeconds").isNotEmpty());
    }

    @Test
    @DisplayName("an unknown sort field is rejected rather than passed through")
    void rejectsUnknownSortField() throws Exception {
        String adminToken = tokenFor("test-admin", "admin12345");

        mockMvc.perform(get("/api/elevators/logs?sortBy=dropTable")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
    }
}
