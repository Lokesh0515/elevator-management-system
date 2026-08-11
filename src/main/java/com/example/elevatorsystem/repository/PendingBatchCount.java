package com.example.elevatorsystem.repository;

import com.example.elevatorsystem.model.Direction;

/** Projection: pending calls that share a floor and a direction. */
public interface PendingBatchCount {

    Integer getFloor();

    Direction getDirection();

    Long getTotal();
}
