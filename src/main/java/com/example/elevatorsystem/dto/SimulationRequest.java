package com.example.elevatorsystem.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Body for POST /api/elevators/simulate. Optional, defaults to one tick. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SimulationRequest {

    private Integer steps;
}