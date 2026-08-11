package com.example.elevatorsystem.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Body for PUT /api/elevators/{id}/assign — admin override of dispatch. */
@Getter
@Setter
@NoArgsConstructor
public class ManualAssignRequest {

    @NotNull(message = "requestId is required")
    private Long requestId;
}
