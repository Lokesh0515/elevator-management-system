package com.example.elevatorsystem.dto;

import com.example.elevatorsystem.model.Direction;
import com.example.elevatorsystem.model.Elevator;
import com.example.elevatorsystem.model.ElevatorRequest;
import lombok.Getter;

import java.time.LocalDateTime;
@Getter
public class ElevatorCallResponse {

    public enum AssignmentStatus {
        ASSIGNED,
        PENDING
    }

    private Long requestId;
    private int requestFloor;
    private int destinationFloor;
    private Direction direction;
    private LocalDateTime requestTime;

    private AssignmentStatus status;
    private Long assignedElevatorId;
    private Integer elevatorCurrentFloor;
    private String message;

    public static ElevatorCallResponse from(ElevatorRequest request) {
        ElevatorCallResponse response = new ElevatorCallResponse();
        response.requestId = request.getId();
        response.requestFloor = request.getRequestFloor();
        response.destinationFloor = request.getDestinationFloor();
        response.direction = request.getDirection();
        response.requestTime = request.getRequestTime();

        Elevator elevator = request.getElevator();
        if (elevator == null) {
            response.status = AssignmentStatus.PENDING;
            response.message = "No elevator available right now, request queued for the next dispatch pass";
        } else {
            response.status = AssignmentStatus.ASSIGNED;
            response.assignedElevatorId = elevator.getId();
            response.elevatorCurrentFloor = elevator.getCurrentFloor();
            response.message = "Elevator " + elevator.getId() + " assigned";
        }
        return response;
    }
}