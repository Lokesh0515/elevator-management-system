package com.example.elevatorsystem.controller;

import com.example.elevatorsystem.dto.*;
import com.example.elevatorsystem.kafka.SimulationProducer;
import com.example.elevatorsystem.model.RequestStatus;
import com.example.elevatorsystem.service.ElevatorService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/elevators")
public class ElevatorController {

    private final ElevatorService elevatorService;

    /**
     * ObjectProvider because the producer only exists when async mode is on.
     * Keeps the controller working with no broker on the classpath.
     */
    private final ObjectProvider<SimulationProducer> simulationProducer;

    public ElevatorController(ElevatorService elevatorService,
                              ObjectProvider<SimulationProducer> simulationProducer) {
        this.elevatorService = elevatorService;
        this.simulationProducer = simulationProducer;
    }

    @PostMapping("/request")
    @PreAuthorize("hasAnyRole('PASSENGER','ADMIN')")
    public ResponseEntity<ElevatorCallResponse> requestElevator(@Valid @RequestBody ElevatorCallRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(elevatorService.handleCall(request));
    }

    @GetMapping("/status")
    @PreAuthorize("hasAnyRole('PASSENGER','ADMIN')")
    public ResponseEntity<List<ElevatorStatusResponse>> getStatus() {
        return ResponseEntity.ok(elevatorService.getFleetStatus());
    }

    @PutMapping("/{id}/assign")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ElevatorCallResponse> assignManually(@PathVariable Long id,
                                                               @Valid @RequestBody ManualAssignRequest request) {
        return ResponseEntity.ok(elevatorService.manualAssign(id, request));
    }

    /**
     * Synchronous by default. With ?async=true the work is published to Kafka
     * and this returns 202 immediately.
     */
    @PostMapping("/simulate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> simulate(@RequestBody(required = false) SimulationRequest request,
                                      @RequestParam(defaultValue = "false") boolean async) {
        if (!async) {
            return ResponseEntity.ok(elevatorService.simulate(request));
        }

        SimulationProducer producer = simulationProducer.getIfAvailable();
        if (producer == null) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new AsyncSimulationResponse("UNAVAILABLE", 0,
                            "Async simulation is off. Set elevator.simulation.async=true and start Kafka."));
        }

        int steps = (request == null || request.getSteps() == null) ? 1 : request.getSteps();
        producer.publish(steps);

        return ResponseEntity.accepted()
                .body(new AsyncSimulationResponse("QUEUED", steps,
                        "Simulation queued, poll GET /api/elevators/status for progress"));
    }

    @GetMapping("/logs")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PageResponse<ElevatorLogResponse>> getLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long elevatorId,
            @RequestParam(required = false) RequestStatus status,
            @RequestParam(defaultValue = "requestTime") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir) {
        return ResponseEntity.ok(elevatorService.getLogs(page, size, elevatorId, status, sortBy, sortDir));
    }

    @PutMapping("/{id}/repair")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<RepairResponse> repair(@PathVariable Long id) {
        return ResponseEntity.ok(elevatorService.repair(id));
    }

    @GetMapping("/optimize")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<OptimizationResponse> optimize() {
        return ResponseEntity.ok(elevatorService.optimize());
    }
}