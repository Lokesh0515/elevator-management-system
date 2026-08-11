package com.example.elevatorsystem.service;

import com.example.elevatorsystem.config.BuildingProperties;
import com.example.elevatorsystem.config.CacheConfig;
import com.example.elevatorsystem.config.DispatchProperties;
import com.example.elevatorsystem.dto.*;
import com.example.elevatorsystem.exception.InvalidRequestException;
import com.example.elevatorsystem.exception.ResourceNotFoundException;
import com.example.elevatorsystem.model.*;
import com.example.elevatorsystem.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ElevatorService {

    private static final Logger log = LoggerFactory.getLogger(ElevatorService.class);

    private static final int MAX_SIMULATION_STEPS = 100;
    private static final int MAX_PAGE_SIZE = 100;

    /** Whitelist for ?sortBy= so callers cannot sort by arbitrary fields. */
    private static final Set<String> SORTABLE_FIELDS =
            Set.of("id", "requestTime", "completedTime", "requestFloor", "destinationFloor", "status", "direction");

    private final ElevatorRepository elevatorRepository;
    private final ElevatorRequestRepository requestRepository;
    private final BuildingProperties building;
    private final DispatchProperties dispatch;

    public ElevatorService(ElevatorRepository elevatorRepository,
                           ElevatorRequestRepository requestRepository,
                           BuildingProperties building,
                           DispatchProperties dispatch) {
        this.elevatorRepository = elevatorRepository;
        this.requestRepository = requestRepository;
        this.building = building;
        this.dispatch = dispatch;
    }

    // ==================================================================
    // POST /api/elevators/request
    // ==================================================================

    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.ELEVATOR_STATUS, CacheConfig.TRAFFIC_OPTIMIZATION}, allEntries = true)
    public ElevatorCallResponse handleCall(ElevatorCallRequest dto) {
        int from = dto.getRequestFloor();
        int to = dto.getDestinationFloor();

        validateFloors(from, to);

        Direction direction = (to > from) ? Direction.UP : Direction.DOWN;
        ElevatorRequest request = new ElevatorRequest(from, to, direction, LocalDateTime.now());

        Optional<Elevator> candidate = findBestElevator(from, direction);
        candidate.ifPresent(elevator -> {
            request.setElevator(elevator);
            request.setStatus(RequestStatus.IN_PROGRESS);
            prepareForPickup(elevator, from, to, direction);
            elevatorRepository.save(elevator);
        });

        ElevatorRequest saved = requestRepository.save(request);

        if (candidate.isPresent()) {
            log.info("Request {} ({} -> {}) assigned to elevator {}",
                    saved.getId(), from, to, candidate.get().getId());
        } else {
            log.warn("Request {} ({} -> {}) queued, no elevator available", saved.getId(), from, to);
        }

        return ElevatorCallResponse.from(saved);
    }

    // ==================================================================
    // GET /api/elevators/status   (cached)
    // ==================================================================

    @Transactional(readOnly = true)
    @Cacheable(CacheConfig.ELEVATOR_STATUS)
    public List<ElevatorStatusResponse> getFleetStatus() {
        log.debug("Cache miss, reading fleet status from the database");

        List<Elevator> elevators = elevatorRepository.findAll(Sort.by(Sort.Direction.ASC, "id"));
        Map<Long, Long> activeCounts = loadActiveCounts();

        return elevators.stream()
                .map(e -> ElevatorStatusResponse.from(e, activeCounts.getOrDefault(e.getId(), 0L)))
                .toList();
    }

    // ==================================================================
    // PUT /api/elevators/{id}/assign  (admin override)
    // ==================================================================

    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.ELEVATOR_STATUS, CacheConfig.TRAFFIC_OPTIMIZATION}, allEntries = true)
    public ElevatorCallResponse manualAssign(Long elevatorId, ManualAssignRequest dto) {
        Elevator elevator = elevatorRepository.findById(elevatorId)
                .orElseThrow(() -> new ResourceNotFoundException("Elevator " + elevatorId + " not found"));

        if (elevator.getState() == ElevatorState.MAINTENANCE) {
            throw new InvalidRequestException("Elevator " + elevatorId + " is under maintenance");
        }

        ElevatorRequest request = requestRepository.findById(dto.getRequestId())
                .orElseThrow(() -> new ResourceNotFoundException("Request " + dto.getRequestId() + " not found"));

        if (request.getStatus() == RequestStatus.COMPLETED) {
            throw new InvalidRequestException("Request " + request.getId() + " is already completed");
        }

        Long previousElevator = (request.getElevator() == null) ? null : request.getElevator().getId();

        request.setElevator(elevator);
        request.setStatus(RequestStatus.IN_PROGRESS);
        request.setPickedUp(false);

        prepareForPickup(elevator, request.getRequestFloor(), request.getDestinationFloor(), request.getDirection());

        elevatorRepository.save(elevator);
        ElevatorRequest saved = requestRepository.save(request);

        long load = requestRepository.findByElevatorIdAndStatus(elevatorId, RequestStatus.IN_PROGRESS).size();
        if (load > elevator.getCapacity()) {
            log.warn("Admin override put elevator {} over capacity ({}/{})", elevatorId, load, elevator.getCapacity());
        }
        log.info("Admin reassigned request {} from elevator {} to elevator {}",
                saved.getId(), previousElevator, elevatorId);

        return ElevatorCallResponse.from(saved);
    }

    // ==================================================================
    // POST /api/elevators/simulate
    // ==================================================================

    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.ELEVATOR_STATUS, CacheConfig.TRAFFIC_OPTIMIZATION}, allEntries = true)
    public SimulationResponse simulate(SimulationRequest dto) {
        int steps = (dto == null || dto.getSteps() == null) ? 1 : dto.getSteps();
        if (steps < 1 || steps > MAX_SIMULATION_STEPS) {
            throw new InvalidRequestException("steps must be between 1 and " + MAX_SIMULATION_STEPS);
        }

        List<String> events = new ArrayList<>();

        for (int tick = 1; tick <= steps; tick++) {
            dispatchBacklog(tick, events);

            for (Elevator elevator : elevatorRepository.findByStateNot(ElevatorState.MAINTENANCE)) {
                advanceOneFloor(elevator, tick, events);
            }
        }

        if (events.isEmpty()) {
            events.add("Nothing to do, all elevators idle and no pending requests");
        }

        return new SimulationResponse(
                steps,
                events,
                requestRepository.countByStatus(RequestStatus.COMPLETED),
                requestRepository.countByStatus(RequestStatus.PENDING),
                buildFleetSnapshot());
    }

    private void advanceOneFloor(Elevator elevator, int tick, List<String> events) {
        if (elevator.getState() != ElevatorState.MOVING) {
            return;
        }

        int current = elevator.getCurrentFloor();
        int target = elevator.getTargetFloor();

        if (current < target) {
            current++;
        } else if (current > target) {
            current--;
        }

        if (current != elevator.getCurrentFloor()) {
            elevator.setCurrentFloor(current);
            elevator.setLastMovedAt(LocalDateTime.now());
        }

        serviceStops(elevator, current, tick, events);
        retarget(elevator, current, tick, events);

        elevatorRepository.save(elevator);
    }

    private void serviceStops(Elevator elevator, int floor, int tick, List<String> events) {
        List<ElevatorRequest> active =
                requestRepository.findByElevatorIdAndStatus(elevator.getId(), RequestStatus.IN_PROGRESS);

        for (ElevatorRequest request : active) {
            if (!request.isPickedUp() && request.getRequestFloor() == floor) {
                request.setPickedUp(true);
                events.add(String.format("t%d: elevator %d picked up request %d at floor %d",
                        tick, elevator.getId(), request.getId(), floor));
            } else if (request.isPickedUp() && request.getDestinationFloor() == floor) {
                request.setStatus(RequestStatus.COMPLETED);
                request.setCompletedTime(LocalDateTime.now());
                events.add(String.format("t%d: elevator %d dropped request %d at floor %d",
                        tick, elevator.getId(), request.getId(), floor));
            }
        }
        requestRepository.saveAll(active);
    }

    /**
     * LOOK scheduling with a MinHeap per direction: keep sweeping the way the
     * car is already travelling, nearest stop first, and only reverse once
     * nothing is left ahead. Prevents the oscillation a purely nearest-stop
     * rule causes.
     */
    private void retarget(Elevator elevator, int current, int tick, List<String> events) {
        List<ElevatorRequest> remaining =
                requestRepository.findByElevatorIdAndStatus(elevator.getId(), RequestStatus.IN_PROGRESS);

        Comparator<Integer> byDistance = Comparator.comparingInt(floor -> Math.abs(floor - current));
        PriorityQueue<Integer> ahead = new PriorityQueue<>(byDistance);
        PriorityQueue<Integer> behind = new PriorityQueue<>(byDistance);

        Direction heading = (elevator.getDirection() == null || elevator.getDirection() == Direction.NONE)
                ? Direction.UP
                : elevator.getDirection();

        for (ElevatorRequest request : remaining) {
            int stop = request.nextStop();
            if (stop == current) {
                continue;
            }
            boolean isAhead = (heading == Direction.UP) ? stop > current : stop < current;
            (isAhead ? ahead : behind).offer(stop);
        }

        Integer nextStop = ahead.poll();
        if (nextStop == null) {
            nextStop = behind.poll();
            if (nextStop != null) {
                events.add(String.format("t%d: elevator %d reversing at floor %d", tick, elevator.getId(), current));
            }
        }

        if (nextStop == null) {
            elevator.setState(ElevatorState.IDLE);
            elevator.setDirection(Direction.NONE);
            elevator.setTargetFloor(current);
            events.add(String.format("t%d: elevator %d idle at floor %d", tick, elevator.getId(), current));
            return;
        }

        elevator.setTargetFloor(nextStop);
        elevator.setState(ElevatorState.MOVING);
        elevator.setDirection(nextStop > current ? Direction.UP : Direction.DOWN);
    }

    private void dispatchBacklog(int tick, List<String> events) {
        List<ElevatorRequest> backlog =
                requestRepository.findByElevatorIsNullAndStatusOrderByRequestTimeAsc(RequestStatus.PENDING);

        for (ElevatorRequest request : backlog) {
            Optional<Elevator> candidate = findBestElevator(request.getRequestFloor(), request.getDirection());
            if (candidate.isEmpty()) {
                continue;
            }
            Elevator elevator = candidate.get();
            request.setElevator(elevator);
            request.setStatus(RequestStatus.IN_PROGRESS);
            prepareForPickup(elevator, request.getRequestFloor(), request.getDestinationFloor(),
                    request.getDirection());

            elevatorRepository.save(elevator);
            requestRepository.save(request);

            events.add(String.format("t%d: backlog request %d assigned to elevator %d",
                    tick, request.getId(), elevator.getId()));
        }
    }

    // ==================================================================
    // GET /api/elevators/logs
    // ==================================================================

    @Transactional(readOnly = true)
    public PageResponse<ElevatorLogResponse> getLogs(int page, int size, Long elevatorId, RequestStatus status,
                                                     String sortBy, String sortDir) {
        if (page < 0) {
            throw new InvalidRequestException("page must be zero or greater");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidRequestException("size must be between 1 and " + MAX_PAGE_SIZE);
        }

        String field = (sortBy == null || sortBy.isBlank()) ? "requestTime" : sortBy.trim();
        if (!SORTABLE_FIELDS.contains(field)) {
            throw new InvalidRequestException("sortBy must be one of " + new TreeSet<>(SORTABLE_FIELDS));
        }

        Sort.Direction sortDirection;
        try {
            sortDirection = Sort.Direction.fromString(
                    (sortDir == null || sortDir.isBlank()) ? "desc" : sortDir.trim());
        } catch (IllegalArgumentException ex) {
            throw new InvalidRequestException("sortDir must be asc or desc");
        }

        // id as a tiebreak keeps paging stable when the sort field has ties.
        Sort sort = Sort.by(sortDirection, field).and(Sort.by(Sort.Direction.DESC, "id"));
        Pageable pageable = PageRequest.of(page, size, sort);

        Page<ElevatorRequest> results = requestRepository.search(elevatorId, status, pageable);
        return PageResponse.from(results, ElevatorLogResponse::from);
    }

    // ==================================================================
    // PUT /api/elevators/{id}/repair
    // ==================================================================

    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.ELEVATOR_STATUS, CacheConfig.TRAFFIC_OPTIMIZATION}, allEntries = true)
    public RepairResponse repair(Long elevatorId) {
        Elevator elevator = elevatorRepository.findById(elevatorId)
                .orElseThrow(() -> new ResourceNotFoundException("Elevator " + elevatorId + " not found"));

        ElevatorState previous = elevator.getState();

        List<ElevatorRequest> stranded =
                requestRepository.findByElevatorIdAndStatus(elevatorId, RequestStatus.IN_PROGRESS);

        for (ElevatorRequest request : stranded) {
            request.setElevator(null);
            request.setStatus(RequestStatus.PENDING);
            request.setPickedUp(false);
        }
        requestRepository.saveAll(stranded);

        elevator.setState(ElevatorState.IDLE);
        elevator.setDirection(Direction.NONE);
        elevator.setTargetFloor(elevator.getCurrentFloor());
        elevator.setLastMaintenance(LocalDateTime.now());
        elevator.setLastMovedAt(LocalDateTime.now());
        elevator.setFaultReason(null);
        elevator.setOutOfServiceSince(null);
        elevatorRepository.save(elevator);

        log.info("Elevator {} repaired ({} -> IDLE), {} request(s) requeued",
                elevatorId, previous, stranded.size());

        return new RepairResponse(
                elevatorId,
                previous,
                ElevatorState.IDLE,
                stranded.size(),
                elevator.getLastMaintenance(),
                stranded.isEmpty()
                        ? "Elevator returned to service"
                        : "Elevator returned to service, " + stranded.size() + " request(s) requeued");
    }

    // ==================================================================
    // GET /api/elevators/optimize   (cached)
    // ==================================================================

    @Transactional(readOnly = true)
    @Cacheable(CacheConfig.TRAFFIC_OPTIMIZATION)
    public OptimizationResponse optimize() {
        log.debug("Cache miss, recomputing traffic optimization");

        long total = requestRepository.count();
        long up = requestRepository.countByDirection(Direction.UP);
        long down = requestRepository.countByDirection(Direction.DOWN);
        long pending = requestRepository.countByStatus(RequestStatus.PENDING);

        List<FloorTrafficCount> traffic = requestRepository.findTrafficByFloor();

        List<OptimizationResponse.FloorTraffic> busiest = traffic.stream()
                .limit(5)
                .map(t -> new OptimizationResponse.FloorTraffic(
                        t.getFloor(),
                        t.getTotal(),
                        total == 0 ? 0d : Math.round((t.getTotal() * 1000d) / total) / 10d))
                .toList();

        List<OptimizationResponse.PeakHour> peakHours = requestRepository.findTrafficByHour().stream()
                .limit(3)
                .map(h -> new OptimizationResponse.PeakHour(h.getHour(), h.getTotal()))
                .toList();

        List<OptimizationResponse.BatchOpportunity> batches =
                requestRepository.findPendingBatches(RequestStatus.PENDING).stream()
                        .map(b -> new OptimizationResponse.BatchOpportunity(
                                b.getFloor(), b.getDirection(), b.getTotal()))
                        .toList();

        List<Elevator> idle = elevatorRepository.findByState(ElevatorState.IDLE)
                .stream()
                .sorted(Comparator.comparing(Elevator::getId))
                .toList();

        List<OptimizationResponse.Recommendation> recommendations = buildRecommendations(idle, traffic, total);
        String summary = buildSummary(total, pending, idle.size(), up, down, busiest, peakHours, batches.size());

        return new OptimizationResponse(total, up, down, pending, busiest, peakHours, batches,
                recommendations, summary);
    }

    private List<OptimizationResponse.Recommendation> buildRecommendations(List<Elevator> idle,
                                                                           List<FloorTrafficCount> traffic,
                                                                           long total) {
        List<OptimizationResponse.Recommendation> recommendations = new ArrayList<>();
        if (idle.isEmpty()) {
            return recommendations;
        }

        if (total == 0 || traffic.isEmpty()) {
            List<Integer> spread = evenlySpacedFloors(idle.size());
            for (int i = 0; i < idle.size(); i++) {
                Elevator elevator = idle.get(i);
                recommendations.add(new OptimizationResponse.Recommendation(
                        elevator.getId(),
                        elevator.getCurrentFloor(),
                        spread.get(i),
                        "No traffic history yet, spreading coverage across the building"));
            }
            return recommendations;
        }

        Set<Long> used = new HashSet<>();
        for (FloorTrafficCount hotspot : traffic) {
            if (used.size() == idle.size()) {
                break;
            }
            Optional<Elevator> nearest = idle.stream()
                    .filter(e -> !used.contains(e.getId()))
                    .min(Comparator.comparingInt(e -> Math.abs(e.getCurrentFloor() - hotspot.getFloor())));

            if (nearest.isPresent()) {
                Elevator elevator = nearest.get();
                used.add(elevator.getId());
                recommendations.add(new OptimizationResponse.Recommendation(
                        elevator.getId(),
                        elevator.getCurrentFloor(),
                        hotspot.getFloor(),
                        String.format("Floor %d generated %d call(s), the nearest idle car should wait there",
                                hotspot.getFloor(), hotspot.getTotal())));
            }
        }

        for (Elevator elevator : idle) {
            if (!used.contains(elevator.getId())) {
                recommendations.add(new OptimizationResponse.Recommendation(
                        elevator.getId(),
                        elevator.getCurrentFloor(),
                        building.getMinFloor(),
                        "Surplus car, park at the lobby for inbound traffic"));
            }
        }
        return recommendations;
    }

    private List<Integer> evenlySpacedFloors(int count) {
        List<Integer> floors = new ArrayList<>();
        int min = building.getMinFloor();
        int max = building.getMaxFloor();

        if (count == 1) {
            floors.add(min);
            return floors;
        }
        int span = max - min;
        for (int i = 0; i < count; i++) {
            floors.add(min + (int) Math.round((double) span * i / (count - 1)));
        }
        return floors;
    }

    private String buildSummary(long total, long pending, int idleCount, long up, long down,
                                List<OptimizationResponse.FloorTraffic> busiest,
                                List<OptimizationResponse.PeakHour> peakHours,
                                int batchCount) {
        if (total == 0) {
            return "No request history yet, recommendations are based on building layout only";
        }
        String dominant = up == down ? "balanced" : (up > down ? "upward" : "downward");
        String hotspot = busiest.isEmpty() ? "none" : String.valueOf(busiest.get(0).getFloor());
        String peak = peakHours.isEmpty() ? "none" : peakHours.get(0).getWindow();

        return String.format(
                "%d request(s) analysed, traffic is %s, busiest floor is %s, peak window is %s, "
                        + "%d idle car(s), %d pending, %d batching opportunity(s)",
                total, dominant, hotspot, peak, idleCount, pending, batchCount);
    }

    // ==================================================================
    // Dispatch internals
    // ==================================================================

    /** Elevator paired with its dispatch cost, ordered cheapest first. */
    private record ScoredElevator(Elevator elevator, int cost) implements Comparable<ScoredElevator> {
        @Override
        public int compareTo(ScoredElevator other) {
            int byCost = Integer.compare(this.cost, other.cost);
            return byCost != 0 ? byCost : Long.compare(this.elevator.getId(), other.elevator.getId());
        }
    }

    /**
     * Builds a MinHeap of eligible cars keyed on a cost function, then takes
     * the cheapest. Cost blends travel distance with how many requests the car
     * already holds, which is what spreads load instead of piling every call
     * onto whichever car happens to be closest.
     */
    private Optional<Elevator> findBestElevator(int requestFloor, Direction direction) {
        Map<Long, Long> activeCounts = loadActiveCounts();
        PriorityQueue<ScoredElevator> heap = new PriorityQueue<>();

        for (Elevator elevator : elevatorRepository.findByStateNot(ElevatorState.MAINTENANCE)) {
            long active = activeCounts.getOrDefault(elevator.getId(), 0L);

            if (active >= elevator.getCapacity()) {
                continue;
            }
            if (!isEligible(elevator, requestFloor, direction)) {
                continue;
            }
            heap.offer(new ScoredElevator(elevator, dispatchCost(elevator, requestFloor, active)));
        }

        ScoredElevator best = heap.poll();
        return Optional.ofNullable(best).map(ScoredElevator::elevator);
    }

    private boolean isEligible(Elevator elevator, int requestFloor, Direction direction) {
        if (elevator.getState() == ElevatorState.IDLE) {
            return true;
        }
        return elevator.getState() == ElevatorState.MOVING && isEnRoute(elevator, requestFloor, direction);
    }

    private int dispatchCost(Elevator elevator, int requestFloor, long activeRequests) {
        int distance = Math.abs(elevator.getCurrentFloor() - requestFloor);
        int loadPenalty = (int) activeRequests * dispatch.getLoadWeight();
        int busyPenalty = (elevator.getState() == ElevatorState.IDLE) ? 0 : dispatch.getEnRoutePenalty();
        return distance + loadPenalty + busyPenalty;
    }

    private boolean isEnRoute(Elevator elevator, int requestFloor, Direction direction) {
        if (elevator.getDirection() != direction) {
            return false;
        }
        return direction == Direction.UP
                ? elevator.getCurrentFloor() <= requestFloor
                : elevator.getCurrentFloor() >= requestFloor;
    }

    private void prepareForPickup(Elevator elevator, int from, int to, Direction requestDirection) {
        if (elevator.getState() != ElevatorState.IDLE) {
            return;
        }

        if (elevator.getCurrentFloor() == from) {
            elevator.setTargetFloor(to);
            elevator.setDirection(requestDirection);
        } else {
            elevator.setTargetFloor(from);
            elevator.setDirection(elevator.getCurrentFloor() < from ? Direction.UP : Direction.DOWN);
        }
        elevator.setState(ElevatorState.MOVING);
        if (elevator.getLastMovedAt() == null) {
            elevator.setLastMovedAt(LocalDateTime.now());
        }
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    /** Uncached snapshot: simulate must report what it just did, not a cached view. */
    private List<ElevatorStatusResponse> buildFleetSnapshot() {
        Map<Long, Long> activeCounts = loadActiveCounts();
        return elevatorRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(e -> ElevatorStatusResponse.from(e, activeCounts.getOrDefault(e.getId(), 0L)))
                .toList();
    }

    private Map<Long, Long> loadActiveCounts() {
        return requestRepository.countActiveByElevator(RequestStatus.IN_PROGRESS)
                .stream()
                .collect(Collectors.toMap(
                        ElevatorActiveCount::getElevatorId,
                        ElevatorActiveCount::getActiveCount));
    }

    private void validateFloors(int from, int to) {
        if (!building.isValidFloor(from)) {
            throw new InvalidRequestException(
                    "requestFloor must be between " + building.getMinFloor() + " and " + building.getMaxFloor());
        }
        if (!building.isValidFloor(to)) {
            throw new InvalidRequestException(
                    "destinationFloor must be between " + building.getMinFloor() + " and " + building.getMaxFloor());
        }
        if (from == to) {
            throw new InvalidRequestException("requestFloor and destinationFloor must be different");
        }
    }
}