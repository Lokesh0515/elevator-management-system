package com.example.elevatorsystem.dto;

import com.example.elevatorsystem.model.ElevatorState;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
public class RepairResponse {

    private final Long elevatorId;
    private final ElevatorState previousState;
    private final ElevatorState currentState;
    private final int requeuedRequests;
    private final LocalDateTime lastMaintenance;
    private final String message;

    public RepairResponse(Long elevatorId, ElevatorState previousState, ElevatorState currentState,
                          int requeuedRequests, LocalDateTime lastMaintenance, String message) {
        this.elevatorId = elevatorId;
        this.previousState = previousState;
        this.currentState = currentState;
        this.requeuedRequests = requeuedRequests;
        this.lastMaintenance = lastMaintenance;
        this.message = message;
    }
}
