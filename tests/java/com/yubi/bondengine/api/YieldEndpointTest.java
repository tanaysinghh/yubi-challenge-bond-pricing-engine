package com.yubi.bondengine.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;

import static com.yubi.bondengine.api.PriceEndpointTest.SEBI_BOND;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class YieldEndpointTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    private ResultActions postYield(String body) throws Exception {
        return mvc.perform(post("/api/v1/yield").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private JsonNode okBody(ResultActions actions) throws Exception {
        return json.readTree(actions.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void cleanPriceIsPer100OfFaceByDefault() throws Exception {
        JsonNode result = okBody(postYield("""
                {"bond": %s, "settlementDate": "2016-01-15", "cleanPrice": "99.25"}""".formatted(SEBI_BOND)));

        assertThat(new BigDecimal(result.get("cleanPricePer100").asText()))
                .isCloseTo(new BigDecimal("99.25"), within(new BigDecimal("1e-25")));
        assertThat(new BigDecimal(result.get("cleanPrice").asText()))
                .isCloseTo(new BigDecimal("992500"), within(new BigDecimal("1e-20")));
        assertThat(new BigDecimal(result.get("yieldToMaturity").asText()))
                .isBetween(new BigDecimal("0.09"), new BigDecimal("0.095"));
        assertThat(result.get("solverIterations").asInt()).isPositive();
    }

    @Test
    void amountBasisGivesTheSameYield() throws Exception {
        JsonNode per100 = okBody(postYield("""
                {"bond": %s, "settlementDate": "2016-01-15", "cleanPrice": "99.25"}""".formatted(SEBI_BOND)));
        JsonNode amount = okBody(postYield("""
                {"bond": %s, "settlementDate": "2016-01-15", "cleanPrice": "992500", "priceBasis": "AMOUNT"}"""
                .formatted(SEBI_BOND)));

        assertThat(amount.get("yieldToMaturity").asText()).isEqualTo(per100.get("yieldToMaturity").asText());
    }

    @Test
    void yieldRoundTripsThroughThePriceEndpoint() throws Exception {
        JsonNode priced = okBody(mvc.perform(post("/api/v1/price").contentType(MediaType.APPLICATION_JSON).content("""
                {"bond": %s, "settlementDate": "2016-01-15", "yield": "0.0873"}""".formatted(SEBI_BOND))));

        JsonNode solved = okBody(postYield("""
                {"bond": %s, "settlementDate": "2016-01-15", "cleanPrice": "%s"}"""
                .formatted(SEBI_BOND, priced.get("cleanPricePer100").asText())));

        assertThat(new BigDecimal(solved.get("yieldToMaturity").asText()))
                .isCloseTo(new BigDecimal("0.0873"), within(new BigDecimal("1e-20")));
    }

    @Test
    void unattainablePriceIsUnprocessable() throws Exception {
        postYield("""
                {"bond": %s, "settlementDate": "2016-01-15", "cleanPrice": "100000000"}""".formatted(SEBI_BOND))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("/problems/yield-not-found"))
                .andExpect(jsonPath("$.title").value("No yield for this price"));
    }

    @Test
    void nonPositivePriceIsAValidationProblem() throws Exception {
        postYield("""
                {"bond": %s, "settlementDate": "2016-01-15", "cleanPrice": "0"}""".formatted(SEBI_BOND))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("cleanPrice"));
    }

    @Test
    void unknownPriceBasisIsAnUnknownConvention() throws Exception {
        postYield("""
                {"bond": %s, "settlementDate": "2016-01-15", "cleanPrice": "99", "priceBasis": "PERCENT"}"""
                .formatted(SEBI_BOND))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("/problems/unknown-convention"))
                .andExpect(jsonPath("$.supported", hasItem("PER_100")));
    }

    @Test
    void cleanPriceThatMakesTheDirtyPriceMinusFaceIsUnattainableNotAnInternalError() throws Exception {
        String bond = """
                {"faceValue": "100", "couponRate": "1", "frequency": "ANNUAL", "dayCount": "ACT/365F",
                 "stubConvention": "LONG_FIRST", "exCouponDays": 365, "exCouponDayType": "CALENDAR_DAYS",
                 "issueDate": "2025-03-01", "maturityDate": "2027-06-15"}""";
        JsonNode priced = json.readTree(mvc.perform(post("/api/v1/price").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"bond": %s, "settlementDate": "2025-06-14", "yield": "0.05"}""".formatted(bond)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        BigDecimal accrued = new BigDecimal(priced.get("accruedInterest").asText());
        BigDecimal cleanPrice = new BigDecimal("-100").subtract(accrued);
        assertThat(cleanPrice.signum()).isPositive();

        postYield("""
                {"bond": %s, "settlementDate": "2025-06-14", "cleanPrice": "%s"}"""
                .formatted(bond, cleanPrice.toPlainString()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.type").value("/problems/yield-not-found"));
    }

    @Test
    void discountDateModeChangesTheYield() throws Exception {
        String bond = """
                {"faceValue": "1000", "couponRate": "0.08", "frequency": "ANNUAL",
                 "issueDate": "2025-03-15", "maturityDate": "2027-03-15"}""";
        JsonNode scheduled = okBody(postYield("""
                {"bond": %s, "settlementDate": "2025-03-15", "cleanPrice": "101"}""".formatted(bond)));
        JsonNode actual = okBody(postYield("""
                {"bond": %s, "settlementDate": "2025-03-15", "cleanPrice": "101",
                 "pricing": {"discountDateMode": "ACTUAL_PAYMENT"}}""".formatted(bond)));

        assertThat(new BigDecimal(actual.get("yieldToMaturity").asText()))
                .isLessThan(new BigDecimal(scheduled.get("yieldToMaturity").asText()));
    }
}
