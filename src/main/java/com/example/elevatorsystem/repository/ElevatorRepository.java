package com.example.elevatorsystem.repository;

import com.example.elevatorsystem.model.Elevator;
import com.example.elevatorsystem.model.ElevatorState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ElevatorRepository extends JpaRepository<Elevator, Long> {

    List<Elevator> findByStateNot(ElevatorState state);

    List<Elevator> findByState(ElevatorState state);

    /** Watchdog input: cars that are supposed to be moving. */
    List<Elevator> findByStateAndFaultReasonIsNull(ElevatorState state);

    /** Auto-recovery input: only cars the watchdog itself faulted. */
    List<Elevator> findByStateAndFaultReasonIsNotNull(ElevatorState state);
}