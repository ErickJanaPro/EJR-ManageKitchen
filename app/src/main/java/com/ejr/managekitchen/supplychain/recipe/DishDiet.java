package com.ejr.managekitchen.supplychain.recipe;

/**
 * Régime avec lequel un plat est compatible. Mêmes noms que {@code customer.profile.DietType} (Dev 3),
 * sans {@code AUCUN} : un client sans régime accepte tous les plats.
 */
public enum DishDiet {
    VEGETARIEN,
    VEGAN,
    PESCETARIEN,
    SANS_PORC
}
