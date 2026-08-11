package com.example.elevatorsystem.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "elevators")
public class Elevator {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private int currentFloor;
    private int targetFloor;

    @Enumerated(EnumType.STRING)
    private ElevatorState state;

    @Enumerated(EnumType.STRING)
    private Direction direction;

    private int capacity;

    private LocalDateTime lastMaintenance;

    /** Stamped every time the car actually changes floor. Watchdog input. */
    private LocalDateTime lastMovedAt;

    /** Non-null only when the watchdog took this car out of service. */
    private String faultReason;

    /** When the car entered MAINTENANCE. Drives auto-recovery timing. */
    private LocalDateTime outOfServiceSince;

    @OneToMany(mappedBy = "elevator", cascade = CascadeType.ALL)
    private List<ElevatorRequest> requests = new ArrayList<>();

    public Elevator() {
    }

    public Elevator(int currentFloor, ElevatorState state, Direction direction, int capacity) {
        this.currentFloor = currentFloor;
        this.targetFloor = currentFloor;
        this.state = state;
        this.direction = direction;
        this.capacity = capacity;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public int getCurrentFloor() {
        return currentFloor;
    }

    public void setCurrentFloor(int currentFloor) {
        this.currentFloor = currentFloor;
    }

    public int getTargetFloor() {
        return targetFloor;
    }

    public void setTargetFloor(int targetFloor) {
        this.targetFloor = targetFloor;
    }

    public ElevatorState getState() {
        return state;
    }

    public void setState(ElevatorState state) {
        this.state = state;
    }

    public Direction getDirection() {
        return direction;
    }

    public void setDirection(Direction direction) {
        this.direction = direction;
    }

    public int getCapacity() {
        return capacity;
    }

    public void setCapacity(int capacity) {
        this.capacity = capacity;
    }

    public LocalDateTime getLastMaintenance() {
        return lastMaintenance;
    }

    public void setLastMaintenance(LocalDateTime lastMaintenance) {
        this.lastMaintenance = lastMaintenance;
    }

    public LocalDateTime getLastMovedAt() {
        return lastMovedAt;
    }

    public void setLastMovedAt(LocalDateTime lastMovedAt) {
        this.lastMovedAt = lastMovedAt;
    }

    public String getFaultReason() {
        return faultReason;
    }

    public void setFaultReason(String faultReason) {
        this.faultReason = faultReason;
    }

    public LocalDateTime getOutOfServiceSince() {
        return outOfServiceSince;
    }

    public void setOutOfServiceSince(LocalDateTime outOfServiceSince) {
        this.outOfServiceSince = outOfServiceSince;
    }

    public List<ElevatorRequest> getRequests() {
        return requests;
    }

    public void setRequests(List<ElevatorRequest> requests) {
        this.requests = requests;
    }
}