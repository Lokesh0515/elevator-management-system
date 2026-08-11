package com.example.elevatorsystem.kafka;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Publishes simulation commands. Payload is a plain string holding the step
 * count: no JSON serializer needed, which keeps this independent of the
 * Jackson 2 to 3 change in Boot 4.
 */
@Component
@ConditionalOnProperty(name = "elevator.simulation.async", havingValue = "true")
public class SimulationProducer {

    private static final Logger log = LoggerFactory.getLogger(SimulationProducer.class);

    private final KafkaTemplate<String, String> kafkaTemplate;

    public SimulationProducer(KafkaTemplate<String, String> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void publish(int steps) {
        kafkaTemplate.send(SimulationTopics.SIMULATION_COMMANDS, "simulate", String.valueOf(steps));
        log.info("Published simulation command for {} step(s)", steps);
    }
}
