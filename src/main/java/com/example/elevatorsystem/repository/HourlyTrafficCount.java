package com.example.elevatorsystem.repository;

/** Projection: call volume bucketed by hour of day (0-23). */
public interface HourlyTrafficCount {

    Integer getHour();

    Long getTotal();
}
