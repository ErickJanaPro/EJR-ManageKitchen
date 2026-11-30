package com.ejr.managekitchen.customer.assistant.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ChatRequest(
        @NotBlank(message = "Le message ne peut pas être vide")
        @Size(max = 500, message = "Le message ne peut pas dépasser 500 caractères")
        String message,

        @Valid
        @Size(max = 10, message = "Historique limité aux 10 derniers messages")
        List<ChatHistoryItem> history
) {
    public ChatRequest {
        history = history != null ? List.copyOf(history) : List.of();
    }
}