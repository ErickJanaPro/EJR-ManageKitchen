package com.ejr.managekitchen.customer.menu.dto;

import java.math.BigDecimal;
import java.util.List;

public record MenuDTO(
        Long id,
        String nom,
        String description,
        BigDecimal prix,
        String imageUrl,
        boolean disponible,
        String categorie,
        List<String> allergenes,
        List<String> regimes
) {
    public MenuDTO {
        allergenes = allergenes != null ? List.copyOf(allergenes) : List.of();
        regimes = regimes != null ? List.copyOf(regimes) : List.of();
    }

    public MenuDTO(Long id, String nom, String description, BigDecimal prix, String imageUrl, boolean disponible) {
        this(id, nom, description, prix, imageUrl, disponible, null, List.of(), List.of());
    }
}