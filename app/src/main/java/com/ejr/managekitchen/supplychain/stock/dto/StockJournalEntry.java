package com.ejr.managekitchen.supplychain.stock.dto;

import com.ejr.managekitchen.supplychain.stock.MovementType;
import com.ejr.managekitchen.supplychain.stock.StockMovement;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Une ligne du journal global du stock. */
public record StockJournalEntry(
        Long id,
        Long ingredientId,
        String ingredientName,
        String unit,
        MovementType type,
        BigDecimal delta,
        String reason,
        LocalDateTime createdAt
) {
    public static StockJournalEntry from(StockMovement m) {
        return new StockJournalEntry(m.getId(), m.getIngredient().getId(), m.getIngredient().getName(),
                m.getIngredient().getUnit(), m.getType(), m.getDelta(), m.getReason(), m.getCreatedAt());
    }
}
