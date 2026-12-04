package com.yubi.bondengine.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Collections;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.yubi.bondengine.api.PriceEndpointTest.SEBI_BOND;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class BatchEndpointTest {

    private static final String GENERIC_BOND = """
            {"faceValue": "1000", "couponRate": "0.05", "issueDate": "2024-01-15", "maturityDate": "2029-01-15"}""";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    private ResultActions postBatch(String body) throws Exception {
        return mvc.perform(post("/api/v1/batch").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void mixedBatchKeepsOrderAndIsolatesEachFailure() throws Exception {
        postBatch("""
                {"items": [
                  {"id": "ok-price", "operation": "PRICE", "bond": %1$s, "settlementDate": "2016-01-15", "yield": "0.09"},
                  {"id": "bad-convention", "operation": "PRICE",
                   "bond": {"faceValue": "1000", "couponRate": "0.05", "issueDate": "2024-01-15",
                            "maturityDate": "2029-01-15", "dayCount": "ACT/999"},
                   "settlementDate": "2025-03-01", "yield": "0.05"},
                  {"id": "ok-yield", "operation": "YIELD", "bond": %2$s, "settlementDate": "2025-03-01", "cleanPrice": "97.5"},
                  {"id": "no-yield", "operation": "YIELD", "bond": %2$s, "settlementDate": "2025-03-01", "cleanPrice": "1000000"},
                  {"id": "bad-terms", "operation": "PRICE",
                   "bond": {"faceValue": "1000", "couponRate": "0.05", "issueDate": "2029-01-15", "maturityDate": "2024-01-15"},
                   "settlementDate": "2025-03-01", "yield": "0.05"},
                  {"id": "invalid", "operation": "PRICE", "bond": %2$s, "settlementDate": "2025-03-01"},
                  {"id": "bad-operation", "operation": "DURATION", "bond": %2$s, "settlementDate": "2025-03-01", "yield": "0.05"}
                ]}""".formatted(SEBI_BOND, GENERIC_BOND))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(7))
                .andExpect(jsonPath("$.succeeded").value(2))
                .andExpect(jsonPath("$.failed").value(5))
                .andExpect(jsonPath("$.results", hasSize(7)))
                .andExpect(jsonPath("$.results[0].index").value(0))
                .andExpect(jsonPath("$.results[0].id").value("ok-price"))
                .andExpect(jsonPath("$.results[0].status").value("OK"))
                .andExpect(jsonPath("$.results[0].result.cleanPricePer100").isString())
                .andExpect(jsonPath("$.results[0].result.cashFlows").doesNotExist())
                .andExpect(jsonPath("$.results[1].status").value("ERROR"))
                .andExpect(jsonPath("$.results[1].error.type").value("/problems/unknown-convention"))
                .andExpect(jsonPath("$.results[1].error.field").value("bond.dayCount"))
                .andExpect(jsonPath("$.results[2].status").value("OK"))
                .andExpect(jsonPath("$.results[3].error.type").value("/problems/yield-not-found"))
                .andExpect(jsonPath("$.results[3].error.status").value(422))
                .andExpect(jsonPath("$.results[4].error.type").value("/problems/invalid-bond-terms"))
                .andExpect(jsonPath("$.results[5].error.type").value("/problems/validation-error"))
                .andExpect(jsonPath("$.results[5].error.errors[0].field").value("yield"))
                .andExpect(jsonPath("$.results[6].error.field").value("operation"));
    }

    @Test
    void batchResultsMatchTheSingleEndpointsExactly() throws Exception {
        JsonNode single = json.readTree(mvc.perform(post("/api/v1/yield").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"bond": %s, "settlementDate": "2016-01-15", "cleanPrice": "99.25"}"""
                                .formatted(SEBI_BOND)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());

        JsonNode batch = json.readTree(postBatch("""
                {"items": [{"operation": "YIELD", "bond": %s, "settlementDate": "2016-01-15", "cleanPrice": "99.25"}]}"""
                .formatted(SEBI_BOND)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());

        ((ObjectNode) single).remove("cashFlows");
        assertThat(batch.get("results").get(0).get("result")).isEqualTo(single);
    }

    @Test
    void largeBatchPreservesOrder() throws Exception {
        String items = IntStream.range(0, 300)
                .mapToObj(i -> """
                        {"id": "b%d", "operation": "PRICE", "bond": %s, "settlementDate": "2025-03-01", "yield": "%s"}"""
                        .formatted(i, GENERIC_BOND, "0.0" + (100 + i)))
                .collect(Collectors.joining(","));

        JsonNode body = json.readTree(postBatch("{\"items\": [" + items + "]}")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());

        assertThat(body.get("succeeded").asInt()).isEqualTo(300);
        for (int i = 0; i < 300; i++) {
            JsonNode result = body.get("results").get(i);
            assertThat(result.get("index").asInt()).isEqualTo(i);
            assertThat(result.get("id").asText()).isEqualTo("b" + i);
            assertThat(result.get("result").get("yieldToMaturity").asText()).isEqualTo("0.0" + (100 + i));
        }
    }

    @Test
    void emptyBatchIsAValidationProblem() throws Exception {
        postBatch("{\"items\": []}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("/problems/validation-error"))
                .andExpect(jsonPath("$.errors[0].field").value("items"));
        postBatch("{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("items"));
    }

    @Test
    void batchAboveTheLimitIsRejectedBeforePricing() throws Exception {
        String item = """
                {"operation": "PRICE", "bond": %s, "settlementDate": "2025-03-01", "yield": "0.05"}"""
                .formatted(GENERIC_BOND);
        String items = String.join(",", Collections.nCopies(10_001, item));

        postBatch("{\"items\": [" + items + "]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("size must be between 1 and 10000"));
    }

    @Test
    void nullItemIsAnItemFailure() throws Exception {
        postBatch("""
                {"items": [null, {"operation": "PRICE", "bond": %s, "settlementDate": "2025-03-01", "yield": "0.05"}]}"""
                .formatted(GENERIC_BOND))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("ERROR"))
                .andExpect(jsonPath("$.results[0].error.type").value("/problems/validation-error"))
                .andExpect(jsonPath("$.results[1].status").value("OK"));
    }
}
