package com.ejr.managekitchen.supplychain.finance.dto;

import java.math.BigDecimal;

/**
 * Rentabilité d'UNE portion d'un plat actif.
 *
 * @param cost       coût matière (fiche technique x prix des ingrédients)
 * @param margin     prix de vente - coût matière
 * @param marginRate marge en % du prix de vente ({@code null} si le prix est nul)
 */
public record DishMarginResponse(
        Long dishId,
        String name,
        String category,
        BigDecimal price,
        BigDecimal cost,
        BigDecimal margin,
        BigDecimal marginRate,
        boolean available
) {
}
