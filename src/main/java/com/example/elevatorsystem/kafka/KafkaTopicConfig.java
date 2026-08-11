package com.example.elevatorsystem.kafka;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Only creates the topic when async mode is switched on, so the app runs
 * fine against no broker at all.
 */
@Configuration
@ConditionalOnProperty(name = "elevator.simulation.async", havingValue = "true")
public class KafkaTopicConfig {

    @Bean
    public NewTopic simulationCommandsTopic() {
        return TopicBuilder.name(SimulationTopics.SIMULATION_COMMANDS)
                .partitions(1)
                .replicas(1)
                .build();
    }
}
