package com.example.elevatorsystem.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "elevator.health")
public class HealthProperties {

    /** A MOVING car that has not changed floor for this long is faulted. */
    private long stuckThresholdSeconds = 120;

    /** A watchdog-faulted car is auto-returned to service after this long. */
    private long autoRecoverAfterSeconds = 60;

    /** A PENDING request older than this is reported as starving. */
    private long starvingRequestSeconds = 180;

    public long getStuckThresholdSeconds() {
        return stuckThresholdSeconds;
    }

    public void setStuckThresholdSeconds(long stuckThresholdSeconds) {
        this.stuckThresholdSeconds = stuckThresholdSeconds;
    }

    public long getAutoRecoverAfterSeconds() {
        return autoRecoverAfterSeconds;
    }

    public void setAutoRecoverAfterSeconds(long autoRecoverAfterSeconds) {
        this.autoRecoverAfterSeconds = autoRecoverAfterSeconds;
    }

    public long getStarvingRequestSeconds() {
        return starvingRequestSeconds;
    }

    public void setStarvingRequestSeconds(long starvingRequestSeconds) {
        this.starvingRequestSeconds = starvingRequestSeconds;
    }
}
