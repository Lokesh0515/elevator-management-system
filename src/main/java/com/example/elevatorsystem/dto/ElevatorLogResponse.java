package com.example.elevatorsystem.dto;

import com.example.elevatorsystem.model.Direction;
import com.example.elevatorsystem.model.Elevator;
import com.example.elevatorsystem.model.ElevatorRequest;
import com.example.elevatorsystem.model.RequestStatus;
import lombok.Getter;

import java.time.Duration;
import java.time.LocalDateTime;

@Getter
public class ElevatorLogResponse {

    private Long requestId;
    private Long elevatorId;
    private int requestFloor;
    private int destinationFloor;
    private Direction direction;
    private RequestStatus status;
    private boolean pickedUp;
    private LocalDateTime requestTime;
    private LocalDateTime completedTime;
    private Long durationSeconds;

    public static ElevatorLogResponse from(ElevatorRequest request) {
        ElevatorLogResponse dto = new ElevatorLogResponse();
        dto.requestId = request.getId();

        Elevator elevator = request.getElevator();
        dto.elevatorId = (elevator == null) ? null : elevator.getId();

        dto.requestFloor = request.getRequestFloor();
        dto.destinationFloor = request.getDestinationFloor();
        dto.direction = request.getDirection();
        dto.status = request.getStatus();
        dto.pickedUp = request.isPickedUp();
        dto.requestTime = request.getRequestTime();
        dto.completedTime = request.getCompletedTime();

        if (request.getRequestTime() != null && request.getCompletedTime() != null) {
            dto.durationSeconds = Duration.between(request.getRequestTime(), request.getCompletedTime()).toSeconds();
        }
        return dto;
    }
}
