package com.ejr.managekitchen.customer.profile;

import com.ejr.managekitchen.common.security.AuthenticatedUser;
import com.ejr.managekitchen.customer.profile.dto.CustomerProfileResponse;
import com.ejr.managekitchen.customer.profile.dto.UpdateCustomerProfileRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/customer/profile")
@Tag(name = "Profil alimentaire", description = "F9a — régime alimentaire, allergènes et préférences client")
public class CustomerProfileController {

    private final CustomerProfileService profileService;

    public CustomerProfileController(CustomerProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping
    @PreAuthorize("hasRole('CLIENT')")
    @Operation(summary = "Récupérer le profil alimentaire du client connecté")
    public CustomerProfileResponse getMyProfile(@AuthenticationPrincipal AuthenticatedUser user) {
        return profileService.getProfile(user);
    }

    @PutMapping
    @PreAuthorize("hasRole('CLIENT')")
    @Operation(summary = "Créer ou mettre à jour le profil alimentaire du client connecté")
    public CustomerProfileResponse updateMyProfile(@AuthenticationPrincipal AuthenticatedUser user,
                                                   @Valid @RequestBody UpdateCustomerProfileRequest request) {
        return profileService.upsertProfile(user, request);
    }
}