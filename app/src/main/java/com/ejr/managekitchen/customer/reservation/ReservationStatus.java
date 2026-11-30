package com.ejr.managekitchen.customer.reservation;

public enum ReservationStatus {
    CONFIRMEE,
    INSTALLEE,
    TERMINEE,
    NO_SHOW,
    ANNULEE;

    public boolean isActive() {
        return this == CONFIRMEE || this == INSTALLEE;
    }
}