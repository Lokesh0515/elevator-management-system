package com.example.elevatorsystem.repository;

/**
 * Projection used to fetch active request counts for the whole fleet in one
 * query, instead of one count per elevator.
 */
public interface ElevatorActiveCount {

    Long getElevatorId();

    Long getActiveCount();
}