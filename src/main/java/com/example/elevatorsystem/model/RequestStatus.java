package com.example.elevatorsystem.model;

public enum RequestStatus {

    /** Created but not yet attached to an elevator. */
    PENDING,

    /** Assigned to an elevator that is working through it. */
    IN_PROGRESS,

    /** Passenger delivered to the destination floor. */
    COMPLETED
}