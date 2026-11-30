package com.ejr.managekitchen.customer.assistant;

import com.ejr.managekitchen.common.security.AuthenticatedUser;
import com.ejr.managekitchen.customer.assistant.dto.ChatRequest;
import com.ejr.managekitchen.customer.assistant.dto.ChatResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/customer/assistant")
@Tag(name = "Assistant IA", description = "F10 — assistant culinaire Google Gemini avec fallback F9 et best-sellers")
public class AssistantController {

    private final AssistantService assistantService;

    public AssistantController(AssistantService assistantService) {
        this.assistantService = assistantService;
    }

    @PostMapping("/chat")
    @Operation(summary = "Envoyer un message à l'assistant culinaire (public, enrichi avec le profil F9a si connecté)")
    public ChatResponse chat(@AuthenticationPrincipal AuthenticatedUser user,
                             @Valid @RequestBody ChatRequest request) {
        return assistantService.chat(user, request);
    }
}