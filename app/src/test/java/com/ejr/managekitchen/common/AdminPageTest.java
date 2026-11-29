package com.ejr.managekitchen.common;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Le back-office (fichiers statiques) est public ; les API qu'il appelle restent protégées. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminPageTest {

    @Autowired MockMvc mvc;

    @Test
    void adminPagesAreServedWithoutToken() throws Exception {
        mvc.perform(get("/admin/index.html")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Administration")));
        mvc.perform(get("/admin/admin.js")).andExpect(status().isOk());
        mvc.perform(get("/admin/admin.css")).andExpect(status().isOk());
    }

    @Test
    void financeAndStockApisStayProtected() throws Exception {
        mvc.perform(get("/api/finance/summary")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/stock")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/orders")).andExpect(status().isUnauthorized());
    }
}
