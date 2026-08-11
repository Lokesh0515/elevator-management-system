package com.example.elevatorsystem.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@Table(name = "elevator_requests")
public class ElevatorRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private int requestFloor;
    private int destinationFloor;

    @Enumerated(EnumType.STRING)
    private Direction direction;

    @Enumerated(EnumType.STRING)
    private RequestStatus status = RequestStatus.PENDING;

    private LocalDateTime requestTime;

    private LocalDateTime completedTime;
    /**
     * False while the elevator is still travelling to the pickup floor,
     * true once the passenger is aboard. Drives the simulation: an elevator
     * heads to requestFloor until this flips, then to destinationFloor.
     */
    private boolean pickedUp = false;

    /** The floor this request wants the elevator to reach next. */
    public int nextStop() {
        return pickedUp ? destinationFloor : requestFloor;
    }

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "elevator_id")
    private Elevator elevator;

    public ElevatorRequest() {
    }

    public ElevatorRequest(int requestFloor, int destinationFloor, Direction direction, LocalDateTime requestTime) {
        this.requestFloor = requestFloor;
        this.destinationFloor = destinationFloor;
        this.direction = direction;
        this.requestTime = requestTime;
    }
}