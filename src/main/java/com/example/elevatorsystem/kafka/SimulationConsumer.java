package com.example.elevatorsystem.kafka;

import com.example.elevatorsystem.dto.SimulationRequest;
import com.example.elevatorsystem.dto.SimulationResponse;
import com.example.elevatorsystem.service.ElevatorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "elevator.simulation.async", havingValue = "true")
public class SimulationConsumer {

    private static final Logger log = LoggerFactory.getLogger(SimulationConsumer.class);

    private final ElevatorService elevatorService;

    public SimulationConsumer(ElevatorService elevatorService) {
        this.elevatorService = elevatorService;
    }

    @KafkaListener(topics = SimulationTopics.SIMULATION_COMMANDS, groupId = "elevator-simulation")
    public void onSimulationCommand(String payload) {
        int steps;
        try {
            steps = Integer.parseInt(payload.trim());
        } catch (NumberFormatException ex) {
            log.error("Discarding malformed simulation command: {}", payload);
            return;
        }

        try {
            SimulationResponse result = elevatorService.simulate(new SimulationRequest(steps));
            log.info("Async simulation ran {} step(s), {} event(s) produced",
                    result.getStepsRun(), result.getEvents().size());
        } catch (Exception ex) {
            log.error("Async simulation failed for {} step(s)", steps, ex);
        }
    }
}
