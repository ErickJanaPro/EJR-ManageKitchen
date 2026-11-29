package com.ejr.managekitchen.supplychain.stock;

import com.ejr.managekitchen.supplychain.supplier.SupplierService;
import com.ejr.managekitchen.supplychain.supplier.dto.IngredientRequest;
import com.ejr.managekitchen.supplychain.supplier.dto.SupplierRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StockJournalControllerTest {

    @Autowired MockMvc mvc;
    @Autowired SupplierService suppliers;
    @Autowired StockService stock;

    @Test
    @WithMockUser(roles = "ADMIN")
    void journalListsLatestMovementsFirst() throws Exception {
        Long supplierId = suppliers.create(new SupplierRequest("Journal Fournisseur", null, null, null)).getId();
        Long id = suppliers.addIngredient(supplierId,
                new IngredientRequest("Journal Beurre", "kg", new BigDecimal("6.00"))).getId();
        stock.receive(id, new BigDecimal("3"), "livraison");
        stock.consume(id, new BigDecimal("1"), "commande");

        mvc.perform(get("/api/stock/movements").param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].type").value("CONSOMMATION"))
                .andExpect(jsonPath("$[0].ingredientName").value("Journal Beurre"))
                .andExpect(jsonPath("$[0].unit").value("kg"))
                .andExpect(jsonPath("$[0].delta").value(-1.0))
                .andExpect(jsonPath("$[1].type").value("RECEPTION"))
                .andExpect(jsonPath("$[1].delta").value(3.0));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void limitIsClamped() throws Exception {
        mvc.perform(get("/api/stock/movements").param("limit", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.lessThanOrEqualTo(1)));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void clientCannotReadTheJournal() throws Exception {
        mvc.perform(get("/api/stock/movements")).andExpect(status().isForbidden());
    }
}
