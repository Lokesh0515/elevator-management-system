package com.example.elevatorsystem.dto;

import com.example.elevatorsystem.model.Direction;
import com.example.elevatorsystem.model.Elevator;
import com.example.elevatorsystem.model.ElevatorState;
import lombok.Getter;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Serializable because this DTO is cached, and the default Redis value
 * serializer is JDK serialization.
 */
@Getter
public class ElevatorStatusResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private int currentFloor;
    private int targetFloor;
    private ElevatorState state;
    private Direction direction;

    private int capacity;
    private long activeRequests;
    private long availableCapacity;

    private String faultReason;
    private LocalDateTime lastMovedAt;
    private LocalDateTime lastMaintenance;

    public static ElevatorStatusResponse from(Elevator elevator, long activeRequests) {
        ElevatorStatusResponse dto = new ElevatorStatusResponse();
        dto.id = elevator.getId();
        dto.currentFloor = elevator.getCurrentFloor();
        dto.targetFloor = elevator.getTargetFloor();
        dto.state = elevator.getState();
        dto.direction = elevator.getDirection();
        dto.capacity = elevator.getCapacity();
        dto.activeRequests = activeRequests;
        dto.availableCapacity = Math.max(0, elevator.getCapacity() - activeRequests);
        dto.faultReason = elevator.getFaultReason();
        dto.lastMovedAt = elevator.getLastMovedAt();
        dto.lastMaintenance = elevator.getLastMaintenance();
        return dto;
    }
}