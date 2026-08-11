package com.example.elevatorsystem.service;

import com.example.elevatorsystem.config.CacheConfig;
import com.example.elevatorsystem.config.HealthProperties;
import com.example.elevatorsystem.model.Direction;
import com.example.elevatorsystem.model.Elevator;
import com.example.elevatorsystem.model.ElevatorRequest;
import com.example.elevatorsystem.model.ElevatorState;
import com.example.elevatorsystem.model.RequestStatus;
import com.example.elevatorsystem.repository.ElevatorRepository;
import com.example.elevatorsystem.repository.ElevatorRequestRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Watchdog. Runs on a timer, takes non-responding cars out of service, puts
 * their passengers back on the queue, and returns them once they have sat
 * out long enough.
 *
 * Only cars faulted by this class carry a faultReason, so manual maintenance
 * set by an operator is never auto-recovered out from under them.
 */
@Service
public class ElevatorHealthMonitor {

    private static final Logger log = LoggerFactory.getLogger(ElevatorHealthMonitor.class);

    private final ElevatorRepository elevatorRepository;
    private final ElevatorRequestRepository requestRepository;
    private final HealthProperties health;

    public ElevatorHealthMonitor(ElevatorRepository elevatorRepository,
                                 ElevatorRequestRepository requestRepository,
                                 HealthProperties health) {
        this.elevatorRepository = elevatorRepository;
        this.requestRepository = requestRepository;
        this.health = health;
    }

    @Scheduled(fixedDelayString = "${elevator.health.check-interval-ms:15000}")
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.ELEVATOR_STATUS, CacheConfig.TRAFFIC_OPTIMIZATION}, allEntries = true)
    public void monitor() {
        detectStuckElevators();
        autoRecoverElevators();
        reportStarvingRequests();
    }

    /** A car that claims to be MOVING but has not changed floor is faulted. */
    private void detectStuckElevators() {
        LocalDateTime now = LocalDateTime.now();
        List<Elevator> moving = elevatorRepository.findByStateAndFaultReasonIsNull(ElevatorState.MOVING);

        for (Elevator elevator : moving) {
            if (elevator.getLastMovedAt() == null) {
                // First sighting: start the clock rather than fault immediately.
                elevator.setLastMovedAt(now);
                elevatorRepository.save(elevator);
                continue;
            }

            long idleSeconds = Duration.between(elevator.getLastMovedAt(), now).toSeconds();
            if (idleSeconds < health.getStuckThresholdSeconds()) {
                continue;
            }

            int requeued = requeueRequests(elevator);
            elevator.setState(ElevatorState.MAINTENANCE);
            elevator.setDirection(Direction.NONE);
            elevator.setTargetFloor(elevator.getCurrentFloor());
            elevator.setFaultReason("No movement for " + idleSeconds + "s");
            elevator.setOutOfServiceSince(now);
            elevatorRepository.save(elevator);

            log.error("Watchdog faulted elevator {} after {}s without movement, {} request(s) requeued",
                    elevator.getId(), idleSeconds, requeued);
        }
    }

    /** Cars the watchdog faulted come back automatically after a cooldown. */
    private void autoRecoverElevators() {
        LocalDateTime now = LocalDateTime.now();
        List<Elevator> faulted = elevatorRepository.findByStateAndFaultReasonIsNotNull(ElevatorState.MAINTENANCE);

        for (Elevator elevator : faulted) {
            LocalDateTime since = elevator.getOutOfServiceSince();
            if (since == null) {
                elevator.setOutOfServiceSince(now);
                elevatorRepository.save(elevator);
                continue;
            }

            if (Duration.between(since, now).toSeconds() < health.getAutoRecoverAfterSeconds()) {
                continue;
            }

            String previousFault = elevator.getFaultReason();
            elevator.setState(ElevatorState.IDLE);
            elevator.setDirection(Direction.NONE);
            elevator.setTargetFloor(elevator.getCurrentFloor());
            elevator.setFaultReason(null);
            elevator.setOutOfServiceSince(null);
            elevator.setLastMaintenance(now);
            elevator.setLastMovedAt(now);
            elevatorRepository.save(elevator);

            log.warn("Watchdog auto-recovered elevator {} (was: {})", elevator.getId(), previousFault);
        }
    }

    /** Visibility only: nothing is stuck, but passengers are waiting too long. */
    private void reportStarvingRequests() {
        LocalDateTime cutoff = LocalDateTime.now().minusSeconds(health.getStarvingRequestSeconds());
        long starving = requestRepository.countByStatusAndRequestTimeBefore(RequestStatus.PENDING, cutoff);
        if (starving > 0) {
            log.warn("{} request(s) have been waiting longer than {}s with no elevator",
                    starving, health.getStarvingRequestSeconds());
        }
    }

    private int requeueRequests(Elevator elevator) {
        List<ElevatorRequest> stranded =
                requestRepository.findByElevatorIdAndStatus(elevator.getId(), RequestStatus.IN_PROGRESS);

        for (ElevatorRequest request : stranded) {
            request.setElevator(null);
            request.setStatus(RequestStatus.PENDING);
            request.setPickedUp(false);
        }
        requestRepository.saveAll(stranded);
        return stranded.size();
    }
}
