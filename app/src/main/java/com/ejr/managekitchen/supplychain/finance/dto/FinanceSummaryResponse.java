package com.ejr.managekitchen.supplychain.finance.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Synthèse financière d'une période (bornes incluses). Montants en euros, 2 décimales.
 *
 * @param revenue         chiffre d'affaires : commandes remises (LIVREE / RECUPEREE) créées sur la période
 * @param purchases       valeur des marchandises reçues (entrées de stock)
 * @param consumedCost    coût matière des plats commandés (sorties de stock automatiques)
 * @param inventoryLosses valeur des écarts d'inventaire négatifs (pertes, casse, péremption)
 * @param grossMargin     chiffre d'affaires - coût matière consommé
 * @param grossMarginRate marge brute en % du chiffre d'affaires ({@code null} si le chiffre d'affaires est nul)
 * @param netMargin       marge brute - pertes d'inventaire
 * @param stockValue      valeur du stock AU MOMENT de la requête (indépendante de la période)
 */
public record FinanceSummaryResponse(
        LocalDate from,
        LocalDate to,
        BigDecimal revenue,
        BigDecimal purchases,
        BigDecimal consumedCost,
        BigDecimal inventoryLosses,
        BigDecimal grossMargin,
        BigDecimal grossMarginRate,
        BigDecimal netMargin,
        BigDecimal stockValue
) {
}
