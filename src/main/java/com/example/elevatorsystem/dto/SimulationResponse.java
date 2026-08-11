package com.example.elevatorsystem.dto;

import lombok.Getter;

import java.util.List;

@Getter
public class SimulationResponse {

    private final int stepsRun;
    private final List<String> events;
    private final long completedRequests;
    private final long pendingBacklog;
    private final List<ElevatorStatusResponse> fleet;

    public SimulationResponse(int stepsRun,
                              List<String> events,
                              long completedRequests,
                              long pendingBacklog,
                              List<ElevatorStatusResponse> fleet) {
        this.stepsRun = stepsRun;
        this.events = events;
        this.completedRequests = completedRequests;
        this.pendingBacklog = pendingBacklog;
        this.fleet = fleet;
    }
}
