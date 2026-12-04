package com.yubi.bondengine.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PriceEndpointTest {

    static final String SEBI_BOND = """
            {"preset": "INDIAN_CORPORATE", "faceValue": "1000000", "couponRate": "0.0895",
             "issueDate": "2013-11-13", "maturityDate": "2018-11-13"}""";

    @Autowired
    private MockMvc mvc;

    private ResultActions postPrice(String body) throws Exception {
        return mvc.perform(post("/api/v1/price").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void pricesTheSebiCircularBondAtParOnACouponDate() throws Exception {
        postPrice("""
                {"bond": %s, "settlementDate": "2015-11-13", "yield": "0.0895"}""".formatted(SEBI_BOND))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.settlementDate").value("2015-11-13"))
                .andExpect(jsonPath("$.redemptionDate").value("2018-11-13"))
                .andExpect(jsonPath("$.accruedInterest").value(matchesPattern("^0(\\.0+)?$")))
                .andExpect(jsonPath("$.yieldToMaturity").value("0.0895"))
                .andExpect(jsonPath("$.cleanPricePer100").value(startsWith("100.000000000000000000000000")))
                .andExpect(jsonPath("$.cleanPrice").value(startsWith("1000000.00000000000000000000")))
                .andExpect(jsonPath("$.exCoupon").value(false))
                .andExpect(jsonPath("$.solverIterations").value(0))
                .andExpect(jsonPath("$.cashFlows", hasSize(3)))
                .andExpect(jsonPath("$.cashFlows[0].paymentDate").value("2016-11-14"))
                .andExpect(jsonPath("$.cashFlows[0].couponAmount").value("89500.0000"));
    }

    @Test
    void everyDecimalIsSerializedAsAString() throws Exception {
        postPrice("""
                {"bond": %s, "settlementDate": "2016-01-15", "yield": "0.09"}""".formatted(SEBI_BOND))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cleanPrice").isString())
                .andExpect(jsonPath("$.dirtyPrice").isString())
                .andExpect(jsonPath("$.accruedPer100").isString())
                .andExpect(jsonPath("$.macaulayDuration").isString())
                .andExpect(jsonPath("$.modifiedDuration").isString())
                .andExpect(jsonPath("$.convexity").isString())
                .andExpect(jsonPath("$.dv01").isString())
                .andExpect(jsonPath("$.dv01Per100").isString())
                .andExpect(jsonPath("$.effectiveDuration").isString())
                .andExpect(jsonPath("$.cashFlows[0].yearFraction").isString());
    }

    @Test
    void acceptsJsonNumbersAsWellAsStrings() throws Exception {
        String fromStrings = postPrice("""
                {"bond": {"faceValue": "1000", "couponRate": "0.05", "issueDate": "2024-01-15",
                          "maturityDate": "2029-01-15"},
                 "settlementDate": "2025-03-01", "yield": "0.0612"}""")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        postPrice("""
                {"bond": {"faceValue": 1000, "couponRate": 0.05, "issueDate": "2024-01-15",
                          "maturityDate": "2029-01-15"},
                 "settlementDate": "2025-03-01", "yield": 0.0612}""")
                .andExpect(status().isOk())
                .andExpect(content().json(fromStrings, JsonCompareMode.STRICT));
    }

    @Test
    void presetFieldsCanBeOverridden() throws Exception {
        postPrice("""
                {"bond": {"preset": "INDIAN_CORPORATE", "faceValue": "1000000", "couponRate": "0.09",
                          "issueDate": "2024-09-10", "maturityDate": "2026-09-10",
                          "frequency": "SEMI_ANNUAL", "exCouponDays": 0},
                 "settlementDate": "2025-09-01", "yield": "0.09"}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exCoupon").value(false))
                .andExpect(jsonPath("$.cashFlows", hasSize(3)))
                .andExpect(jsonPath("$.cashFlows[0].accrualEndDate").value("2025-09-10"));
    }

    @Test
    void tradeDateIsRolledToSettlementOnTheBondCalendar() throws Exception {
        postPrice("""
                {"bond": {"preset": "INDIAN_CORPORATE", "faceValue": "1000000", "couponRate": "0.09",
                          "issueDate": "2024-08-14", "maturityDate": "2029-08-14"},
                 "tradeDate": "2025-08-14", "yield": "0.09"}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.settlementDate").value("2025-08-18"));
    }

    @Test
    void missingYieldIsAValidationProblem() throws Exception {
        postPrice("""
                {"bond": %s, "settlementDate": "2016-01-15"}""".formatted(SEBI_BOND))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("/problems/validation-error"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.instance").value("/api/v1/price"))
                .andExpect(jsonPath("$.errors[0].field").value("yield"));
    }

    @Test
    void invalidFieldsAreAllReported() throws Exception {
        postPrice("""
                {"bond": {"faceValue": "-5", "couponRate": "abc", "issueDate": "2024-02-30",
                          "maturityDate": "2029-01-15", "settlementLagDays": 99},
                 "settlementDate": "2025-03-01", "yield": "-1"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("/problems/validation-error"))
                .andExpect(jsonPath("$.errors", hasSize(5)))
                .andExpect(jsonPath("$.errors[*].field", hasItem("bond.faceValue")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("bond.couponRate")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("bond.issueDate")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("bond.settlementLagDays")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("yield")));
    }

    @Test
    void unknownDayCountListsTheSupportedConventions() throws Exception {
        postPrice("""
                {"bond": {"faceValue": "1000", "couponRate": "0.05", "issueDate": "2024-01-15",
                          "maturityDate": "2029-01-15", "dayCount": "ACT/366"},
                 "settlementDate": "2025-03-01", "yield": "0.05"}""")
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("/problems/unknown-convention"))
                .andExpect(jsonPath("$.field").value("bond.dayCount"))
                .andExpect(jsonPath("$.value").value("ACT/366"))
                .andExpect(jsonPath("$.supported", hasItem("ACT/ACT SEBI")));
    }

    @Test
    void unknownPresetAndCalendarAreUnknownConventions() throws Exception {
        postPrice("""
                {"bond": {"preset": "JAPAN", "faceValue": "1000", "couponRate": "0.05",
                          "issueDate": "2024-01-15", "maturityDate": "2029-01-15"},
                 "settlementDate": "2025-03-01", "yield": "0.05"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("bond.preset"))
                .andExpect(jsonPath("$.supported", hasItem("INDIAN_CORPORATE")));
        postPrice("""
                {"bond": {"faceValue": "1000", "couponRate": "0.05", "calendar": "LSE",
                          "issueDate": "2024-01-15", "maturityDate": "2029-01-15"},
                 "settlementDate": "2025-03-01", "yield": "0.05"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("bond.calendar"));
    }

    @Test
    void maturityBeforeIssueIsUnprocessable() throws Exception {
        postPrice("""
                {"bond": {"faceValue": "1000", "couponRate": "0.05", "issueDate": "2029-01-15",
                          "maturityDate": "2024-01-15"},
                 "settlementDate": "2025-03-01", "yield": "0.05"}""")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.type").value("/problems/invalid-bond-terms"))
                .andExpect(jsonPath("$.detail").value(startsWith("Maturity 2024-01-15 must be after issue")));
    }

    @Test
    void settlementOutsideTheBondLifeIsUnprocessable() throws Exception {
        postPrice("""
                {"bond": %s, "settlementDate": "2019-01-01", "yield": "0.09"}""".formatted(SEBI_BOND))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.type").value("/problems/invalid-bond-terms"));
        postPrice("""
                {"bond": %s, "settlementDate": "2010-01-01", "yield": "0.09"}""".formatted(SEBI_BOND))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(startsWith("Settlement 2010-01-01 is before issue")));
    }

    @Test
    void settlementAndTradeDateAreMutuallyExclusive() throws Exception {
        postPrice("""
                {"bond": %s, "settlementDate": "2016-01-15", "tradeDate": "2016-01-14", "yield": "0.09"}"""
                .formatted(SEBI_BOND))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("settlementDate"));
        postPrice("""
                {"bond": %s, "yield": "0.09"}""".formatted(SEBI_BOND))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("exactly one of settlementDate or tradeDate is required"));
    }

    @Test
    void tenorAboveOneHundredYearsIsRejected() throws Exception {
        postPrice("""
                {"bond": {"faceValue": "1000", "couponRate": "0.05", "issueDate": "2000-01-15",
                          "maturityDate": "2150-01-15", "frequency": 12},
                 "settlementDate": "2025-03-01", "yield": "0.05"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("bond.maturityDate"));
    }

    @Test
    void malformedJsonIsABadRequest() throws Exception {
        postPrice("{\"bond\": {")
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("/problems/malformed-request"));
    }

    @Test
    void unknownFieldIsRejectedRatherThanSilentlyIgnored() throws Exception {
        postPrice("""
                {"bond": {"faceValue": "1000", "couponRate": "0.05", "issueDate": "2024-01-15",
                          "maturityDate": "2029-01-15", "daycount": "ACT/360"},
                 "settlementDate": "2025-03-01", "yield": "0.05"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("/problems/malformed-request"))
                .andExpect(jsonPath("$.detail").value("Unknown field 'bond.daycount'"));
    }

    @Test
    void wrongJsonTypeIsABadRequest() throws Exception {
        postPrice("""
                {"bond": {"faceValue": "1000", "couponRate": "0.05", "issueDate": "2024-01-15",
                          "maturityDate": "2029-01-15", "settlementLagDays": "two"},
                 "settlementDate": "2025-03-01", "yield": "0.05"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(startsWith("Invalid value at 'bond.settlementLagDays'")));
    }

    @Test
    void wrongContentTypeIsAProblemNotAServerError() throws Exception {
        mvc.perform(post("/api/v1/price").contentType(MediaType.TEXT_PLAIN).content("hello"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void unknownPathIsANotFoundProblem() throws Exception {
        mvc.perform(post("/api/v1/nothing-here").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }
}
