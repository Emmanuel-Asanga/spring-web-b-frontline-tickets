package com.frontline.tickets;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Keeps the generated OpenAPI description in step with what the claim endpoints actually do.
@SpringBootTest
@AutoConfigureMockMvc
class ClaimOpenApiTest {

    private static final String CLAIM = "$.paths['/api/events/{eventId}/ticket-types/{ticketTypeId}/claims'].post";
    private static final String ERROR = "#/components/schemas/ApiError";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void documentsTheClaimContract() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(CLAIM + ".parameters[?(@.name == 'Idempotency-Key')].in").value("header"))
                .andExpect(jsonPath(CLAIM + ".parameters[?(@.name == 'Idempotency-Key')].required").value(true))
                .andExpect(jsonPath(CLAIM + ".responses['201'].headers.Location").exists())
                .andExpect(jsonPath(CLAIM + ".responses['201'].headers['Idempotent-Replayed']").exists())
                .andExpect(jsonPath(CLAIM + ".responses['201'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ClaimResponse"))
                .andExpect(jsonPath(CLAIM + ".responses['400'].content['application/json'].schema['$ref']").value(ERROR))
                .andExpect(jsonPath(CLAIM + ".responses['404'].content['application/json'].schema['$ref']").value(ERROR))
                .andExpect(jsonPath(CLAIM + ".responses['409'].content['application/json'].schema['$ref']").value(ERROR))
                .andExpect(jsonPath(CLAIM + ".responses['409'].description").value(containsString("Idempotency-Key")))
                .andExpect(jsonPath(CLAIM + ".responses['422']").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.ClaimRequest.required", hasItem("buyerName")))
                .andExpect(jsonPath("$.components.schemas.ClaimRequest.required", hasItem("buyerEmail")))
                .andExpect(jsonPath("$.components.schemas.ClaimRequest.properties.buyerEmail.format").value("email"))
                .andExpect(jsonPath("$.paths['/api/claims/{claimId}'].get.responses['404']").exists());
    }
}
