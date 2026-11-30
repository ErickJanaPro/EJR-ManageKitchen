package com.ejr.managekitchen.customer.reservation.dto;

import java.util.List;

public record SlotAvailabilityResponse(
        String timeSlot,
        String service,
        int capacity,
        int reservedSeats,
        int remainingSeats,
        boolean available,
        List<TableSlotDto> tables
) {
    public SlotAvailabilityResponse(String timeSlot,
                                    String service,
                                    int capacity,
                                    int reservedSeats,
                                    int remainingSeats,
                                    boolean available) {
        this(timeSlot, service, capacity, reservedSeats, remainingSeats, available, List.of());
    }
}