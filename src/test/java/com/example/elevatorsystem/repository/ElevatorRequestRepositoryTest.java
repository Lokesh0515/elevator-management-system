package com.example.elevatorsystem.repository;

import com.example.elevatorsystem.model.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@DisplayName("ElevatorRequestRepository queries")
class ElevatorRequestRepositoryTest {

    @Autowired
    private ElevatorRequestRepository requestRepository;

    @Autowired
    private ElevatorRepository elevatorRepository;

    private Elevator elevatorOne;
    private Elevator elevatorTwo;

    @BeforeEach
    void seed() {
        elevatorOne = elevatorRepository.save(new Elevator(1, ElevatorState.IDLE, Direction.NONE, 5));
        elevatorTwo = elevatorRepository.save(new Elevator(10, ElevatorState.IDLE, Direction.NONE, 5));

        // Two in progress on elevator one
        requestRepository.save(assigned(3, 8, Direction.UP, elevatorOne));
        requestRepository.save(assigned(3, 9, Direction.UP, elevatorOne));

        // One in progress on elevator two
        requestRepository.save(assigned(10, 2, Direction.DOWN, elevatorTwo));

        // Two unassigned pending on the same floor and direction (batchable)
        requestRepository.save(pending(5, 15, Direction.UP));
        requestRepository.save(pending(5, 12, Direction.UP));

        // One completed
        ElevatorRequest done = assigned(2, 7, Direction.UP, elevatorTwo);
        done.setStatus(RequestStatus.COMPLETED);
        done.setCompletedTime(LocalDateTime.now());
        requestRepository.save(done);
    }

    private ElevatorRequest assigned(int from, int to, Direction direction, Elevator elevator) {
        ElevatorRequest request = new ElevatorRequest(from, to, direction, LocalDateTime.now());
        request.setElevator(elevator);
        request.setStatus(RequestStatus.IN_PROGRESS);
        return request;
    }

    private ElevatorRequest pending(int from, int to, Direction direction) {
        return new ElevatorRequest(from, to, direction, LocalDateTime.now());
    }

    @Test
    @DisplayName("counts active requests per elevator in one grouped query")
    void countsActiveRequestsPerElevator() {
        List<ElevatorActiveCount> counts =
                requestRepository.countActiveByElevator(RequestStatus.IN_PROGRESS);

        assertThat(counts).hasSize(2);
        assertThat(counts)
                .extracting(ElevatorActiveCount::getElevatorId, ElevatorActiveCount::getActiveCount)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(elevatorOne.getId(), 2L),
                        org.assertj.core.groups.Tuple.tuple(elevatorTwo.getId(), 1L));
    }

    @Test
    @DisplayName("backlog query returns only unassigned pending requests")
    void findsUnassignedBacklog() {
        List<ElevatorRequest> backlog =
                requestRepository.findByElevatorIsNullAndStatusOrderByRequestTimeAsc(RequestStatus.PENDING);

        assertThat(backlog).hasSize(2);
        assertThat(backlog).allSatisfy(r -> {
            assertThat(r.getElevator()).isNull();
            assertThat(r.getStatus()).isEqualTo(RequestStatus.PENDING);
        });
    }

    @Test
    @DisplayName("search keeps unassigned requests thanks to the left join")
    void searchIncludesUnassignedRequests() {
        Page<ElevatorRequest> all = requestRepository.search(null, null,
                PageRequest.of(0, 50, Sort.by(Sort.Direction.DESC, "id")));

        assertThat(all.getTotalElements()).isEqualTo(6);
    }

    @Test
    @DisplayName("search filters by elevator and status together")
    void searchFiltersByElevatorAndStatus() {
        Page<ElevatorRequest> page = requestRepository.search(
                elevatorOne.getId(), RequestStatus.IN_PROGRESS,
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "id")));

        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent())
                .allMatch(r -> r.getElevator().getId().equals(elevatorOne.getId()));
    }

    @Test
    @DisplayName("paging reports totals independently of page size")
    void pagingReportsCorrectTotals() {
        Page<ElevatorRequest> firstPage = requestRepository.search(null, null,
                PageRequest.of(0, 2, Sort.by(Sort.Direction.DESC, "id")));

        assertThat(firstPage.getContent()).hasSize(2);
        assertThat(firstPage.getTotalElements()).isEqualTo(6);
        assertThat(firstPage.getTotalPages()).isEqualTo(3);
        assertThat(firstPage.isFirst()).isTrue();
        assertThat(firstPage.isLast()).isFalse();
    }

    @Test
    @DisplayName("floor traffic ranks the busiest pickup floor first")
    void ranksTrafficByFloor() {
        List<FloorTrafficCount> traffic = requestRepository.findTrafficByFloor();

        assertThat(traffic).isNotEmpty();
        assertThat(traffic.get(0).getFloor()).isEqualTo(3);
        assertThat(traffic.get(0).getTotal()).isEqualTo(2L);
    }

    @Test
    @DisplayName("batch query groups pending calls sharing floor and direction")
    void findsBatchableRequests() {
        List<PendingBatchCount> batches = requestRepository.findPendingBatches(RequestStatus.PENDING);

        assertThat(batches).hasSize(1);
        assertThat(batches.get(0).getFloor()).isEqualTo(5);
        assertThat(batches.get(0).getDirection()).isEqualTo(Direction.UP);
        assertThat(batches.get(0).getTotal()).isEqualTo(2L);
    }

    @Test
    @DisplayName("hourly histogram buckets requests by hour of day")
    void bucketsTrafficByHour() {
        List<HourlyTrafficCount> hourly = requestRepository.findTrafficByHour();

        assertThat(hourly).isNotEmpty();
        assertThat(hourly.get(0).getHour()).isBetween(0, 23);
        assertThat(hourly.stream().mapToLong(HourlyTrafficCount::getTotal).sum()).isEqualTo(6L);
    }
}
