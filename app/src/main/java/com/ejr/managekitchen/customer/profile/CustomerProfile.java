package com.ejr.managekitchen.customer.profile;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "customer_profiles")
public class CustomerProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "client_id", nullable = false, unique = true)
    private Long clientId;

    @Enumerated(EnumType.STRING)
    @Column(name = "diet_type", nullable = false, length = 30)
    private DietType dietType = DietType.AUCUN;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "customer_profile_allergens", joinColumns = @JoinColumn(name = "profile_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "allergen", nullable = false, length = 40)
    private Set<Allergen> allergens = new HashSet<>();

    @Column(name = "disliked_ingredients", length = 255)
    private String dislikedIngredients;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CustomerProfile() {
    }

    public CustomerProfile(Long clientId) {
        this.clientId = clientId;
        this.dietType = DietType.AUCUN;
        this.updatedAt = Instant.now();
    }

    @PrePersist
    @PreUpdate
    void touch() {
        if (this.dietType == null) {
            this.dietType = DietType.AUCUN;
        }
        this.updatedAt = Instant.now();
    }

    public void update(DietType dietType, Collection<Allergen> allergens, String dislikedIngredients) {
        this.dietType = dietType != null ? dietType : DietType.AUCUN;
        this.allergens.clear();
        if (allergens != null) {
            allergens.stream()
                    .filter(a -> a != null)
                    .forEach(this.allergens::add);
        }
        this.dislikedIngredients = (dislikedIngredients != null && !dislikedIngredients.isBlank())
                ? dislikedIngredients.trim()
                : null;
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getClientId() {
        return clientId;
    }

    public DietType getDietType() {
        return dietType;
    }

    public Set<Allergen> getAllergens() {
        return Collections.unmodifiableSet(allergens);
    }

    public String getDislikedIngredients() {
        return dislikedIngredients;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}