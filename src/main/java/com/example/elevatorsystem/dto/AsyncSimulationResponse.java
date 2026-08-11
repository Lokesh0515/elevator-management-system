package com.example.elevatorsystem.dto;

import lombok.Getter;

@Getter
public class AsyncSimulationResponse {

    private final String status;
    private final int steps;
    private final String message;

    public AsyncSimulationResponse(String status, int steps, String message) {
        this.status = status;
        this.steps = steps;
        this.message = message;
    }
}
