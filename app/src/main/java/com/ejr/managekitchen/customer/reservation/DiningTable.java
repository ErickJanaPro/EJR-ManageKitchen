package com.ejr.managekitchen.customer.reservation;

import java.util.Arrays;
import java.util.Optional;

/**
 * Plan de salle fixe d'EJR Kitchen — Paris Centre (11 tables, 40 places au total).
 */
public enum DiningTable {
    T1("T1", "Table 1", "Baie vitrée", 2, "ROUND"),
    T2("T2", "Table 2", "Baie vitrée", 2, "ROUND"),
    T3("T3", "Table 3", "Baie vitrée", 2, "ROUND"),
    T4("T4", "Table 4", "Baie vitrée", 2, "ROUND"),

    T5("T5", "Table 5", "Salle centrale", 4, "RECT"),
    T6("T6", "Table 6", "Salle centrale", 4, "RECT"),
    T7("T7", "Table 7", "Salle centrale", 4, "RECT"),
    T8("T8", "Table 8", "Salle centrale", 6, "LONG"),
    T9("T9", "Table 9", "Salle centrale", 6, "LONG"),

    T10("T10", "Table 10", "Terrasse", 4, "ROUND"),
    T11("T11", "Table 11", "Terrasse", 4, "ROUND");

    private final String code;
    private final String label;
    private final String zone;
    private final int capacity;
    private final String shape;

    DiningTable(String code, String label, String zone, int capacity, String shape) {
        this.code = code;
        this.label = label;
        this.zone = zone;
        this.capacity = capacity;
        this.shape = shape;
    }

    public String code() { return code; }
    public String label() { return label; }
    public String zone() { return zone; }
    public int capacity() { return capacity; }
    public String shape() { return shape; }

    public static Optional<DiningTable> findByCode(String rawCode) {
        if (rawCode == null || rawCode.isBlank()) {
            return Optional.empty();
        }
        String normalized = rawCode.trim().toUpperCase();
        return Arrays.stream(values())
                .filter(t -> t.code.equals(normalized))
                .findFirst();
    }
}