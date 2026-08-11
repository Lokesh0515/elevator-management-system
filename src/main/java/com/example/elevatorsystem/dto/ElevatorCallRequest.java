package com.example.elevatorsystem.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * Payload for POST /api/elevators/request.
 *
 * Destination dispatch: the passenger supplies both floors up front.
 * Direction is never taken from the client, it is derived server side.
 */
@Getter
@Setter
public class ElevatorCallRequest {

    @NotNull(message = "requestFloor is required")
    private Integer requestFloor;

    @NotNull(message = "destinationFloor is required")
    private Integer destinationFloor;

    public ElevatorCallRequest() {
    }

    public ElevatorCallRequest(Integer requestFloor, Integer destinationFloor) {
        this.requestFloor = requestFloor;
        this.destinationFloor = destinationFloor;
    }

    public Integer getRequestFloor() {
        return requestFloor;
    }

    public void setRequestFloor(Integer requestFloor) {
        this.requestFloor = requestFloor;
    }

    public Integer getDestinationFloor() {
        return destinationFloor;
    }

    public void setDestinationFloor(Integer destinationFloor) {
        this.destinationFloor = destinationFloor;
    }
}