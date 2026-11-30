package com.ejr.managekitchen.customer.reservation.dto;

public record TableSlotDto(
        String code,
        String label,
        String zone,
        int capacity,
        String shape,
        String state
) {
}