package com.ejr.managekitchen.customer.profile.dto;

import com.ejr.managekitchen.customer.profile.Allergen;
import com.ejr.managekitchen.customer.profile.CustomerProfile;
import com.ejr.managekitchen.customer.profile.DietType;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

public record CustomerProfileResponse(
        Long clientId,
        DietType dietType,
        List<Allergen> allergens,
        String dislikedIngredients,
        boolean configured,
        Instant updatedAt
) {
    public static CustomerProfileResponse from(CustomerProfile profile) {
        List<Allergen> sortedAllergens = profile.getAllergens().stream()
                .sorted(Comparator.comparingInt(Enum::ordinal))
                .toList();
        return new CustomerProfileResponse(
                profile.getClientId(),
                profile.getDietType(),
                sortedAllergens,
                profile.getDislikedIngredients(),
                true,
                profile.getUpdatedAt()
        );
    }

    public static CustomerProfileResponse empty(Long clientId) {
        return new CustomerProfileResponse(
                clientId,
                DietType.AUCUN,
                List.of(),
                null,
                false,
                null
        );
    }
}