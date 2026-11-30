package com.ejr.managekitchen.customer.assistant.dto;

import com.ejr.managekitchen.customer.menu.dto.MenuDTO;

import java.math.BigDecimal;

public record SuggestedDishDto(
        Long id,
        String nom,
        BigDecimal prix,
        String imageUrl,
        String reason
) {
    public static SuggestedDishDto from(MenuDTO dish, String reason) {
        return new SuggestedDishDto(
                dish.id(),
                dish.nom(),
                dish.prix(),
                dish.imageUrl(),
                reason
        );
    }
}