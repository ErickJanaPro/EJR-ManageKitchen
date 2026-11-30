package com.ejr.managekitchen.supplychain.shared;

/** Requête incohérente (ex. période inversée) -> HTTP 400. */
public class InvalidRequestException extends RuntimeException {
    public InvalidRequestException(String message) {
        super(message);
    }
}
