package com.ejr.managekitchen.supplychain.recipe;

/**
 * Allergènes déclarés sur un plat. Les valeurs sont IDENTIQUES à {@code customer.profile.Allergen} (Dev 3) :
 * le rapprochement plat / profil client se fait par le NOM de la constante, sans dépendance entre domaines.
 */
public enum DishAllergen {
    GLUTEN,
    LACTOSE,
    FRUITS_A_COQUE,
    ARACHIDES,
    OEUFS,
    SOJA,
    CRUSTACES,
    POISSON
}
