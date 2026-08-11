package com.example.elevatorsystem.model;

public enum Role {

    /** Can call elevators and read status. */
    PASSENGER,

    /** Everything a passenger can do, plus overrides, repair and simulation. */
    ADMIN
}
