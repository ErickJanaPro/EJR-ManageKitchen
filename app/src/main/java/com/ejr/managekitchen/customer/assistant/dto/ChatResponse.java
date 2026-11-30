package com.ejr.managekitchen.customer.assistant.dto;

import java.util.List;

public record ChatResponse(
        String reply,
        boolean fallback,
        String modeLabel,
        List<SuggestedDishDto> suggestedDishes
) {
    public ChatResponse {
        suggestedDishes = suggestedDishes != null ? List.copyOf(suggestedDishes) : List.of();
    }
}