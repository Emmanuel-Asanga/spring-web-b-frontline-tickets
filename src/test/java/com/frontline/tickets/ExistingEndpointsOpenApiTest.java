package com.frontline.tickets;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Keeps the generated OpenAPI description of the original event and ticket type endpoints in step
// with what they actually return (their behaviour is pinned by EventApiTest and TicketTypeApiTest).
@SpringBootTest
@AutoConfigureMockMvc
class ExistingEndpointsOpenApiTest {

    private static final String EVENTS = "$.paths['/api/events']";
    private static final String EVENT = "$.paths['/api/events/{id}']";
    private static final String TYPES = "$.paths['/api/events/{eventId}/ticket-types']";
    private static final String TYPE = "$.paths['/api/events/{eventId}/ticket-types/{id}']";
    private static final String ERROR = "#/components/schemas/ApiError";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void documentsCreatedResponsesAsTheyReallyAre() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(EVENTS + ".post.responses['201'].headers.Location").exists())
                .andExpect(jsonPath(EVENTS + ".post.responses['200']").doesNotExist())
                .andExpect(jsonPath(TYPES + ".post.responses['201'].headers.Location").exists())
                .andExpect(jsonPath(TYPES + ".post.responses['200']").doesNotExist())
                .andExpect(jsonPath(EVENT + ".delete.responses['204']").exists())
                .andExpect(jsonPath(TYPE + ".delete.responses['204']").exists());
    }

    @Test
    void documentsTheErrorResponses() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath(EVENTS + ".post.responses['400'].content['application/json'].schema['$ref']").value(ERROR))
                .andExpect(jsonPath(EVENT + ".get.responses['404'].content['application/json'].schema['$ref']").value(ERROR))
                .andExpect(jsonPath(EVENT + ".put.responses['404'].content['application/json'].schema['$ref']").value(ERROR))
                .andExpect(jsonPath(EVENT + ".delete.responses['404']").exists())
                .andExpect(jsonPath(TYPES + ".post.responses['404'].content['application/json'].schema['$ref']").value(ERROR))
                .andExpect(jsonPath(TYPE + ".get.responses['404'].content['application/json'].schema['$ref']").value(ERROR))
                .andExpect(jsonPath(TYPE + ".put.responses['400']").exists());
    }
}
