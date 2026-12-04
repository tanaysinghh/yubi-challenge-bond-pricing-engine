package com.yubi.bondengine.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ConventionsEndpointTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void listsEverySupportedConvention() throws Exception {
        mvc.perform(get("/api/v1/conventions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dayCounts", hasSize(6)))
                .andExpect(jsonPath("$.dayCounts[?(@.name == 'ACT/ACT SEBI')].aliases[*]", hasItem("ACT/ACT INDIA")))
                .andExpect(jsonPath("$.calendars[*].name", contains("WEEKENDS", "NSE")))
                .andExpect(jsonPath("$.calendars[1].holidayYears", contains(2025, 2026)))
                .andExpect(jsonPath("$.businessDayConventions", contains("UNADJUSTED", "FOLLOWING",
                        "MODIFIED_FOLLOWING", "PRECEDING")))
                .andExpect(jsonPath("$.frequencies[?(@.name == 'QUARTERLY')].paymentsPerYear", contains(4)))
                .andExpect(jsonPath("$.stubConventions", hasSize(4)))
                .andExpect(jsonPath("$.exCouponDayTypes", contains("BUSINESS_DAYS", "CALENDAR_DAYS")))
                .andExpect(jsonPath("$.discountDateModes", contains("SCHEDULED", "ACTUAL_PAYMENT")))
                .andExpect(jsonPath("$.priceBases", contains("PER_100", "AMOUNT")))
                .andExpect(jsonPath("$.operations", contains("PRICE", "YIELD")))
                .andExpect(jsonPath("$.limits.maxBatchItems").value(10_000));
    }

    @Test
    void presetsShowTheirDefaults() throws Exception {
        mvc.perform(get("/api/v1/conventions"))
                .andExpect(jsonPath("$.presets[*].name", contains("GENERIC", "INDIAN_CORPORATE")))
                .andExpect(jsonPath("$.presets[0].defaults.dayCount").value("ACT/ACT ICMA"))
                .andExpect(jsonPath("$.presets[0].defaults.frequency").value("SEMI_ANNUAL"))
                .andExpect(jsonPath("$.presets[1].defaults.dayCount").value("ACT/ACT SEBI"))
                .andExpect(jsonPath("$.presets[1].defaults.calendar").value("NSE"))
                .andExpect(jsonPath("$.presets[1].defaults.maturityBusinessDayConvention").value("PRECEDING"))
                .andExpect(jsonPath("$.presets[1].defaults.exCouponDays").value(15))
                .andExpect(jsonPath("$.presets[1].defaults.exCouponDayType").value("CALENDAR_DAYS"));
    }

    @Test
    void healthEndpointIsUp() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
