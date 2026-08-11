package com.example.elevatorsystem.repository;

/** Projection: how many calls originated on a given floor. */
public interface FloorTrafficCount {

    Integer getFloor();

    Long getTotal();
}
