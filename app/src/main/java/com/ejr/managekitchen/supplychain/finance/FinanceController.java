package com.ejr.managekitchen.supplychain.finance;

import com.ejr.managekitchen.supplychain.finance.dto.DishMarginResponse;
import com.ejr.managekitchen.supplychain.finance.dto.FinanceSummaryResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** Données financières : réservées à l'ADMIN. */
@RestController
@RequestMapping("/api/finance")
@PreAuthorize("hasRole('ADMIN')")
public class FinanceController {

    private final FinanceService service;

    public FinanceController(FinanceService service) {
        this.service = service;
    }

    /** Dates au format AAAA-MM-JJ, bornes incluses. Sans paramètre : du 1er du mois à aujourd'hui. */
    @GetMapping("/summary")
    public FinanceSummaryResponse summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.summary(from, to);
    }

    @GetMapping("/dishes")
    public List<DishMarginResponse> dishMargins() {
        return service.dishMargins();
    }
}
