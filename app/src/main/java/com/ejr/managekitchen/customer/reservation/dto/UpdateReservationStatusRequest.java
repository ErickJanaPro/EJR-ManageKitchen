package com.ejr.managekitchen.customer.reservation.dto;

import com.ejr.managekitchen.customer.reservation.ReservationStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateReservationStatusRequest(
        @NotNull(message = "Le nouveau statut est obligatoire")
        ReservationStatus status
) {
}