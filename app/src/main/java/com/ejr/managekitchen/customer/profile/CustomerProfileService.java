package com.ejr.managekitchen.customer.profile;

import com.ejr.managekitchen.common.security.AuthenticatedUser;
import com.ejr.managekitchen.customer.profile.dto.CustomerProfileResponse;
import com.ejr.managekitchen.customer.profile.dto.UpdateCustomerProfileRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * F9a — Gestion du profil alimentaire et des allergènes du client.
 * Sert de socle au moteur de recommandations (F9b) et à l'assistant IA (F10).
 */
@Service
@Transactional
public class CustomerProfileService {

    private final CustomerProfileRepository profileRepository;

    public CustomerProfileService(CustomerProfileRepository profileRepository) {
        this.profileRepository = profileRepository;
    }

    @Transactional(readOnly = true)
    public CustomerProfileResponse getProfile(AuthenticatedUser client) {
        return getProfileByClientId(client.id());
    }

    @Transactional(readOnly = true)
    public CustomerProfileResponse getProfileByClientId(Long clientId) {
        return profileRepository.findByClientId(clientId)
                .map(CustomerProfileResponse::from)
                .orElseGet(() -> CustomerProfileResponse.empty(clientId));
    }

    public CustomerProfileResponse upsertProfile(AuthenticatedUser client, UpdateCustomerProfileRequest request) {
        CustomerProfile profile = profileRepository.findByClientId(client.id())
                .orElseGet(() -> new CustomerProfile(client.id()));

        profile.update(request.dietType(), request.allergens(), request.dislikedIngredients());
        CustomerProfile saved = profileRepository.save(profile);
        return CustomerProfileResponse.from(saved);
    }
}