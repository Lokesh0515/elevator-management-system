package com.example.elevatorsystem.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Weights for the dispatch cost function. Tuning these changes how the
 * scheduler trades travel distance against how loaded a car already is.
 */
@Component
@ConfigurationProperties(prefix = "elevator.dispatch")
public class DispatchProperties {

    /** Floors of penalty per request already assigned to a car. */
    private int loadWeight = 2;

    /** Flat penalty for a car that is mid-journey rather than idle. */
    private int enRoutePenalty = 2;

    public int getLoadWeight() {
        return loadWeight;
    }

    public void setLoadWeight(int loadWeight) {
        this.loadWeight = loadWeight;
    }

    public int getEnRoutePenalty() {
        return enRoutePenalty;
    }

    public void setEnRoutePenalty(int enRoutePenalty) {
        this.enRoutePenalty = enRoutePenalty;
    }
}
