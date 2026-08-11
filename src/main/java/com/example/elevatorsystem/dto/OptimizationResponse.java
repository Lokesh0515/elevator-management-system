package com.example.elevatorsystem.dto;

import com.example.elevatorsystem.model.Direction;
import lombok.Getter;

import java.io.Serializable;
import java.util.List;

@Getter
public class OptimizationResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    @Getter
    public static class FloorTraffic implements Serializable {
        private static final long serialVersionUID = 1L;
        private final int floor;
        private final long requestCount;
        private final double share;

        public FloorTraffic(int floor, long requestCount, double share) {
            this.floor = floor;
            this.requestCount = requestCount;
            this.share = share;
        }
    }

    @Getter
    public static class PeakHour implements Serializable {
        private static final long serialVersionUID = 1L;
        private final int hour;
        private final long requestCount;
        private final String window;

        public PeakHour(int hour, long requestCount) {
            this.hour = hour;
            this.requestCount = requestCount;
            this.window = String.format("%02d:00-%02d:00", hour, (hour + 1) % 24);
        }
    }

    @Getter
    public static class BatchOpportunity implements Serializable {
        private static final long serialVersionUID = 1L;
        private final int floor;
        private final Direction direction;
        private final long waitingCalls;
        private final String advice;

        public BatchOpportunity(int floor, Direction direction, long waitingCalls) {
            this.floor = floor;
            this.direction = direction;
            this.waitingCalls = waitingCalls;
            this.advice = String.format("%d calls waiting at floor %d going %s, one car can collect them together",
                    waitingCalls, floor, direction);
        }
    }

    @Getter
    public static class Recommendation implements Serializable {
        private static final long serialVersionUID = 1L;
        private final Long elevatorId;
        private final int currentFloor;
        private final int recommendedFloor;
        private final String reason;

        public Recommendation(Long elevatorId, int currentFloor, int recommendedFloor, String reason) {
            this.elevatorId = elevatorId;
            this.currentFloor = currentFloor;
            this.recommendedFloor = recommendedFloor;
            this.reason = reason;
        }
    }

    private final long totalRequests;
    private final long upRequests;
    private final long downRequests;
    private final long pendingBacklog;
    private final List<FloorTraffic> busiestFloors;
    private final List<PeakHour> peakHours;
    private final List<BatchOpportunity> batchOpportunities;
    private final List<Recommendation> recommendations;
    private final String summary;

    public OptimizationResponse(long totalRequests, long upRequests, long downRequests, long pendingBacklog,
                                List<FloorTraffic> busiestFloors, List<PeakHour> peakHours,
                                List<BatchOpportunity> batchOpportunities,
                                List<Recommendation> recommendations, String summary) {
        this.totalRequests = totalRequests;
        this.upRequests = upRequests;
        this.downRequests = downRequests;
        this.pendingBacklog = pendingBacklog;
        this.busiestFloors = busiestFloors;
        this.peakHours = peakHours;
        this.batchOpportunities = batchOpportunities;
        this.recommendations = recommendations;
        this.summary = summary;
    }
}