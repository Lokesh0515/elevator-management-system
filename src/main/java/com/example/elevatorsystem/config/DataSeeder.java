package com.example.elevatorsystem.config;

import com.example.elevatorsystem.model.Direction;
import com.example.elevatorsystem.model.Elevator;
import com.example.elevatorsystem.model.ElevatorState;
import com.example.elevatorsystem.model.Role;
import com.example.elevatorsystem.model.User;
import com.example.elevatorsystem.repository.ElevatorRepository;
import com.example.elevatorsystem.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Dev convenience: seeds a fleet and two accounts on an empty database, so
 * the in-memory H2 restart does not mean hand-running SQL every time.
 *
 * Guarded by a property and must be off outside local development, since
 * the credentials here are public knowledge.
 */
@Component
@ConditionalOnProperty(name = "elevator.seed.enabled", havingValue = "true")
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final ElevatorRepository elevatorRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public DataSeeder(ElevatorRepository elevatorRepository,
                      UserRepository userRepository,
                      PasswordEncoder passwordEncoder) {
        this.elevatorRepository = elevatorRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        seedElevators();
        seedUsers();
    }

    private void seedElevators() {
        if (elevatorRepository.count() > 0) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();

        Elevator one = new Elevator(1, ElevatorState.IDLE, Direction.NONE, 2);
        Elevator two = new Elevator(10, ElevatorState.IDLE, Direction.NONE, 2);
        Elevator three = new Elevator(7, ElevatorState.MAINTENANCE, Direction.NONE, 2);

        List.of(one, two, three).forEach(e -> e.setLastMaintenance(now));
        elevatorRepository.saveAll(List.of(one, two, three));

        log.info("Seeded 3 elevators (2 in service, 1 under maintenance)");
    }

    private void seedUsers() {
        if (userRepository.count() > 0) {
            return;
        }
        userRepository.save(new User("admin", passwordEncoder.encode("admin12345"), Role.ADMIN));
        userRepository.save(new User("passenger", passwordEncoder.encode("passenger123"), Role.PASSENGER));

        log.warn("Seeded dev accounts admin/admin12345 and passenger/passenger123 - disable elevator.seed.enabled outside local dev");
    }
}
