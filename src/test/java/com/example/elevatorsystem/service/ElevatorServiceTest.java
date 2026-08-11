package com.example.elevatorsystem.service;

import com.example.elevatorsystem.config.BuildingProperties;
import com.example.elevatorsystem.config.DispatchProperties;
import com.example.elevatorsystem.dto.ElevatorCallRequest;
import com.example.elevatorsystem.dto.ElevatorCallResponse;
import com.example.elevatorsystem.dto.RepairResponse;
import com.example.elevatorsystem.exception.InvalidRequestException;
import com.example.elevatorsystem.exception.ResourceNotFoundException;
import com.example.elevatorsystem.model.*;
import com.example.elevatorsystem.repository.ElevatorActiveCount;
import com.example.elevatorsystem.repository.ElevatorRepository;
import com.example.elevatorsystem.repository.ElevatorRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ElevatorService dispatch logic")
class ElevatorServiceTest {

    @Mock
    private ElevatorRepository elevatorRepository;

    @Mock
    private ElevatorRequestRepository requestRepository;

    @Spy
    private BuildingProperties building = new BuildingProperties();

    @Spy
    private DispatchProperties dispatch = new DispatchProperties();

    @InjectMocks
    private ElevatorService service;

    private Elevator idleAtOne;
    private Elevator idleAtTen;

    @BeforeEach
    void setUp() {
        idleAtOne = elevator(1L, 1, ElevatorState.IDLE, Direction.NONE, 2);
        idleAtTen = elevator(2L, 10, ElevatorState.IDLE, Direction.NONE, 2);
    }

    private Elevator elevator(Long id, int floor, ElevatorState state, Direction direction, int capacity) {
        Elevator elevator = new Elevator(floor, state, direction, capacity);
        elevator.setId(id);
        return elevator;
    }

    private ElevatorActiveCount activeCount(Long elevatorId, long count) {
        return new ElevatorActiveCount() {
            @Override
            public Long getElevatorId() {
                return elevatorId;
            }

            @Override
            public Long getActiveCount() {
                return count;
            }
        };
    }

    @Test
    @DisplayName("picks the nearest idle car")
    void assignsNearestIdleElevator() {
        when(elevatorRepository.findByStateNot(ElevatorState.MAINTENANCE))
                .thenReturn(List.of(idleAtOne, idleAtTen));
        when(requestRepository.countActiveByElevator(RequestStatus.IN_PROGRESS)).thenReturn(List.of());
        when(requestRepository.save(any(ElevatorRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        ElevatorCallResponse response = service.handleCall(new ElevatorCallRequest(3, 8));

        assertThat(response.getAssignedElevatorId()).isEqualTo(1L);
        assertThat(response.getStatus()).isEqualTo(ElevatorCallResponse.AssignmentStatus.ASSIGNED);
        assertThat(response.getDirection()).isEqualTo(Direction.UP);
    }

    @Test
    @DisplayName("load balancing sends the call to the emptier car when costs tie")
    void prefersLessLoadedElevator() {
        Elevator busyNearby = elevator(1L, 2, ElevatorState.IDLE, Direction.NONE, 5);
        Elevator freeFurther = elevator(2L, 5, ElevatorState.IDLE, Direction.NONE, 5);

        when(elevatorRepository.findByStateNot(ElevatorState.MAINTENANCE))
                .thenReturn(List.of(busyNearby, freeFurther));
        // busyNearby: distance 1 + (2 * loadWeight 2) = 5, freeFurther: distance 2 + 0 = 2
        when(requestRepository.countActiveByElevator(RequestStatus.IN_PROGRESS))
                .thenReturn(List.of(activeCount(1L, 2L)));
        when(requestRepository.save(any(ElevatorRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        ElevatorCallResponse response = service.handleCall(new ElevatorCallRequest(3, 9));

        assertThat(response.getAssignedElevatorId()).isEqualTo(2L);
    }

    @Test
    @DisplayName("queues the request when every car is at capacity")
    void queuesWhenAllElevatorsFull() {
        when(elevatorRepository.findByStateNot(ElevatorState.MAINTENANCE))
                .thenReturn(List.of(idleAtOne, idleAtTen));
        when(requestRepository.countActiveByElevator(RequestStatus.IN_PROGRESS))
                .thenReturn(List.of(activeCount(1L, 2L), activeCount(2L, 2L)));
        when(requestRepository.save(any(ElevatorRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        ElevatorCallResponse response = service.handleCall(new ElevatorCallRequest(3, 8));

        assertThat(response.getStatus()).isEqualTo(ElevatorCallResponse.AssignmentStatus.PENDING);
        assertThat(response.getAssignedElevatorId()).isNull();
        verify(elevatorRepository, never()).save(any(Elevator.class));
    }

    @Test
    @DisplayName("never dispatches a car under maintenance")
    void excludesMaintenanceElevators() {
        when(elevatorRepository.findByStateNot(ElevatorState.MAINTENANCE)).thenReturn(List.of());
        when(requestRepository.countActiveByElevator(RequestStatus.IN_PROGRESS)).thenReturn(List.of());
        when(requestRepository.save(any(ElevatorRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        ElevatorCallResponse response = service.handleCall(new ElevatorCallRequest(7, 2));

        assertThat(response.getStatus()).isEqualTo(ElevatorCallResponse.AssignmentStatus.PENDING);
    }

    @Test
    @DisplayName("an idle car is sent to the pickup floor, not the destination")
    void targetsPickupFloorFirst() {
        when(elevatorRepository.findByStateNot(ElevatorState.MAINTENANCE)).thenReturn(List.of(idleAtOne));
        when(requestRepository.countActiveByElevator(RequestStatus.IN_PROGRESS)).thenReturn(List.of());
        when(requestRepository.save(any(ElevatorRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        service.handleCall(new ElevatorCallRequest(4, 12));

        ArgumentCaptor<Elevator> captor = ArgumentCaptor.forClass(Elevator.class);
        verify(elevatorRepository).save(captor.capture());

        Elevator saved = captor.getValue();
        assertThat(saved.getTargetFloor()).isEqualTo(4);
        assertThat(saved.getState()).isEqualTo(ElevatorState.MOVING);
        assertThat(saved.getDirection()).isEqualTo(Direction.UP);
    }

    @Test
    @DisplayName("rejects floors outside the building")
    void rejectsOutOfRangeFloors() {
        assertThatThrownBy(() -> service.handleCall(new ElevatorCallRequest(0, 8)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("requestFloor");

        assertThatThrownBy(() -> service.handleCall(new ElevatorCallRequest(3, 99)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("destinationFloor");

        verifyNoInteractions(elevatorRepository);
    }

    @Test
    @DisplayName("rejects a call that goes nowhere")
    void rejectsSameFloorRequest() {
        assertThatThrownBy(() -> service.handleCall(new ElevatorCallRequest(5, 5)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("must be different");
    }

    @Test
    @DisplayName("repair requeues stranded passengers rather than dropping them")
    void repairRequeuesStrandedRequests() {
        Elevator faulted = elevator(1L, 6, ElevatorState.MAINTENANCE, Direction.NONE, 2);
        faulted.setFaultReason("No movement for 300s");

        ElevatorRequest stranded = new ElevatorRequest(6, 12, Direction.UP, LocalDateTime.now());
        stranded.setId(99L);
        stranded.setElevator(faulted);
        stranded.setStatus(RequestStatus.IN_PROGRESS);
        stranded.setPickedUp(true);

        when(elevatorRepository.findById(1L)).thenReturn(Optional.of(faulted));
        when(requestRepository.findByElevatorIdAndStatus(1L, RequestStatus.IN_PROGRESS))
                .thenReturn(List.of(stranded));

        RepairResponse response = service.repair(1L);

        assertThat(response.getRequeuedRequests()).isEqualTo(1);
        assertThat(response.getPreviousState()).isEqualTo(ElevatorState.MAINTENANCE);
        assertThat(response.getCurrentState()).isEqualTo(ElevatorState.IDLE);

        assertThat(stranded.getStatus()).isEqualTo(RequestStatus.PENDING);
        assertThat(stranded.getElevator()).isNull();
        assertThat(stranded.isPickedUp()).isFalse();
        assertThat(faulted.getFaultReason()).isNull();
    }

    @Test
    @DisplayName("repairing an unknown elevator is a 404, not a silent no-op")
    void repairUnknownElevatorThrows() {
        when(elevatorRepository.findById(anyLong())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.repair(404L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("404");
    }
}
