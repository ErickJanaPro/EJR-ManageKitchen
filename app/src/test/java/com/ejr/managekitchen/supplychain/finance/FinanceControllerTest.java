package com.ejr.managekitchen.supplychain.finance;

import com.ejr.managekitchen.supplychain.recipe.DishService;
import com.ejr.managekitchen.supplychain.recipe.dto.DishRequest;
import com.ejr.managekitchen.supplychain.recipe.dto.RecipeLineRequest;
import com.ejr.managekitchen.supplychain.stock.StockService;
import com.ejr.managekitchen.supplychain.supplier.SupplierService;
import com.ejr.managekitchen.supplychain.supplier.dto.IngredientRequest;
import com.ejr.managekitchen.supplychain.supplier.dto.SupplierRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@WithMockUser(roles = "ADMIN")
class FinanceControllerTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired SupplierService suppliers;
    @Autowired StockService stock;
    @Autowired DishService dishes;

    private Long ingredient(String supplier, String name, String price) {
        Long supplierId = suppliers.create(new SupplierRequest(supplier, null, null, null)).getId();
        return suppliers.addIngredient(supplierId,
                new IngredientRequest(name, "kg", new BigDecimal(price))).getId();
    }

    private JsonNode summary() throws Exception {
        String body = mvc.perform(get("/api/finance/summary")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body);
    }

    /** Variation d'un montant entre deux lectures (la base est partagée avec les autres tests). */
    private BigDecimal delta(String field, JsonNode before, JsonNode after) {
        return after.get(field).decimalValue().subtract(before.get(field).decimalValue());
    }

    @Test
    void summaryValuesPurchasesConsumptionAndLosses() throws Exception {
        Long farine = ingredient("F4 Grossiste", "F4 Farine", "2.50");
        JsonNode before = summary();

        stock.receive(farine, new BigDecimal("10"), "livraison");       // achat : 10 x 2,50 = 25,00
        stock.consume(farine, new BigDecimal("4"), "commande");           // matière : 4 x 2,50 = 10,00
        stock.adjust(farine, new BigDecimal("5"), "inventaire");          // 6 -> 5 : perte 1 x 2,50

        JsonNode after = summary();
        assertThat(delta("purchases", before, after)).isEqualByComparingTo("25.00");
        assertThat(delta("consumedCost", before, after)).isEqualByComparingTo("10.00");
        assertThat(delta("inventoryLosses", before, after)).isEqualByComparingTo("2.50");
        assertThat(delta("grossMargin", before, after)).isEqualByComparingTo("-10.00");
        assertThat(delta("netMargin", before, after)).isEqualByComparingTo("-12.50");
        assertThat(delta("stockValue", before, after)).isEqualByComparingTo("12.50");   // 5 kg x 2,50
    }

    @Test
    void periodWithoutActivityIsEmpty() throws Exception {
        mvc.perform(get("/api/finance/summary").param("from", "2000-01-01").param("to", "2000-01-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.from").value("2000-01-01"))
                .andExpect(jsonPath("$.to").value("2000-01-31"))
                .andExpect(jsonPath("$.revenue").value(0.0))
                .andExpect(jsonPath("$.purchases").value(0.0))
                .andExpect(jsonPath("$.consumedCost").value(0.0));
    }

    @Test
    void invalidPeriodsAreRejected() throws Exception {
        mvc.perform(get("/api/finance/summary").param("from", "2026-02-01").param("to", "2026-01-01"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/finance/summary").param("from", "pas-une-date"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void dishMarginsUseTheRecipeCost() throws Exception {
        Long ingredient = ingredient("F4 Primeur", "F4 Tomate", "2.50");
        dishes.create(new DishRequest("F4 Plat marge", null, new BigDecimal("12.50"), null, "Plat", true,
                null, null, List.of(new RecipeLineRequest(ingredient, new BigDecimal("2")))));   // coût 5,00
        dishes.create(new DishRequest("F4 Plat inactif", null, new BigDecimal("9.00"), null, null, false,
                null, null, List.of()));

        mvc.perform(get("/api/finance/dishes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name=='F4 Plat marge')].cost").value(5.0))
                .andExpect(jsonPath("$[?(@.name=='F4 Plat marge')].margin").value(7.5))
                .andExpect(jsonPath("$[?(@.name=='F4 Plat marge')].marginRate").value(60.0))
                .andExpect(jsonPath("$[?(@.name=='F4 Plat inactif')]").isEmpty());
    }

    @Test
    @WithMockUser(roles = "CUISINIER")
    void cookCannotSeeFinances() throws Exception {
        mvc.perform(get("/api/finance/summary")).andExpect(status().isForbidden());
        mvc.perform(get("/api/finance/dishes")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void clientCannotSeeFinances() throws Exception {
        mvc.perform(get("/api/finance/summary")).andExpect(status().isForbidden());
    }
}
