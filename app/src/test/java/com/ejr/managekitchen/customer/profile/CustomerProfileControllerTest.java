package com.ejr.managekitchen.customer.profile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CustomerProfileControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String registerClientAndGetToken(String fullName) throws Exception {
        String email = "profile-" + UUID.randomUUID() + "@ejr.local";
        MvcResult result = mvc.perform(postRegister(email, fullName))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder postRegister(
            String email, String fullName) throws Exception {
        return org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "email", email,
                        "password", "password123",
                        "fullName", fullName
                )));
    }

    @Test
    void accesRefuseSansJetonJwt() throws Exception {
        mvc.perform(get("/api/customer/profile"))
                .andExpect(status().isUnauthorized());

        mvc.perform(put("/api/customer/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "dietType", "VEGETARIEN",
                                "allergens", List.of("GLUTEN")
                        ))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void profilParDefautVideAvantPremiereConfiguration() throws Exception {
        String token = registerClientAndGetToken("Nouveau Client");

        mvc.perform(get("/api/customer/profile")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dietType").value("AUCUN"))
                .andExpect(jsonPath("$.allergens.length()").value(0))
                .andExpect(jsonPath("$.dislikedIngredients").value(nullValue()))
                .andExpect(jsonPath("$.configured").value(false));
    }

    @Test
    void creationPuisMiseAJourIdempotenteDuProfilAlimentaire() throws Exception {
        String token = registerClientAndGetToken("Camille Végétarienne");

        // 1. Création initiale
        mvc.perform(put("/api/customer/profile")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "dietType", "VEGETARIEN",
                                "allergens", List.of("GLUTEN", "FRUITS_A_COQUE"),
                                "dislikedIngredients", "Pas de coriandre"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dietType").value("VEGETARIEN"))
                .andExpect(jsonPath("$.allergens.length()").value(2))
                .andExpect(jsonPath("$.allergens[0]").value("GLUTEN"))
                .andExpect(jsonPath("$.allergens[1]").value("FRUITS_A_COQUE"))
                .andExpect(jsonPath("$.dislikedIngredients").value("Pas de coriandre"))
                .andExpect(jsonPath("$.configured").value(true));

        // 2. Lecture persistée
        mvc.perform(get("/api/customer/profile")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dietType").value("VEGETARIEN"))
                .andExpect(jsonPath("$.allergens.length()").value(2))
                .andExpect(jsonPath("$.configured").value(true));

        // 3. Mise à jour (remplacement des allergènes et effacement du texte libre)
        mvc.perform(put("/api/customer/profile")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "dietType", "VEGAN",
                                "allergens", List.of("SOJA"),
                                "dislikedIngredients", "   "
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dietType").value("VEGAN"))
                .andExpect(jsonPath("$.allergens.length()").value(1))
                .andExpect(jsonPath("$.allergens[0]").value("SOJA"))
                .andExpect(jsonPath("$.dislikedIngredients").value(nullValue()))
                .andExpect(jsonPath("$.configured").value(true));
    }

    @Test
    void profilIsoleEntreDeuxClientsDistincts() throws Exception {
        String tokenA = registerClientAndGetToken("Client A");
        String tokenB = registerClientAndGetToken("Client B");

        mvc.perform(put("/api/customer/profile")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "dietType", "PESCETARIEN",
                                "allergens", List.of("LACTOSE")
                        ))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/customer/profile")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dietType").value("AUCUN"))
                .andExpect(jsonPath("$.allergens.length()").value(0))
                .andExpect(jsonPath("$.configured").value(false));
    }

    @Test
    void rejetteEn400SiRegimeAbsent() throws Exception {
        String token = registerClientAndGetToken("Client Invalide");

        mvc.perform(put("/api/customer/profile")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"allergens\": [\"GLUTEN\"]}"))
                .andExpect(status().isBadRequest());
    }
}