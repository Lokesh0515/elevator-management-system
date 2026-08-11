package com.example.elevatorsystem.repository;

import com.example.elevatorsystem.model.Direction;
import com.example.elevatorsystem.model.ElevatorRequest;
import com.example.elevatorsystem.model.RequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ElevatorRequestRepository extends JpaRepository<ElevatorRequest, Long> {

    List<ElevatorRequest> findByElevatorIsNullAndStatusOrderByRequestTimeAsc(RequestStatus status);

    List<ElevatorRequest> findByElevatorIdAndStatus(Long elevatorId, RequestStatus status);

    long countByStatus(RequestStatus status);

    long countByDirection(Direction direction);

    long countByStatusAndRequestTimeBefore(RequestStatus status, LocalDateTime cutoff);

    @Query("""
           select r.elevator.id as elevatorId, count(r) as activeCount
           from ElevatorRequest r
           where r.status = :status and r.elevator is not null
           group by r.elevator.id
           """)
    List<ElevatorActiveCount> countActiveByElevator(@Param("status") RequestStatus status);

    @Query("""
           select r from ElevatorRequest r
           left join r.elevator e
           where (:elevatorId is null or e.id = :elevatorId)
             and (:status is null or r.status = :status)
           """)
    Page<ElevatorRequest> search(@Param("elevatorId") Long elevatorId,
                                 @Param("status") RequestStatus status,
                                 Pageable pageable);

    @Query("""
           select r.requestFloor as floor, count(r) as total
           from ElevatorRequest r
           group by r.requestFloor
           order by count(r) desc, r.requestFloor asc
           """)
    List<FloorTrafficCount> findTrafficByFloor();

    /**
     * Hour-of-day histogram. Native because JPQL has no portable hour()
     * function. EXTRACT works on both H2 and MySQL.
     */
    @Query(value = """
           SELECT CAST(EXTRACT(HOUR FROM request_time) AS INT) AS hour,
                  COUNT(*) AS total
           FROM elevator_requests
           GROUP BY CAST(EXTRACT(HOUR FROM request_time) AS INT)
           ORDER BY total DESC, hour ASC
           """, nativeQuery = true)
    List<HourlyTrafficCount> findTrafficByHour();

    /**
     * Waiting calls that share a floor and direction, so one car can sweep
     * them up together instead of dispatching separately.
     */
    @Query("""
           select r.requestFloor as floor, r.direction as direction, count(r) as total
           from ElevatorRequest r
           where r.status = :status
           group by r.requestFloor, r.direction
           having count(r) > 1
           order by count(r) desc
           """)
    List<PendingBatchCount> findPendingBatches(@Param("status") RequestStatus status);
}