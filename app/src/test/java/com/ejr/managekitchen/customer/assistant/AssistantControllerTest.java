package com.ejr.managekitchen.customer.assistant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AssistantControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private GeminiClient geminiClient;

    private String registerClientAndGetToken(String fullName) throws Exception {
        String email = "ai-" + UUID.randomUUID() + "@ejr.local";
        MvcResult result = mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "password123",
                                "fullName", fullName
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }

    @Test
    void reponseNominaleGeminiAccessiblePubliquementEtExtraitLesPlatsCites() throws Exception {
        when(geminiClient.generateReply(anyString(), anyList(), anyString()))
                .thenReturn("Je vous recommande vivement notre Burger végétarien, très apprécié ce midi !");

        mvc.perform(post("/api/customer/assistant/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "message", "Que me conseilles-tu ce midi ?"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fallback").value(false))
                .andExpect(jsonPath("$.modeLabel").value("Assistant IA Gemini"))
                .andExpect(jsonPath("$.reply", containsString("Burger végétarien")))
                .andExpect(jsonPath("$.suggestedDishes[0].id").value(1));
    }

    @Test
    void basculeEnModeDegradeSiGeminiEstIndisponible() throws Exception {
        when(geminiClient.generateReply(anyString(), anyList(), anyString()))
                .thenThrow(new GeminiUnavailableException("Quota dépassé"));

        mvc.perform(post("/api/customer/assistant/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "message", "Quelles sont vos suggestions ?"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fallback").value(true))
                .andExpect(jsonPath("$.modeLabel").value("Nos suggestions du chef"))
                .andExpect(jsonPath("$.suggestedDishes.length()", greaterThan(0)));
    }

    @Test
    void modeDegradeRespecteLesAllergenesDuClientConnecte() throws Exception {
        String token = registerClientAndGetToken("Client Allergique Gluten");

        mvc.perform(put("/api/customer/profile")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "dietType", "AUCUN",
                                "allergens", List.of("GLUTEN")
                        ))))
                .andExpect(status().isOk());

        when(geminiClient.generateReply(anyString(), anyList(), anyString()))
                .thenThrow(new GeminiUnavailableException("Service indisponible"));

        mvc.perform(post("/api/customer/assistant/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "message", "Que puis-je manger sans risque ?"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fallback").value(true))
                .andExpect(jsonPath("$.modeLabel", containsString("profil F9")))
                .andExpect(jsonPath("$.suggestedDishes[*].id", not(hasItem(1))));
    }

    @Test
    void rejetteEn400SiMessageVide() throws Exception {
        mvc.perform(post("/api/customer/assistant/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"   \"}"))
                .andExpect(status().isBadRequest());
    }
}