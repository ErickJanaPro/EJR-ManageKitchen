package com.ejr.managekitchen.customer.recommendation.dto;

import java.util.List;

public record ExcludedDishResponse(
        Long dishId,
        String dishName,
        List<String> exclusionReasons
) {
}